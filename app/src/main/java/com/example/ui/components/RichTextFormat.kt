package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class RichSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val textColorHex: String? = null,
    val highlightHex: String? = null,
    val fontScale: Float? = null
) {
    fun hasAnyFormatting(): Boolean =
        bold || italic || underline || strikethrough ||
            textColorHex != null || highlightHex != null ||
            (fontScale != null && fontScale != 1.0f)
}

data class RichTextStyleState(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val textColorHex: String? = null,
    val highlightHex: String? = null,
    val fontScale: Float? = null
) {
    fun hasAnyFormatting(): Boolean =
        bold || italic || underline || strikethrough ||
            textColorHex != null || highlightHex != null ||
            (fontScale != null && fontScale != 1.0f)

    fun toSpan(start: Int, end: Int): RichSpan = RichSpan(
        start = start,
        end = end,
        bold = bold,
        italic = italic,
        underline = underline,
        strikethrough = strikethrough,
        textColorHex = textColorHex,
        highlightHex = highlightHex,
        fontScale = fontScale
    )
}

data class TextColorPreset(
    val hex: String?,
    val labelFr: String,
    val labelEn: String,
    val swatchColor: Color
)

object RichPalette {
    val textColors = listOf(
        TextColorPreset(null, "Défaut", "Default", Color(0xFF1E1D1B)),
        TextColorPreset("#C14E22", "Terracotta", "Terracotta", Color(0xFFC14E22)),
        TextColorPreset("#C62828", "Carmin", "Crimson", Color(0xFFC62828)),
        TextColorPreset("#1E5BB8", "Cobalt", "Cobalt", Color(0xFF1E5BB8)),
        TextColorPreset("#2E7D4B", "Émeraude", "Emerald", Color(0xFF2E7D4B)),
        TextColorPreset("#B26A00", "Ambre", "Amber", Color(0xFFB26A00)),
        TextColorPreset("#6E44A8", "Violet", "Violet", Color(0xFF6E44A8)),
        TextColorPreset("#54626F", "Ardoise", "Slate", Color(0xFF54626F))
    )

    val highlightColors = listOf(
        TextColorPreset(null, "Aucun", "None", Color.Transparent),
        TextColorPreset("#FFF176", "Jaune", "Yellow", Color(0xFFFFF176)),
        TextColorPreset("#B9F6CA", "Menthe", "Mint", Color(0xFFB9F6CA)),
        TextColorPreset("#FFD1B3", "Pêche", "Peach", Color(0xFFFFD1B3)),
        TextColorPreset("#B3E5FC", "Ciel", "Sky", Color(0xFFB3E5FC)),
        TextColorPreset("#E1BEE7", "Lavande", "Lavender", Color(0xFFE1BEE7))
    )
}

object RichTextCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun decodeSpans(raw: String): List<RichSpan> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<RichSpan>>(raw) }
            .getOrDefault(emptyList())
            .filter { it.end > it.start && it.hasAnyFormatting() }
    }

    fun encodeSpans(spans: List<RichSpan>): String {
        val cleaned = spans.filter { it.end > it.start && it.hasAnyFormatting() }
        if (cleaned.isEmpty()) return ""
        return json.encodeToString(cleaned)
    }

    fun parseHexColor(hex: String?, isDark: Boolean = false): Color? {
        if (hex.isNullOrBlank()) return null
        return runCatching {
            val clean = hex.trim().removePrefix("#")
            val parsed = clean.toLong(16)
            val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
            val base = Color(argb.toInt())
            if (!isDark) base else lightenForDarkSurface(base)
        }.getOrNull()
    }

    fun parseHighlightColor(hex: String?, isDark: Boolean = false): Color? {
        if (hex.isNullOrBlank()) return null
        return runCatching {
            val clean = hex.trim().removePrefix("#")
            val parsed = clean.toLong(16)
            val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
            Color(argb.toInt()).copy(alpha = if (isDark) 0.34f else 0.55f)
        }.getOrNull()
    }

    private fun lightenForDarkSurface(color: Color): Color {
        return Color(
            red = (color.red + (1f - color.red) * 0.38f).coerceIn(0f, 1f),
            green = (color.green + (1f - color.green) * 0.38f).coerceIn(0f, 1f),
            blue = (color.blue + (1f - color.blue) * 0.38f).coerceIn(0f, 1f),
            alpha = color.alpha
        )
    }
}

