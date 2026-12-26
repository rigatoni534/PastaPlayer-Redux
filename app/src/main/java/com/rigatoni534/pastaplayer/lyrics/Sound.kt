package com.rigatoni534.pastaplayer.lyrics

import java.util.zip.InflaterInputStream

/**
 * The sounds English is made of, by the names dictionaries give them, in the order [SoundNet] says
 * them. [usual] is how long each takes in ordinary talking, in frames of a [VoiceMap].
 */
internal enum class Sound(val vowel: Boolean, val usual: Int) {
    /** No singing: just the band. */
    Rest(false, 20),
    AA(true, 10), AE(true, 10), AH(true, 6), AO(true, 10), AW(true, 14), AY(true, 13), B(false, 6), CH(false, 11), D(false, 6), DH(false, 5),
    EH(true, 7), ER(true, 9), EY(true, 11), F(false, 10), G(false, 8), HH(false, 8), IH(true, 6), IY(true, 9), JH(false, 10), K(false, 9),
    L(false, 8), M(false, 8), N(false, 6), NG(false, 8), OW(true, 11), OY(true, 17), P(false, 9), R(false, 7), S(false, 10), SH(false, 11),
    T(false, 7), TH(false, 9), UH(true, 5), UW(true, 8), V(false, 7), W(false, 7), Y(false, 7), Z(false, 8), ZH(false, 9),

    /** Some vowel, and something before it: for words in alphabets it can't read. */
    Vowel(true, 9), Other(false, 8),
    ;

    /** Sounds that singers often swallow. */
    val shy: Boolean get() = this == T || this == D || this == HH || this == DH || this == G || this == V

    /** One sound of a word; [syllable] if it's a syllable's vowel. */
    class Piece(val sound: Sound) {
        val syllable: Boolean get() = sound.vowel
    }

    companion object {
        /** The sounds there really are: all but [Vowel] and [Other]. */
        const val Real = 40

        /** Words with fewer (or more) syllables than their letters suggest, among those songs use most. */
        private val odd = mapOf(
            "every" to 2, "everybody" to 4, "everything" to 3, "something" to 2, "together" to 3, "forever" to 3, "someone" to 2, "somebody" to 3,
            "sometimes" to 2, "love" to 1, "are" to 1, "were" to 1, "there" to 1, "where" to 1, "beautiful" to 3, "tonight" to 2, "people" to 2,
            "being" to 2, "going" to 2, "doing" to 2, "leaving" to 2, "idea" to 3, "real" to 1, "quiet" to 2, "lion" to 2, "diamonds" to 2, "diamond" to 2,
            "power" to 2, "hour" to 1, "our" to 1, "loved" to 1, "moved" to 1, "alone" to 2, "whole" to 1, "lonely" to 2, "moment" to 2, "maybe" to 2, "lifetime" to 2,
        )

        /** How many syllables [word] is sung with, if it's an [odd] one. */
        fun sung(word: String): Int? = odd[word]

        /** The sounds of a word: from the dictionary, or by its spelling. Alphabets it can't read come out as plain [syllables]. */
        fun of(word: String, syllables: Int): List<Piece> {
            val w = java.text.Normalizer.normalize(word.lowercase(), java.text.Normalizer.Form.NFD).filter { it.isLetterOrDigit() }
            if (w.isEmpty() || w.any { it !in 'a'..'z' && it !in '0'..'9' }) return List(syllables.coerceAtLeast(1)) { listOf(Piece(Other), Piece(Vowel)) }.flatten()
            if (w.any { it.isDigit() }) return number(w)
            return Pronunciation.of(w).map(::Piece)
        }

        private val digits = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ')
        private val tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(' ')

        private fun number(w: String): List<Piece> = Regex("[a-z]+|[0-9]{1,4}").findAll(w).flatMap { m ->
            val n = m.value.toIntOrNull()
            when {
                // "808s" and the like.
                n == null -> listOf(if (m.value == "s" && m.range.first > 0) "z" else m.value)
                m.value.length < 3 -> two(n)
                n % 1000 == 0 && n > 0 -> two(n / 1000) + "thousand"
                n / 100 == 20 && n % 100 < 10 -> listOf("two", "thousand") + two(n % 100)
                n % 100 == 0 -> two(n / 100) + "hundred"
                n % 100 < 10 -> two(n / 100) + "oh" + two(n % 100)
                else -> two(n / 100) + two(n % 100)
            }
        }.flatMap { if (it == "z") listOf(Z) else Pronunciation.of(it) }.map(::Piece).toList()

        private fun two(n: Int) = if (n < 20) listOf(digits[n]) else listOfNotNull(tens[n / 10 - 2], digits[n % 10].takeIf { n % 10 > 0 })
    }
}

