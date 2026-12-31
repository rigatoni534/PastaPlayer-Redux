package com.rigatoni534.pastaplayer.layout

/** [text] with a backslash before each of [marks], so it can sit between them. New lines and tabs are spelled out. */
internal fun escape(text: String, marks: String = ""): String = buildString {
    for (c in text) when (c) {
        '\\' -> append("\\\\")
        '\n' -> append("\\n")
        '\r' -> append("\\r")
        '\t' -> append("\\t")
        else -> {
            if (c in marks) append('\\')
            append(c)
        }
    }
}

internal fun unescape(text: String): String = buildString {
    var i = 0
    while (i < text.length) {
        val c = text[i++]
        if (c != '\\' || i >= text.length) append(c)
        else append(
            when (val next = text[i++]) {
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                else -> next
            },
        )
    }
}

/** Splits at each [mark] that isn't escaped; the parts stay escaped. */
internal fun splitEscaped(text: String, mark: Char): List<String> {
    val parts = ArrayList<String>()
    var from = 0
    var i = 0
    while (i < text.length) {
        if (text[i] == '\\') i += 2
        else {
            if (text[i] == mark) {
                parts.add(text.substring(from, i))
                from = i + 1
            }
            i++
        }
    }
    parts.add(text.substring(from))
    return parts
}
