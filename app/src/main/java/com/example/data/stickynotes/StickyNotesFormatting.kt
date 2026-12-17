package com.example.data.stickynotes

import java.nio.charset.Charset

internal data class StickyTextStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val color: Int? = null,
    val highlight: Int? = null
)

internal data class StickyTextRun(val text: String, val style: StickyTextStyle)

private data class RtfGroup(
    var ignored: Boolean = false,
    var fallback: Int = 1,
    var style: StickyTextStyle = StickyTextStyle()
)

private val control = Regex("""\\([a-z]+)(-?\d+)? ?|\\'([\da-fA-F]{2})|\\([^\r\n])|([{}])|[^\\{}]+""")
private val destinations = setOf("fonttbl", "colortbl", "stylesheet", "info", "generator", "pict",
    "object", "filetbl", "listtable", "listoverridetable", "themedata", "datastore", "fldinst")

internal fun readStickyFormatting(rtf: String): List<StickyTextRun> {
    if (!rtf.startsWith("{\\rtf")) return emptyList()
    val colors = Regex("""\{\\colortbl\b([^{}]*)}""").find(rtf)?.groupValues?.get(1)
        ?.split(';')?.map { entry ->
            val components = listOf("red", "green", "blue").map { name ->
                Regex("""\\${name}(\d+)""").find(entry)?.groupValues?.get(1)?.toIntOrNull()
            }
            if (components.all { it != null && it in 0..255 }) {
                0xff000000.toInt() or (components[0]!! shl 16) or (components[1]!! shl 8) or components[2]!!
            } else null
        }.orEmpty()
    val codePage = Regex("""\\ansicpg(\d+)""").find(rtf)?.groupValues?.get(1) ?: "1252"
    val charset = runCatching { Charset.forName("windows-$codePage") }
        .getOrElse { Charset.forName("windows-1252") }
    val groups = mutableListOf(RtfGroup())
    val runs = mutableListOf<StickyTextRun>()
    var offset = 0
    var skip = 0
    var total = 0
    var currentStyle = StickyTextStyle()
    val current = StringBuilder()
    fun append(text: String, style: StickyTextStyle, useFallback: Boolean = true) {
        val ignored = if (useFallback) minOf(skip, text.length) else 0
        skip -= ignored
        if (ignored == text.length) return
        if (currentStyle != style) {
            if (current.isNotEmpty()) runs += StickyTextRun(current.toString(), currentStyle)
            current.clear()
            currentStyle = style
        }
        current.append(text, ignored, text.length)
        total += text.length - ignored
    }
    while (offset < rtf.length) {
        val match = control.matchAt(rtf, offset) ?: return emptyList()
        if (total > 1_000_000 || runs.size > 50_000 || groups.size > 512) return emptyList()
        offset = match.range.last + 1
        val (word, parameter, hex, symbol, brace) = match.destructured
        val value = parameter.toIntOrNull()
        val group = groups.last()
        when {
            brace == "{" -> groups += group.copy()
            brace == "}" -> if (groups.size > 1) groups.removeAt(groups.lastIndex) else return emptyList()
            word == "bin" && value != null && value in 0..(rtf.length - offset) -> offset += value
            symbol == "*" || word in destinations -> group.ignored = true
            group.ignored -> Unit
            hex.isNotEmpty() -> append(byteArrayOf(hex.toInt(16).toByte()).toString(charset), group.style)
            symbol.isNotEmpty() -> {
                val text = when (symbol) {
                    "~" -> "\u00a0"
                    "_" -> "‑"
                    "-", "\\", "{", "}" -> symbol
                    else -> ""
                }
                append(text, group.style)
            }
            word.isEmpty() -> append(match.value.replace("\r", "").replace("\n", ""), group.style)
            else -> when (word) {
                "plain" -> group.style = StickyTextStyle()
                "b" -> group.style = group.style.copy(bold = value != 0)
                "i" -> group.style = group.style.copy(italic = value != 0)
                "ul" -> group.style = group.style.copy(underline = value != 0)
                "ulnone" -> group.style = group.style.copy(underline = false)
                "strike" -> group.style = group.style.copy(strike = value != 0)
                "cf" -> group.style = group.style.copy(color = colors.getOrNull(value ?: 0))
                "highlight", "chcbpat", "cb" -> group.style = group.style.copy(highlight = colors.getOrNull(value ?: 0))
                "uc" -> group.fallback = value?.coerceIn(0, 8) ?: 1
                "u" -> if (value != null) {
                    append((value and 0xffff).toChar().toString(), group.style, false)
                    skip = group.fallback
                }
                "par", "line", "row" -> append("\n", group.style)
                "tab", "cell" -> append("\t", group.style)
                "emdash" -> append("—", group.style)
                "endash" -> append("–", group.style)
                "bullet" -> append("•", group.style)
                "lquote" -> append("‘", group.style)
                "rquote" -> append("’", group.style)
                "ldblquote" -> append("“", group.style)
                "rdblquote" -> append("”", group.style)
            }
        }
    }
    if (groups.size != 1) return emptyList()
    if (current.isNotEmpty()) runs += StickyTextRun(current.toString(), currentStyle)
    return runs
}