object RichSpanEngine {

    fun adjustSpansForTextChange(
        spans: List<RichSpan>,
        oldText: String,
        newText: String,
        activeStyle: RichTextStyleState
    ): List<RichSpan> {
        if (oldText == newText) return spans

        val minLen = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }

        var suffix = 0
        while (
            suffix < (minLen - prefix) &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) {
            suffix++
        }

        val editStart = prefix
        val deletedLen = oldText.length - prefix - suffix
        val insertedLen = newText.length - prefix - suffix
        val delta = insertedLen - deletedLen
        val oldEditEnd = editStart + deletedLen

        val result = mutableListOf<RichSpan>()
        for (span in spans) {
            if (span.end <= editStart) {
                if (span.end > span.start) result.add(span)
            } else if (span.start >= oldEditEnd) {
                val ns = (span.start + delta).coerceIn(0, newText.length)
                val ne = (span.end + delta).coerceIn(0, newText.length)
                if (ne > ns) result.add(span.copy(start = ns, end = ne))
            } else {
                val ns = minOf(span.start, editStart).coerceIn(0, newText.length)
                val ne = if (span.end <= oldEditEnd) {
                    (editStart + insertedLen).coerceIn(0, newText.length)
                } else {
                    (span.end + delta).coerceIn(0, newText.length)
                }
                if (ne > ns) result.add(span.copy(start = ns, end = ne))
            }
        }

        if (insertedLen > 0 && activeStyle.hasAnyFormatting()) {
            val insStart = editStart
            val insEnd = (editStart + insertedLen).coerceIn(0, newText.length)
            if (insEnd > insStart) {
                val updated = applyRangeTransform(result, insStart, insEnd) {
                    it.copy(
                        bold = activeStyle.bold || it.bold,
                        italic = activeStyle.italic || it.italic,
                        underline = activeStyle.underline || it.underline,
                        strikethrough = activeStyle.strikethrough || it.strikethrough,
                        textColorHex = activeStyle.textColorHex ?: it.textColorHex,
                        highlightHex = activeStyle.highlightHex ?: it.highlightHex,
                        fontScale = activeStyle.fontScale ?: it.fontScale
                    )
                }
                return updated.filter { it.end > it.start && it.hasAnyFormatting() }
            }
        }

