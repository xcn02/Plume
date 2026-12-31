package com.example.ui.components

/**
 * Strips raw Markdown syntax and decodes common HTML entities for readable card excerpts
 * without altering the raw content stored in the editor.
 */
object MarkdownExcerptHelper {
    private val inlineImageLineRegex = Regex("""^!\[[^\]]*]\([^)]+\)\s*$""", RegexOption.MULTILINE)
    private val inlineImageRegex = Regex("""!\[([^\]]*)]\([^)]+\)""")
    private val linkRegex = Regex("""\[([^\]]+)]\((?:plume://|https?://|mailto:)[^)]+\)""")
    private val codeFenceRegex = Regex("""^```[^\n]*$""", RegexOption.MULTILINE)
    private val headingPrefixRegex = Regex("""^\s{0,3}#{1,6}\s+""", RegexOption.MULTILINE)
    private val blockquoteRegex = Regex("""^\s{0,3}>\s?""", RegexOption.MULTILINE)
    private val checkedTaskRegex = Regex("""^\s*[-+*]\s+\[[xX]]\s*""", RegexOption.MULTILINE)
    private val uncheckedTaskRegex = Regex("""^\s*[-+*]\s+\[\s]\s*""", RegexOption.MULTILINE)
    private val hrRegex = Regex("""^\s*(?:[-*_]\s*){3,}$""", RegexOption.MULTILINE)
    private val tableSepRegex = Regex("""^\s*\|?(?:\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?\s*$""", RegexOption.MULTILINE)
    private val boldRegex = Regex("""(\*\*|__)(.*?)\1""")
    private val strikeRegex = Regex("""~~(.*?)~~""")
    private val highlightRegex = Regex("""==(.*?)==""")
    private val inlineCodeRegex = Regex("""`([^`]+)`""")
    private val italicStarRegex = Regex("""(^|\s)\*([^*\n]+)\*(?=\s|$|[.,;:!?])""")
    private val italicUnderRegex = Regex("""(^|\s)_([^_\n]+)_(?=\s|$|[.,;:!?])""")
    private val simpleHtmlTagRegex = Regex("""</?(?:u|s|b|i|em|strong|mark|span|font|br|p|div)\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("""[ \t]{2,}""")
    private val multiDotSepRegex = Regex("""\s·\s(?:·\s)+""")
    private val edgeDotSepRegex = Regex("""^\s*·\s*|\s*·\s*$""", RegexOption.MULTILINE)
    private val multiNewlineRegex = Regex("""\n{3,}""")

    fun clean(raw: String): String {
        if (raw.isBlank()) return ""
        return InlineNoteMediaHelper.stripInlineImageMarkers(raw)
            .replace(inlineImageLineRegex, "")
            .replace(inlineImageRegex, "$1")
            .replace(linkRegex, "$1")
            .replace(codeFenceRegex, "")
            .replace(headingPrefixRegex, "")
            .replace(blockquoteRegex, "")
            .replace(checkedTaskRegex, "☑ ")
            .replace(uncheckedTaskRegex, "☐ ")
            .replace(hrRegex, "")
            .replace(tableSepRegex, "")
            .replace("|", " · ")
            .replace(boldRegex, "$2")
            .replace(strikeRegex, "$1")
            .replace(highlightRegex, "$1")
            .replace(inlineCodeRegex, "$1")
            .replace(italicStarRegex, "$1$2")
            .replace(italicUnderRegex, "$1$2")
            .replace(simpleHtmlTagRegex, " ")
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&#160;", " ")
            .replace("&#xA0;", " ", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&apos;", "'", ignoreCase = true)
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.let { code ->
                    if (code == 160) " " else code.toChar().toString()
                } ?: m.value
            }
            .replace(multiSpaceRegex, " ")
            .replace(multiDotSepRegex, " · ")
            .replace(edgeDotSepRegex, "")
            .replace(multiNewlineRegex, "\n\n")
            .trim()
    }
}
