package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.BulletSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.core.text.HtmlCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import com.example.data.model.NoteType

sealed interface SmartPasteResult {
    data class MarkdownPaste(val markdownText: String) : SmartPasteResult
    data class SimpleRichPaste(val plainText: String, val spans: List<RichSpan>) : SmartPasteResult
    data class ImagePaste(val uris: List<Uri>) : SmartPasteResult
}

object SmartPasteHelper {

    fun extractImageUris(context: Context, clip: ClipData?): List<Uri> {
        if (clip == null || clip.itemCount == 0) return emptyList()
        val descHasImage = (0 until clip.description.mimeTypeCount).any { idx ->
            clip.description.getMimeType(idx).startsWith("image/", ignoreCase = true)
        }
        val uris = mutableListOf<Uri>()
        for (i in 0 until clip.itemCount) {
            val uri = clip.getItemAt(i)?.uri ?: continue
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            if (descHasImage || (mime != null && mime.startsWith("image/", ignoreCase = true))) {
                uris += uri
            }
        }
        return uris.distinct()
    }

    fun hasClipboardImage(context: Context): Boolean {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        return extractImageUris(context, cm.primaryClip).isNotEmpty()
    }

    fun readSmartClipboard(
        context: Context,
        noteType: NoteType
    ): SmartPasteResult? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val imageUris = extractImageUris(context, clip)
        if (imageUris.isNotEmpty()) {
            return SmartPasteResult.ImagePaste(imageUris)
        }
        return convertClipItem(clip.getItemAt(0), noteType)
    }

    fun tryMatchNativePaste(
        context: Context,
        insertedPlainText: String,
        noteType: NoteType
    ): SmartPasteResult? {
        if (insertedPlainText.length < 2) return null
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val item = clip.getItemAt(0)
        val clipText = item.text?.toString() ?: return null
        // Match either exact or trimmed to ensure we only transform actual clipboard pastes
        if (clipText != insertedPlainText && clipText.trim() != insertedPlainText.trim()) {
            return null
        }
        val html = item.htmlText
        if (html.isNullOrBlank()) {
            // Even for plain text, clean up messy bullets/whitespace if needed
            val cleaned = cleanPlainBulletsAndSpacing(insertedPlainText, noteType)
            return if (cleaned != insertedPlainText) {
                if (noteType == NoteType.MARKDOWN) {
                    SmartPasteResult.MarkdownPaste(cleaned)
                } else {
                    SmartPasteResult.SimpleRichPaste(cleaned, emptyList())
                }
            } else {
                null
            }
        }
        return convertHtml(html, noteType)
    }

    fun convertClipItem(item: ClipData.Item, noteType: NoteType): SmartPasteResult? {
        val html = item.htmlText
        if (!html.isNullOrBlank()) {
            return convertHtml(html, noteType)
        }
        val plain = item.text?.toString() ?: return null
        val cleaned = cleanPlainBulletsAndSpacing(plain, noteType)
        return if (noteType == NoteType.MARKDOWN) {
            SmartPasteResult.MarkdownPaste(cleaned)
        } else {
            SmartPasteResult.SimpleRichPaste(cleaned, emptyList())
        }
    }

    fun convertHtml(html: String, noteType: NoteType): SmartPasteResult {
        val spanned = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
        return if (noteType == NoteType.MARKDOWN) {
            SmartPasteResult.MarkdownPaste(spannedToMarkdown(spanned))
        } else {
            spannedToSimpleRich(spanned)
        }
    }

    fun cleanPlainBulletsAndSpacing(raw: String, noteType: NoteType): String {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val lines = normalized.lines().map { line ->
            val trimmedStart = line.trimStart()
            val indent = line.substring(0, line.length - trimmedStart.length)
            when {
                trimmedStart.startsWith(" ") -> indent + (if (noteType == NoteType.MARKDOWN) "- " else "• ") + trimmedStart.drop(2)
                trimmedStart.startsWith("▪ ") -> indent + (if (noteType == NoteType.MARKDOWN) "- " else "• ") + trimmedStart.drop(2)
                noteType == NoteType.MARKDOWN && trimmedStart.startsWith("• ") -> "$indent- ${trimmedStart.drop(2)}"
                noteType == NoteType.SIMPLE && (trimmedStart.startsWith("- ") && !trimmedStart.startsWith("- [")) ->
                    "$indent• ${trimmedStart.drop(2)}"
                else -> line
            }
        }
        return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trimEnd()
    }

    private fun spannedToSimpleRich(spanned: Spanned): SmartPasteResult.SimpleRichPaste {
        val raw = spanned.toString().replace('\uFFFC', ' ').trimEnd()
        if (raw.isEmpty()) return SmartPasteResult.SimpleRichPaste("", emptyList())

        val len = raw.length
        val spans = mutableListOf<RichSpan>()

        val bulletLines = mutableSetOf<Int>()
        spanned.getSpans(0, len, BulletSpan::class.java).forEach { b ->
            val s = spanned.getSpanStart(b).coerceIn(0, len)
            bulletLines.add(s)
        }

        // Collect character-level spans
        for (spanObj in spanned.getSpans(0, len, Any::class.java)) {
            val s = spanned.getSpanStart(spanObj).coerceIn(0, len)
            val e = spanned.getSpanEnd(spanObj).coerceIn(0, len)
            if (e <= s) continue
            when (spanObj) {
                is StyleSpan -> {
                    val b = spanObj.style == Typeface.BOLD || spanObj.style == Typeface.BOLD_ITALIC
                    val it = spanObj.style == Typeface.ITALIC || spanObj.style == Typeface.BOLD_ITALIC
                    if (b || it) spans.add(RichSpan(start = s, end = e, bold = b, italic = it))
                }
                is UnderlineSpan -> spans.add(RichSpan(start = s, end = e, underline = true))
                is StrikethroughSpan -> spans.add(RichSpan(start = s, end = e, strikethrough = true))
                is RelativeSizeSpan -> {
                    val scale = when {
                        spanObj.sizeChange >= 1.35f -> 1.5f
                        spanObj.sizeChange >= 1.15f -> 1.25f
                        spanObj.sizeChange <= 0.88f -> 0.85f
                        else -> null
                    }
                    if (scale != null) spans.add(RichSpan(start = s, end = e, fontScale = scale))
                }
                is ForegroundColorSpan -> {
                    val hex = String.format("#%06X", 0xFFFFFF and spanObj.foregroundColor)
                    if (!hex.equals("#000000", ignoreCase = true) && !hex.equals("#FFFFFF", ignoreCase = true)) {
                        spans.add(RichSpan(start = s, end = e, textColorHex = hex))
                    }
                }
                is BackgroundColorSpan -> {
                    val hex = String.format("#%06X", 0xFFFFFF and spanObj.backgroundColor)
                    spans.add(RichSpan(start = s, end = e, highlightHex = hex))
                }
                is URLSpan -> {
                    val url = LinkDetectorHelper.normalizeUrl(spanObj.url ?: "")
                    if (url != null) {
                        spans.add(RichSpan(start = s, end = e, underline = true, linkUrl = url))
                    }
                }
            }
        }

        // Insert bullet prefixes on BulletSpan line starts while keeping span offsets accurate
        var finalText = raw
        var finalSpans = spans
        if (bulletLines.isNotEmpty()) {
            val sortedStarts = bulletLines.sortedDescending()
            val sb = StringBuilder(finalText)
            for (pos in sortedStarts) {
                if (pos <= sb.length && !sb.substring(pos).startsWith("• ")) {
                    sb.insert(pos, "• ")
                    finalSpans = finalSpans.map { sp ->
                        when {
                            sp.end <= pos -> sp
                            sp.start >= pos -> sp.copy(start = sp.start + 2, end = sp.end + 2)
                            else -> sp.copy(end = sp.end + 2)
                        }
                    }.toMutableList()
                }
            }
            finalText = sb.toString()
        }

        return SmartPasteResult.SimpleRichPaste(
            plainText = finalText.replace(Regex("\n{3,}"), "\n\n"),
            spans = finalSpans.filter { it.end > it.start && it.hasAnyFormatting() }
        )
    }

    private fun spannedToMarkdown(spanned: Spanned): String {
        val raw = spanned.toString().replace('\uFFFC', ' ').trimEnd()
        if (raw.isEmpty()) return ""
        val sb = StringBuilder()
        var lineOffset = 0
        val lines = raw.split('\n')

        lines.forEachIndexed { idx, line ->
            val lineStart = lineOffset
            val lineEnd = lineOffset + line.length
            lineOffset = lineEnd + 1

            if (line.isBlank()) {
                if (idx < lines.lastIndex) sb.append('\n')
                return@forEachIndexed
            }

            // Detect line-level heading or bullet
            val hasBullet = spanned.getSpans(lineStart, lineEnd, BulletSpan::class.java).isNotEmpty()
            val maxSizeScale = spanned.getSpans(lineStart, lineEnd, RelativeSizeSpan::class.java)
                .maxOfOrNull { it.sizeChange } ?: 1.0f

            val headingPrefix = when {
                maxSizeScale >= 1.45f -> "# "
                maxSizeScale >= 1.25f -> "## "
                maxSizeScale >= 1.12f -> "### "
                else -> ""
            }

            if (hasBullet && !line.trimStart().startsWith("- ")) {
                sb.append("- ")
            } else if (headingPrefix.isNotEmpty()) {
                sb.append(headingPrefix)
            }

            // Build inline styled segments for this line
            val boundaries = sortedSetOf(lineStart, lineEnd)
            spanned.getSpans(lineStart, lineEnd, Any::class.java).forEach { span ->
                boundaries.add(spanned.getSpanStart(span).coerceIn(lineStart, lineEnd))
                boundaries.add(spanned.getSpanEnd(span).coerceIn(lineStart, lineEnd))
            }

            val pts = boundaries.toList()
            for (i in 0 until pts.lastIndex) {
                val segStart = pts[i]
                val segEnd = pts[i + 1]
                if (segEnd <= segStart) continue
                val segText = raw.substring(segStart, segEnd)
                if (segText.isEmpty()) continue

                val active = spanned.getSpans(segStart, segEnd, Any::class.java)
                    .filter { spanned.getSpanStart(it) <= segStart && spanned.getSpanEnd(it) >= segEnd }

                val url = active.filterIsInstance<URLSpan>().firstOrNull()?.url
                val isBold = headingPrefix.isEmpty() && active.filterIsInstance<StyleSpan>()
                    .any { it.style == Typeface.BOLD || it.style == Typeface.BOLD_ITALIC }
                val isItalic = active.filterIsInstance<StyleSpan>()
                    .any { it.style == Typeface.ITALIC || it.style == Typeface.BOLD_ITALIC }
                val isStrike = active.filterIsInstance<StrikethroughSpan>().isNotEmpty()
                val isUnderline = url == null && active.filterIsInstance<UnderlineSpan>().isNotEmpty()
                val isCode = active.filterIsInstance<TypefaceSpan>().any { it.family == "monospace" }

                var chunk = segText
                if (url != null && chunk.trim() != url) {
                    chunk = "[$chunk]($url)"
                } else {
                    if (isCode) chunk = "`$chunk`"
                    if (isBold) chunk = "**$chunk**"
                    if (isItalic) chunk = "*$chunk*"
                    if (isStrike) chunk = "~~$chunk~~"
                    if (isUnderline) chunk = "<u>$chunk</u>"
                }
                sb.append(chunk)
            }

            if (idx < lines.lastIndex) sb.append('\n')
        }

        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trimEnd()
    }
}