        return result.filter { it.end > it.start && it.hasAnyFormatting() }
    }

    fun styleAt(spans: List<RichSpan>, selStart: Int, selEnd: Int): RichTextStyleState {
        if (spans.isEmpty()) return RichTextStyleState()
        val probe = if (selStart == selEnd) (selStart - 1).coerceAtLeast(0) else selStart
        val active = spans.filter { it.start <= probe && probe < it.end }
        if (active.isEmpty()) return RichTextStyleState()
        return RichTextStyleState(
            bold = active.any { it.bold },
            italic = active.any { it.italic },
            underline = active.any { it.underline },
            strikethrough = active.any { it.strikethrough },
            textColorHex = active.lastOrNull { it.textColorHex != null }?.textColorHex,
            highlightHex = active.lastOrNull { it.highlightHex != null }?.highlightHex,
            fontScale = active.lastOrNull { it.fontScale != null }?.fontScale
        )
    }

    fun isFullyCovered(spans: List<RichSpan>, start: Int, end: Int, predicate: (RichSpan) -> Boolean): Boolean {
        if (end <= start) return false
        for (pos in start until end) {
            if (spans.none { it.start <= pos && pos < it.end && predicate(it) }) {
                return false
            }
        }
        return true
    }

    fun toggleBooleanAttribute(
        spans: List<RichSpan>,
        start: Int,
        end: Int,
        getter: (RichSpan) -> Boolean,
        setter: (RichSpan, Boolean) -> RichSpan
    ): List<RichSpan> {
        if (end <= start) return spans
        val targetValue = !isFullyCovered(spans, start, end, getter)
        return applyRangeTransform(spans, start, end) { span ->
            setter(span, targetValue)
        }
    }

    fun applyStyleValue(
        spans: List<RichSpan>,
        start: Int,
        end: Int,
        transform: (RichSpan) -> RichSpan
    ): List<RichSpan> {
        if (end <= start) return spans
        return applyRangeTransform(spans, start, end, transform)
    }

    fun clearAllFormatting(spans: List<RichSpan>, start: Int, end: Int): List<RichSpan> {
        if (end <= start) return spans
        return applyRangeTransform(spans, start, end) {
            RichSpan(start = it.start, end = it.end)
        }
    }

    fun replaceRangeWithFormatted(
        existingSpans: List<RichSpan>,
        oldLength: Int,
        replaceStart: Int,
        replaceEnd: Int,
        insertedLength: Int,
        insertedSpans: List<RichSpan>
    ): List<RichSpan> {
        val deletedLen = (replaceEnd - replaceStart).coerceAtLeast(0)
        val delta = insertedLength - deletedLen
        val newLength = (oldLength + delta).coerceAtLeast(0)

        val base = mutableListOf<RichSpan>()
        for (span in existingSpans) {
            if (span.end <= replaceStart) {
                if (span.end > span.start) base.add(span)
            } else if (span.start >= replaceEnd) {
                val ns = (span.start + delta).coerceIn(0, newLength)
                val ne = (span.end + delta).coerceIn(0, newLength)
                if (ne > ns) base.add(span.copy(start = ns, end = ne))
            } else {
                if (span.start < replaceStart) {
                    base.add(span.copy(end = replaceStart))
                }
                if (span.end > replaceEnd) {
                    val ns = (replaceStart + insertedLength).coerceIn(0, newLength)
                    val ne = (span.end + delta).coerceIn(0, newLength)
                    if (ne > ns) base.add(span.copy(start = ns, end = ne))
                }
            }
        }

        var merged: List<RichSpan> = base
        for (ins in insertedSpans) {
            val s = (replaceStart + ins.start).coerceIn(0, newLength)
            val e = (replaceStart + ins.end).coerceIn(0, newLength)
            if (e > s && ins.hasAnyFormatting()) {
                merged = applyRangeTransform(merged, s, e) { cur ->
                    cur.copy(
                        bold = cur.bold || ins.bold,
                        italic = cur.italic || ins.italic,
                        underline = cur.underline || ins.underline,
                        strikethrough = cur.strikethrough || ins.strikethrough,
                        textColorHex = ins.textColorHex ?: cur.textColorHex,
                        highlightHex = ins.highlightHex ?: cur.highlightHex,
                        fontScale = ins.fontScale ?: cur.fontScale
                    )
                }
            }
        }
        return merged.filter { it.end > it.start && it.hasAnyFormatting() }
    }

    private fun applyRangeTransform(
        spans: List<RichSpan>,
        rangeStart: Int,
        rangeEnd: Int,
        transform: (RichSpan) -> RichSpan
    ): List<RichSpan> {
        val boundaries = sortedSetOf(rangeStart, rangeEnd)
        spans.forEach {
            boundaries.add(it.start)
            boundaries.add(it.end)
        }
        val pts = boundaries.toList()
        val segments = mutableListOf<RichSpan>()

        for (i in 0 until pts.lastIndex) {
            val segStart = pts[i]
            val segEnd = pts[i + 1]
            if (segEnd <= segStart) continue

            val covering = spans.filter { it.start <= segStart && segEnd <= it.end }
            var merged = if (covering.isEmpty()) {
                RichSpan(start = segStart, end = segEnd)
            } else {
                RichSpan(
                    start = segStart,
                    end = segEnd,
                    bold = covering.any { it.bold },
                    italic = covering.any { it.italic },
                    underline = covering.any { it.underline },
                    strikethrough = covering.any { it.strikethrough },
                    textColorHex = covering.lastOrNull { it.textColorHex != null }?.textColorHex,
                    highlightHex = covering.lastOrNull { it.highlightHex != null }?.highlightHex,
                    fontScale = covering.lastOrNull { it.fontScale != null }?.fontScale
                )
            }

            if (segStart >= rangeStart && segEnd <= rangeEnd) {
                merged = transform(merged).copy(start = segStart, end = segEnd)
            }

            if (merged.hasAnyFormatting()) {
                val prev = segments.lastOrNull()
                if (prev != null &&
                    prev.end == merged.start &&
                    prev.copy(start = 0, end = 0) == merged.copy(start = 0, end = 0)
                ) {
                    segments[segments.lastIndex] = prev.copy(end = merged.end)
                } else {
                    segments.add(merged)
                }
            }
        }
        return segments
    }
}

