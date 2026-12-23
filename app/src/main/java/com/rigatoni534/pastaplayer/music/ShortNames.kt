package com.rigatoni534.pastaplayer.music

/**
 * Shorter ways to write an album's name that people would still recognise, for places it doesn't
 * fit: first without "(Deluxe Edition)" and the like, then without its subtitle, then its initials.
 */
object ShortNames {
    private val edition = Regex(
        """\s*[(\[][^)\]]*\b(deluxe|edition|remaster(ed)?|expanded|anniversary|version|bonus|reissue|explicit|clean|soundtrack|ep|single|mono|stereo|live|feat\.?|ft\.?|with)\b[^)\]]*[)\]]""",
        RegexOption.IGNORE_CASE,
    )
    private val tail = Regex("""\s+[-–—]\s+(single|ep|deluxe.*|.*remaster(ed)?.*|.*edition)$""", RegexOption.IGNORE_CASE)
    private val subtitle = Regex("""(:\s+|\s+[-–—]\s+|\s*[(\[]).*$""")

    /** The full name, then each shorter form, longest first. */
    fun forAlbum(name: String): List<String> {
        val out = LinkedHashSet<String>()
        out += name
        val plain = name.replace(edition, "").replace(tail, "").trim()
        if (plain.length >= 2) out += plain
        val main = plain.ifEmpty { name }.replace(subtitle, "").trim()
        if (main.length >= 3) out += main
        initials(main.ifEmpty { plain })?.let { out += it }
        return out.toList()
    }

    /**
     * "My Beautiful Dark Twisted Fantasy" → "MBDTF". Null for one- and two-word names (their
     * initials say nothing), very long ones (nobody would know them by theirs) and for writing without letter case or spaces between words.
     */
    fun initials(name: String): String? {
        val words = name.split(Regex("""[\s/_-]+""")).map { w -> w.trim { !it.isLetterOrDigit() } }.filter { it.isNotEmpty() }
        if (words.size < 3 || words.size > 7) return null
        if (words.none { w -> w.any { it.isUpperCase() || it.isLowerCase() } }) return null
        return words.joinToString("") { w -> if (w[0].isDigit()) w.takeWhile { it.isDigit() } else w[0].uppercase() }
    }
}