/** How words are said: a dictionary of 122,000 (the CMU Pronouncing Dictionary), and rules for the rest. */
internal object Pronunciation {
    /** Every word in order, each as: letters shared with the last one, letters of its own, and its sounds. */
    private val book: Pair<ByteArray, IntArray> by lazy {
        val b = Pronunciation::class.java.getResourceAsStream("/carbonara/words")!!.use { InflaterInputStream(it).readBytes() }
        // Where every 64th word starts, and that word whole.
        val at = ArrayList<Int>()
        var i = 0
        var n = 0
        while (i < b.size) {
            if (n++ % Page == 0) at += i
            i += 2 + b[i + 1]
            i += 1 + b[i]
        }
        b to at.toIntArray()
    }

    private const val Page = 64

    /** Said by singers and not in the dictionary. */
    private val more = mapOf(
        "tryna" to "T R AY N AH", "cuz" to "K AH Z", "coz" to "K AH Z", "finna" to "F IH N AH", "kanye" to "K AA N Y EY", "woah" to "W OW", "ima" to "AY M AH", "imma" to "AY M AH",
        "lemme" to "L EH M IY", "gimme" to "G IH M IY", "mmm" to "M", "mm" to "M", "hmm" to "HH M", "hm" to "HH M", "shh" to "SH", "sh" to "SH", "psh" to "P SH", "pst" to "P S T", "tsk" to "T S K", "ay" to "EY", "ayy" to "EY", "aye" to "EY", "ooh" to "UW", "oooh" to "UW", "ohh" to "OW", "uhh" to "AH",
        "ye" to "Y EY", "yeezy" to "Y IY Z IY", "yeezus" to "Y IY Z AH S", "bruh" to "B R AH", "bro" to "B R OW", "nah" to "N AA", "naw" to "N AO", "huh" to "HH AH", "ha" to "HH AA", "hah" to "HH AA",
        "la" to "L AA", "na" to "N AA", "da" to "D AH", "dem" to "D EH M", "dat" to "D AE T", "outta" to "AW T AH", "kinda" to "K AY N D AH", "sorta" to "S AO R T AH", "coulda" to "K UH D AH",
        "woulda" to "W UH D AH", "shoulda" to "SH UH D AH", "a" to "AH", "wit" to "W IH TH", "thang" to "TH AE NG", "yeahh" to "Y AE", "yea" to "Y AE", "lalala" to "L AA L AA L AA", "whatcha" to "W AH CH AH",
        "rigatoni" to "R IH G AH T OW N IY", "carbonara" to "K AA R B AH N AA R AH",
    ).mapValues { (_, v) -> v.split(' ').map(Sound::valueOf) }

    fun of(w: String): List<Sound> {
        more[w]?.let { return it }
        find(w)?.let { return it }
        // Words with endings: runnin', and names' 's.
        if (w.endsWith("in") && w.length > 4) find(w + "g")?.let { return it.dropLast(1) + Sound.N }
        for ((end, sound) in listOf("s" to Sound.Z, "ed" to Sound.D, "d" to Sound.D)) if (w.endsWith(end) && w.length > end.length + 2) find(w.dropLast(end.length))?.let { return it + sound }
        // "Soooo", "yeahhh": as long as it's held, it's the same word.
        val plain = w.replace(Regex("(.)\\1{2,}"), "$1")
        if (plain != w) return of(plain)
        // Two words in one.
        for (k in w.length - 3 downTo 3) {
            val a = find(w.substring(0, k)) ?: continue
            return a + (find(w.substring(k)) ?: continue)
        }
        if (w.none { it in "aeiouy" }) {
            // "Skrrt" and "brrr" roll on the r; "GLC" and "LV" are said letter by letter.
            if ('r' in w) return spelled(w).map { if (it == Sound.R) Sound.ER else it }
            if (w.length in 2..4) return w.flatMap { find(it.toString()).orEmpty() }.ifEmpty { spelled(w) }
        }
        return spelled(w)
    }