object InNoteSearchHelper {
    fun findMatches(text: String, query: String): List<IntRange> {
        val needle = query.trim()
        if (needle.isEmpty() || text.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var startIdx = 0
        while (startIdx <= text.length - needle.length) {
            val found = text.indexOf(needle, startIndex = startIdx, ignoreCase = true)
            if (found < 0) break
            val endInclusive = found + needle.length - 1
            matches.add(found..endInclusive)
            startIdx = found + needle.length
        }
        return matches
    }
}

class SimpleRichTextVisualTransformation(
    private val spans: List<RichSpan>,
    private val baseFontSize: TextUnit,
    private val isDark: Boolean,
    private val accentColor: Color,
    private val linkColor: Color,
    private val mutedColor: Color,
    private val searchQuery: String = "",
    private val activeMatchIndex: Int = 0
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)

            // Line-level polish for simple lists, checkboxes, dividers, URLs
            var offset = 0
            raw.split('\n').forEach { line ->
                val lineStart = offset
                val lineEnd = offset + line.length
                val trimmedStart = line.indexOfFirst { !it.isWhitespace() }
                if (trimmedStart >= 0) {
                    val trimmed = line.substring(trimmedStart)
                    val markerStart = lineStart + trimmedStart
                    when {
                        trimmed.startsWith("☐ ") -> {
                            addStyle(
                                SpanStyle(color = accentColor, fontWeight = FontWeight.Bold),
                                markerStart,
                                (markerStart + 1).coerceAtMost(lineEnd)
                            )
                        }
                        trimmed.startsWith("☑ ") -> {
                            addStyle(
                                SpanStyle(color = accentColor, fontWeight = FontWeight.Bold),
                                markerStart,
                                (markerStart + 1).coerceAtMost(lineEnd)
                            )
                            if (markerStart + 2 < lineEnd) {
                                addStyle(
                                    SpanStyle(
                                        color = mutedColor,
                                        textDecoration = TextDecoration.LineThrough
                                    ),
                                    markerStart + 2,
                                    lineEnd
                                )
                            }
                        }
                        trimmed.startsWith("- [ ] ") -> {
                            addStyle(
                                SpanStyle(color = accentColor, fontWeight = FontWeight.Bold),
                                markerStart,
                                (markerStart + 5).coerceAtMost(lineEnd)
                            )
                        }
                        trimmed.startsWith("- [x] ", ignoreCase = true) -> {
                            addStyle(
                                SpanStyle(color = accentColor, fontWeight = FontWeight.Bold),
                                markerStart,
                                (markerStart + 5).coerceAtMost(lineEnd)
                            )
                            if (markerStart + 6 < lineEnd) {
                                addStyle(
                                    SpanStyle(
                                        color = mutedColor,
                                        textDecoration = TextDecoration.LineThrough
                                    ),
                                    markerStart + 6,
                                    lineEnd
                                )
                            }
                        }
                        trimmed.startsWith("• ") -> {
                            addStyle(
                                SpanStyle(color = accentColor, fontWeight = FontWeight.Bold),
                                markerStart,
                                (markerStart + 1).coerceAtMost(lineEnd)
                            )
                        }
                        Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                            val dotIdx = trimmed.indexOf('.')
                            if (dotIdx > 0) {
                                addStyle(
                                    SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold),
                                    markerStart,
                                    (markerStart + dotIdx + 1).coerceAtMost(lineEnd)
                                )
                            }
                        }
                        trimmed == "──────────" -> {
                            addStyle(SpanStyle(color = mutedColor), markerStart, lineEnd)
                        }
                    }
                }
                offset = lineEnd + 1
            }

            // URL highlighting
            Regex("https?://\\S+").findAll(raw).forEach { m ->
                addStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    m.range.first,
                    m.range.last + 1
                )
            }

            // Explicit rich formatting spans
            spans.forEach { span ->
                val s = span.start.coerceIn(0, raw.length)
                val e = span.end.coerceIn(0, raw.length)
                if (e > s) {
                    val decorations = buildList {
                        if (span.underline) add(TextDecoration.Underline)
                        if (span.strikethrough) add(TextDecoration.LineThrough)
                    }
                    val textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations)
                    val fg = RichTextCodec.parseHexColor(span.textColorHex, isDark) ?: Color.Unspecified
                    val bg = RichTextCodec.parseHighlightColor(span.highlightHex, isDark) ?: Color.Unspecified
                    val scale = span.fontScale
                    val size = if (scale != null && scale != 1.0f) {
                        (baseFontSize.value * scale).sp
                    } else {
                        TextUnit.Unspecified
                    }

                    addStyle(
                        SpanStyle(
                            fontWeight = if (span.bold) FontWeight.Bold else null,
                            fontStyle = if (span.italic) FontStyle.Italic else null,
                            textDecoration = textDecoration,
                            color = fg,
                            background = bg,
                            fontSize = size
                        ),
                        s,
                        e
                    )
                }
            }

            // In-note search match highlights
            val searchMatches = InNoteSearchHelper.findMatches(raw, searchQuery)
            val normalMatchBg = if (isDark) Color(0xFF6B5312) else Color(0xFFFFE082)
            val activeMatchBg = if (isDark) Color(0xFFD85C1A) else Color(0xFFFFA726)
            val activeMatchFg = if (isDark) Color.White else Color(0xFF1E1D1B)
            searchMatches.forEachIndexed { idx, range ->
                val isCurrent = idx == activeMatchIndex.coerceIn(0, (searchMatches.size - 1).coerceAtLeast(0))
                addStyle(
                    SpanStyle(
                        background = if (isCurrent) activeMatchBg else normalMatchBg,
                        color = if (isCurrent) activeMatchFg else Color.Unspecified,
                        fontWeight = if (isCurrent) FontWeight.Bold else null
                    ),
                    range.first,
                    range.last + 1
                )
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

class MarkdownLiveVisualTransformation(
    private val baseFontSize: TextUnit,
    private val isDark: Boolean,
    private val accentColor: Color,
    private val linkColor: Color,
    private val codeBg: Color,
    private val highlightBg: Color,
    private val mutedSyntaxColor: Color,
    private val bodyFontFamily: FontFamily,
    private val searchQuery: String = "",
    private val activeMatchIndex: Int = 0
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)

            // 1. Line-level Markdown styling (headings, quotes, lists, tasks, dividers)
            var offset = 0
            raw.split('\n').forEach { line ->
                val lineStart = offset
                val lineEnd = offset + line.length
                val trimmedStart = line.indexOfFirst { !it.isWhitespace() }
                if (trimmedStart >= 0) {
                    val trimmed = line.substring(trimmedStart)
                    val mStart = lineStart + trimmedStart
                    when {
                        trimmed.startsWith("### ") -> {
                            addStyle(SpanStyle(color = mutedSyntaxColor, fontSize = (baseFontSize.value * 0.9f).sp), mStart, (mStart + 3).coerceAtMost(lineEnd))
                            addStyle(
                                SpanStyle(
                                    fontFamily = FrauncesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (baseFontSize.value * 1.15f).sp
                                ),
                                (mStart + 4).coerceAtMost(lineEnd),
                                lineEnd
                            )
                        }
                        trimmed.startsWith("## ") -> {
                            addStyle(SpanStyle(color = mutedSyntaxColor, fontSize = (baseFontSize.value * 0.95f).sp), mStart, (mStart + 2).coerceAtMost(lineEnd))
                            addStyle(
                                SpanStyle(
                                    fontFamily = FrauncesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (baseFontSize.value * 1.3f).sp
                                ),
                                (mStart + 3).coerceAtMost(lineEnd),
                                lineEnd
                            )
                        }
                        trimmed.startsWith("# ") -> {
                            addStyle(SpanStyle(color = mutedSyntaxColor, fontSize = baseFontSize), mStart, (mStart + 1).coerceAtMost(lineEnd))
                            addStyle(
                                SpanStyle(
                                    fontFamily = FrauncesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (baseFontSize.value * 1.5f).sp
                                ),
                                (mStart + 2).coerceAtMost(lineEnd),
                                lineEnd
                            )
                        }
                        trimmed.startsWith("> ") -> {
                            addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), mStart, (mStart + 1).coerceAtMost(lineEnd))
                            addStyle(
                                SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.85f), fontStyle = FontStyle.Italic),
                                (mStart + 2).coerceAtMost(lineEnd),
                                lineEnd
                            )
                        }
                        trimmed.startsWith("- [ ] ") -> {
                            addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), mStart, (mStart + 5).coerceAtMost(lineEnd))
                        }
                        trimmed.startsWith("- [x] ", ignoreCase = true) -> {
                            addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), mStart, (mStart + 5).coerceAtMost(lineEnd))
                            if (mStart + 6 < lineEnd) {
                                addStyle(
                                    SpanStyle(color = mutedSyntaxColor, textDecoration = TextDecoration.LineThrough),
                                    mStart + 6,
                                    lineEnd
                                )
                            }
                        }
                        trimmed.startsWith("☐ ") -> {
                            addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), mStart, (mStart + 1).coerceAtMost(lineEnd))
                        }
                        trimmed.startsWith("☑ ") -> {
                            addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), mStart, (mStart + 1).coerceAtMost(lineEnd))
                            if (mStart + 2 < lineEnd) {
                                addStyle(
                                    SpanStyle(color = mutedSyntaxColor, textDecoration = TextDecoration.LineThrough),
                                    mStart + 2,
                                    lineEnd
                                )
                            }
                        }
                        trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                            addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold), mStart, (mStart + 1).coerceAtMost(lineEnd))
                        }
                        Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                            val dotIdx = trimmed.indexOf('.')
                            if (dotIdx > 0) {
                                addStyle(
                                    SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold),
                                    mStart,
                                    (mStart + dotIdx + 1).coerceAtMost(lineEnd)
                                )
                            }
                        }
                        trimmed == "---" || trimmed == "***" -> {
                            addStyle(SpanStyle(color = mutedSyntaxColor), mStart, lineEnd)
                        }
                    }
                }
                offset = lineEnd + 1
            }

            // 2. Inline Markdown & lightweight rich formatting tags (1-to-1 offset safe!)
            // ***bold + italic***
            Regex("""\*\*\*([^*\n]+)\*\*\*""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor), s, s + 3)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic), s + 3, e - 3)
                addStyle(SpanStyle(color = mutedSyntaxColor), e - 3, e)
            }
            // **bold**
            Regex("""(?<!\*)\*\*([^*\n]+)\*\*(?!\*)""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor), s, s + 2)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), s + 2, e - 2)
                addStyle(SpanStyle(color = mutedSyntaxColor), e - 2, e)
            }
            // *italic* (avoid matching **bold** or ***bold+italic***)
            Regex("""(?<!\*)\*([^*\n]+)\*(?!\*)""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor), s, s + 1)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), s + 1, e - 1)
                addStyle(SpanStyle(color = mutedSyntaxColor), e - 1, e)
            }
            // ~~strike~~
            Regex("""~~([^~\n]+)~~""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor), s, s + 2)
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), s + 2, e - 2)
                addStyle(SpanStyle(color = mutedSyntaxColor), e - 2, e)
            }
            // ==highlight==
            Regex("""==([^=\n]+)==""".trimMargin()).findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor), s, s + 2)
                addStyle(SpanStyle(background = highlightBg), s + 2, e - 2)
                addStyle(SpanStyle(color = mutedSyntaxColor), e - 2, e)
            }
            // `code`
            Regex("""`([^`\n]+)`""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor), s, s + 1)
                addStyle(
                    SpanStyle(fontFamily = JetBrainsMonoFontFamily, background = codeBg),
                    s + 1,
                    e - 1
                )
                addStyle(SpanStyle(color = mutedSyntaxColor), e - 1, e)
            }
            // <u>underline</u>
            Regex("""<u>([^<\n]+)</u>""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.55f), fontSize = (baseFontSize.value * 0.72f).sp), s, s + 3)
                addStyle(SpanStyle(textDecoration = TextDecoration.Underline), s + 3, e - 4)
                addStyle(SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.55f), fontSize = (baseFontSize.value * 0.72f).sp), e - 4, e)
            }
            // <small>...</small> / <big>...</big>
            Regex("""<small>([^<\n]+)</small>""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.55f), fontSize = (baseFontSize.value * 0.7f).sp), s, s + 7)
                addStyle(SpanStyle(fontSize = (baseFontSize.value * 0.84f).sp), s + 7, e - 8)
                addStyle(SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.55f), fontSize = (baseFontSize.value * 0.7f).sp), e - 8, e)
            }
            Regex("""<big>([^<\n]+)</big>""").findAll(raw).forEach { m ->
                val s = m.range.first
                val e = m.range.last + 1
                addStyle(SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.55f), fontSize = (baseFontSize.value * 0.7f).sp), s, s + 5)
                addStyle(SpanStyle(fontSize = (baseFontSize.value * 1.28f).sp), s + 5, e - 6)
                addStyle(SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.55f), fontSize = (baseFontSize.value * 0.7f).sp), e - 6, e)
            }
            // <span style="color:#HEX">text</span>
            Regex("""<span style="color:(#[0-9A-Fa-f]{6})">([^<\n]+)</span>""").findAll(raw).forEach { m ->
                val hex = m.groupValues[1]
                val bodyGroup = m.groups[2] ?: return@forEach
                val color = RichTextCodec.parseHexColor(hex, isDark) ?: return@forEach
                addStyle(
                    SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.45f), fontSize = (baseFontSize.value * 0.65f).sp),
                    m.range.first,
                    bodyGroup.range.first
                )
                addStyle(SpanStyle(color = color), bodyGroup.range.first, bodyGroup.range.last + 1)
                addStyle(
                    SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.45f), fontSize = (baseFontSize.value * 0.65f).sp),
                    bodyGroup.range.last + 1,
                    m.range.last + 1
                )
            }
            // <mark style="background-color:#HEX">text</mark>
            Regex("""<mark style="background-color:(#[0-9A-Fa-f]{6})">([^<\n]+)</mark>""").findAll(raw).forEach { m ->
                val hex = m.groupValues[1]
                val bodyGroup = m.groups[2] ?: return@forEach
                val bg = RichTextCodec.parseHighlightColor(hex, isDark) ?: return@forEach
                addStyle(
                    SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.45f), fontSize = (baseFontSize.value * 0.65f).sp),
                    m.range.first,
                    bodyGroup.range.first
                )
                addStyle(SpanStyle(background = bg), bodyGroup.range.first, bodyGroup.range.last + 1)
                addStyle(
                    SpanStyle(color = mutedSyntaxColor.copy(alpha = 0.45f), fontSize = (baseFontSize.value * 0.65f).sp),
                    bodyGroup.range.last + 1,
                    m.range.last + 1
                )
            }
            // [label](url) and raw URLs
            Regex("""\[([^\]\n]+)\]\(([^)\n]+)\)""").findAll(raw).forEach { m ->
                val labelGroup = m.groups[1] ?: return@forEach
                val urlGroup = m.groups[2] ?: return@forEach
                addStyle(SpanStyle(color = mutedSyntaxColor), m.range.first, labelGroup.range.first)
                addStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    labelGroup.range.first,
                    labelGroup.range.last + 1
                )
                addStyle(SpanStyle(color = mutedSyntaxColor), labelGroup.range.last + 1, urlGroup.range.first)
                addStyle(SpanStyle(color = linkColor.copy(alpha = 0.7f)), urlGroup.range.first, urlGroup.range.last + 1)
                addStyle(SpanStyle(color = mutedSyntaxColor), urlGroup.range.last + 1, m.range.last + 1)
            }
            Regex("""(?<!\()https?://[^\s)\]]+""").findAll(raw).forEach { m ->
                addStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    m.range.first,
                    m.range.last + 1
                )
            }

            // 3. In-note search match highlights
            val searchMatches = InNoteSearchHelper.findMatches(raw, searchQuery)
            val normalMatchBg = if (isDark) Color(0xFF6B5312) else Color(0xFFFFE082)
            val activeMatchBg = if (isDark) Color(0xFFD85C1A) else Color(0xFFFFA726)
            val activeMatchFg = if (isDark) Color.White else Color(0xFF1E1D1B)
            searchMatches.forEachIndexed { idx, range ->
                val isCurrent = idx == activeMatchIndex.coerceIn(0, (searchMatches.size - 1).coerceAtLeast(0))
                addStyle(
                    SpanStyle(
                        background = if (isCurrent) activeMatchBg else normalMatchBg,
                        color = if (isCurrent) activeMatchFg else Color.Unspecified,
                        fontWeight = if (isCurrent) FontWeight.Bold else null
                    ),
                    range.first,
                    range.last + 1
                )
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}
