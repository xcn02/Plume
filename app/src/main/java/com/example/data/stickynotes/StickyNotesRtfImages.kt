package com.example.data.stickynotes

import java.io.ByteArrayOutputStream

private val pictureStart = Regex("""(?<!\\)\{\\pict\b""")
private val controlWord = Regex("""\\([a-z]+)-?\d* ?""")

/** Reads hexadecimal PNG and JPEG pictures from RTF, in document order. */
internal fun readStickyNotesRtfImages(rtf: String): Sequence<ByteArray> = sequence {
    for (picture in pictureStart.findAll(rtf)) {
        var index = picture.range.last + 1
        var depth = 1
        var supported = false
        var highNibble = -1
        val bytes = ByteArrayOutputStream()
        while (index < rtf.length) {
            val current = rtf[index++]
            when (current) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        if (supported && highNibble == -1 && bytes.size() > 0) {
                            yield(bytes.toByteArray())
                        }
                        break
                    }
                }
                '\\' -> {
                    val control = controlWord.matchAt(rtf, index - 1)
                    if (control == null) {
                        index++
                    } else {
                        index = control.range.last + 1
                        val word = control.groupValues[1]
                        if (word == "bin") break
                        if (depth == 1 && (word == "pngblip" || word == "jpegblip")) {
                            supported = true
                        }
                    }
                }
                else -> if (depth == 1 && supported && !current.isWhitespace()) {
                    val nibble = current.digitToIntOrNull(16) ?: break
                    if (highNibble == -1) {
                        highNibble = nibble
                    } else {
                        bytes.write((highNibble shl 4) or nibble)
                        highNibble = -1
                    }
                }
            }
        }
    }
}