    /** Looks [w] up. */
    private fun find(w: String): List<Sound>? {
        val (b, pages) = book
        val word = ByteArray(64)
        // Every page's first word is compared by its own letters, so pages start with nothing shared.
        var lo = 0
        var hi = pages.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (first(b, pages[mid]) <= w) lo = mid else hi = mid - 1
        }
        var i = pages[lo]
        repeat(Page) {
            if (i >= b.size) return null
            val shared = b[i].toInt()
            val own = b[i + 1].toInt()
            b.copyInto(word, shared, i + 2, i + 2 + own)
            i += 2 + own
            val sounds = b[i].toInt()
            if (shared + own == w.length && w.indices.all { word[it].toInt() == w[it].code }) return List(sounds) { Sound.entries[b[i + 1 + it].toInt()] }
            i += 1 + sounds
        }
        return null
    }

    private fun first(b: ByteArray, at: Int) = String(b, at + 2, b[at + 1].toInt(), Charsets.US_ASCII)

    /** Going by its letters. */
    private fun spelled(w: String): List<Sound> {
        val out = ArrayList<Sound>()
        fun say(vararg s: Sound) {
            for (x in s) if (out.lastOrNull() != x) out += x
        }
        val vowels = "aeiouy"
        val silent = w.length > 2 && w.endsWith("e") && w[w.length - 2] !in vowels && w.dropLast(1).any { it in vowels }
        val end = if (silent) w.length - 1 else w.length
        var i = 0
        while (i < end) {
            val c = w[i]
            val rest = w.substring(i, end)
            fun starts(vararg s: String) = s.any { rest.startsWith(it) }
            if (c in vowels && !(c == 'y' && i == 0 && end > 1)) {
                val last = i + 1 == end
                val magic = silent && i + 2 == end
                when {
                    starts("igh") -> { say(Sound.AY); i += 3 }
                    starts("ee", "ea", "ie", "ey") -> { say(Sound.IY); i += 2 }
                    starts("ai", "ay", "ei") -> { say(Sound.EY); i += 2 }
                    starts("oo", "ew", "ue", "ui") -> { say(Sound.UW); i += 2 }
                    starts("ou") -> { say(Sound.AW); i += 2 }
                    starts("ow", "oa", "oe") -> { say(Sound.OW); i += 2 }
                    starts("au", "aw") -> { say(Sound.AO); i += 2 }
                    starts("oi", "oy") -> { say(Sound.OY); i += 2 }
                    starts("er", "ir", "ur") -> { say(Sound.ER); i += 2 }
                    starts("ar") -> { say(Sound.AA, Sound.R); i += 2 }
                    starts("or") -> { say(Sound.AO, Sound.R); i += 2 }
                    else -> {
                        say(
                            when (c) {
                                'a' -> if (magic) Sound.EY else if (last) Sound.AH else Sound.AE
                                'e' -> if (last) Sound.IY else Sound.EH
                                'i' -> if (magic || end == 1) Sound.AY else if (last) Sound.IY else Sound.IH
                                'o' -> if (magic || last) Sound.OW else Sound.AA
                                'u' -> if (magic || last) Sound.UW else Sound.AH
                                else -> if (magic || end <= 3) Sound.AY else Sound.IY
                            },
                        )
                        i++
                    }
                }
                continue
            }
            val two = when {
                starts("sh") -> arrayOf(Sound.SH)
                starts("ch") -> arrayOf(Sound.CH)
                starts("th") -> arrayOf(Sound.TH)
                starts("ph") -> arrayOf(Sound.F)
                starts("wh") -> arrayOf(Sound.W)
                starts("ng") -> arrayOf(Sound.NG)
                starts("kn") -> arrayOf(Sound.N)
                starts("wr") -> arrayOf(Sound.R)
                starts("ck") -> arrayOf(Sound.K)
                starts("qu") -> arrayOf(Sound.K, Sound.W)
                starts("gh") -> emptyArray()
                else -> null
            }
            if (two != null) {
                say(*two)
                i += 2
                continue
            }
            when (c) {
                'b' -> say(Sound.B)
                'c' -> say(if (i + 1 < w.length && w[i + 1] in "eiy") Sound.S else Sound.K)
                'd' -> say(Sound.D)
                'f' -> say(Sound.F)
                'g' -> say(if (i + 1 < w.length && w[i + 1] in "eiy" && i > 0) Sound.JH else Sound.G)
                'h' -> say(Sound.HH)
                'j' -> say(Sound.JH)
                'k', 'q' -> say(Sound.K)
                'l' -> say(Sound.L)
                'm' -> say(Sound.M)
                'n' -> say(Sound.N)
                'p' -> say(Sound.P)
                'r' -> say(Sound.R)
                's' -> say(Sound.S)
                't' -> say(Sound.T)
                'v' -> say(Sound.V)
                'w' -> say(Sound.W)
                'x' -> say(Sound.K, Sound.S)
                'y' -> say(Sound.Y)
                'z' -> say(Sound.Z)
            }
            i++
        }
        return out.ifEmpty { listOf(Sound.AH) }
    }
}