private val ACCEPTED_IME_IMAGE_MIME_TYPES = arrayOf(
    "image/*",
    "image/png",
    "image/jpeg",
    "image/webp",
    "image/gif"
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RichImageClipboardScope(
    enabled: Boolean,
    onPasteImages: (List<Uri>) -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val latestOnPaste by rememberUpdatedState(onPasteImages)
    val latestEnabled by rememberUpdatedState(enabled)
    val delegateToolbar = LocalTextToolbar.current

    val imageAwareToolbar = remember(delegateToolbar, context) {
        object : TextToolbar {
            override val status: TextToolbarStatus
                get() = delegateToolbar.status

            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?
            ) {
                val clipUris = if (latestEnabled) {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    SmartPasteHelper.extractImageUris(context, cm?.primaryClip)
                } else {
                    emptyList()
                }
                val effectivePaste = if (onPasteRequested != null) {
                    onPasteRequested
                } else if (clipUris.isNotEmpty()) {
                    {
                        latestOnPaste(clipUris)
                        delegateToolbar.hide()
                    }
                } else {
                    null
                }
                delegateToolbar.showMenu(
                    rect = rect,
                    onCopyRequested = onCopyRequested,
                    onPasteRequested = effectivePaste,
                    onCutRequested = onCutRequested,
                    onSelectAllRequested = onSelectAllRequested
                )
            }

            override fun hide() {
                delegateToolbar.hide()
            }
        }
    }

    CompositionLocalProvider(LocalTextToolbar provides imageAwareToolbar) {
        InterceptPlatformTextInput(
            interceptor = { request, nextHandler ->
                nextHandler.startInputMethod { outAttrs ->
                    val baseIc = request.createInputConnection(outAttrs)
                    if (!latestEnabled || baseIc == null) {
                        baseIc
                    } else {
                        EditorInfoCompat.setContentMimeTypes(outAttrs, ACCEPTED_IME_IMAGE_MIME_TYPES)
                        @Suppress("DEPRECATION")
                        InputConnectionCompat.createWrapper(baseIc, outAttrs) { inputContentInfo, flags, _ ->
                            if (!latestEnabled) return@createWrapper false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 &&
                                (flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0
                            ) {
                                runCatching { inputContentInfo.requestPermission() }
                                    .onFailure { return@createWrapper false }
                            }
                            val mimeMatch = (0 until inputContentInfo.description.mimeTypeCount).any { idx ->
                                inputContentInfo.description.getMimeType(idx).startsWith("image/", ignoreCase = true)
                            }
                            val resolvedMime = runCatching {
                                context.contentResolver.getType(inputContentInfo.contentUri)
                            }.getOrNull()
                            if (mimeMatch || resolvedMime?.startsWith("image/", ignoreCase = true) == true) {
                                latestOnPaste(listOf(inputContentInfo.contentUri))
                                true
                            } else {
                                false
                            }
                        }
                    }
                }
            }
        ) {
            content()
        }
    }
}
