package com.rigatoni534.pastaplayer.lyrics

/**
 * The sounds words are made of, as far as the ear needs to tell them apart. [like] is what each
 * usually looks like in a [VoiceMap] (its colour in every band, low to high); the song's own singer
 * takes over from there.
 */
internal enum class Sound(val vowel: Boolean, vararg like: Float) {
    /** No singing: just the band. */
    Rest(false, -0.9f, -0.9f, -0.8f, -0.8f, -0.8f, -0.7f, -0.7f, -0.5f, -0.4f),
    A(true, 0.6f, 0.9f, 1.1f, 1.0f, 0.8f, 0.7f, 0.5f, 0.2f, 0.0f),
    E(true, 0.7f, 1.0f, 0.7f, 0.4f, 1.0f, 0.9f, 0.7f, 0.2f, 0.0f),
    I(true, 0.9f, 0.4f, -0.2f, -0.2f, 0.4f, 1.0f, 1.0f, 0.3f, 0.0f),
    O(true, 0.8f, 1.1f, 0.9f, 0.6f, 0.0f, 0.2f, 0.1f, -0.2f, -0.2f),
    U(true, 1.0f, 0.8f, 0.3f, 0.3f, 0.2f, 0.1f, 0.0f, -0.2f, -0.2f),
    /** M, n, l, r, w: hummed, darker than a vowel. */
    Hum(false, 0.7f, 0.4f, 0.0f, 0.0f, 0.0f, 0.0f, -0.1f, -0.3f, -0.3f),
    /** S, sh, ch, z: all hiss. */
    Hiss(false, -0.7f, -0.7f, -0.6f, -0.4f, -0.1f, 0.4f, 0.8f, 1.8f, 1.8f),
    /** F, th, h, v: soft air. */
    Air(false, -0.3f, -0.4f, -0.5f, -0.4f, -0.3f, -0.1f, 0.0f, 0.4f, 0.4f),
    /** P, t, k, b, d, g: a stop, then a tick. */
    Stop(false, -0.5f, -0.6f, -0.6f, -0.5f, -0.4f, -0.2f, 0.0f, 0.2f, 0.2f),
    ;

    val like: FloatArray = like

    /** One sound of a word; [syllable] if it's where a new syllable's vowel is. */
    class Piece(val sound: Sound, val syllable: Boolean)

    companion object {
        /** How many bands a voice's colour has. */
        const val Dims = 9

        private const val Vowels = "aeiouy"

        /** The sounds of a word, going by its spelling. Other alphabets come out as plain syllables. */
        fun of(word: String, syllables: Int): List<Piece> {
            val w = java.text.Normalizer.normalize(word.lowercase(), java.text.Normalizer.Form.NFD).filter { it.isLetterOrDigit() }
            if (w.isEmpty() || w.any { it !in 'a'..'z' }) return List(syllables.coerceAtLeast(1)) { Piece(A, true) }.flatMap { listOf(Piece(Stop, false), it) }
            val out = ArrayList<Piece>()
            // The letters that are said: without a silent e at the end ("time"), if it isn't a syllable.
            val vowelGroups = Regex("[aeiouy]+").findAll(w).count()
            var end = w.length
            if (vowelGroups > syllables && w.endsWith("e")) end--
            var i = 0
            while (i < end) {
                val c = w[i]
                val two = if (i + 1 < end) w.substring(i, i + 2) else ""
                if (c in Vowels && !(c == 'y' && i == 0) && !(vowelGroups > syllables && c == 'e' && w.endsWith("ed") && i == w.length - 2)) {
                    var j = i
                    while (j < end && w[j] in Vowels) j++
                    val group = w.substring(i, j)
                    val magic = j == i + 1 && j + 1 < w.length && w[j + 1] == 'e' && j + 2 == w.length && w[j] !in Vowels
                    when {
                        group in setOf("ee", "ea", "ie", "ey") || (group == "e" && end == j && w.length <= 3) -> out += Piece(I, true)
                        group in setOf("ai", "ay") || (group == "a" && magic) -> { out += Piece(E, true); out += Piece(I, false) }
                        group == "i" && (magic || w.startsWith("gh", j)) || group == "y" && w.length <= 3 || group == "i" && w.length == 1 -> { out += Piece(A, true); out += Piece(I, false) }
                        group == "y" || group == "i" -> out += Piece(I, true)
                        group in setOf("oo", "ou", "ew", "u", "ue", "you") -> out += Piece(if (group == "u" && !magic) A else U, true)
                        group == "o" && magic || group == "oa" || group == "o" && end == j -> { out += Piece(O, true); out += Piece(U, false) }
                        else -> {
                            val first = group.first()
                            out += Piece(when (first) { 'a' -> A; 'e' -> E; 'i', 'y' -> I; 'o' -> O; else -> U }, true)
                        }
                    }
                    i = j
                    continue
                }
                val (sound, n) = when {
                    two == "sh" || two == "ch" -> Hiss to 2
                    two == "th" || two == "ph" || two == "wh" -> Air to 2
                    two == "ng" || two == "wr" || two == "kn" -> Hum to 2
                    two == "gh" -> null to 2
                    two == "ck" || two == "qu" -> Stop to 2
                    c in "szx" -> Hiss to 1
                    c == 'c' && i + 1 < w.length && w[i + 1] in "eiy" || c == 'j' -> Hiss to 1
                    c in "mnlrwy" -> Hum to 1
                    c in "fvh" -> Air to 1
                    c.isLetter() && c !in Vowels -> Stop to 1
                    else -> null to 1
                }
                // Double letters are one sound.
                if (sound != null && !(out.lastOrNull()?.sound == sound && i > 0 && w[i - 1] == c)) out += Piece(sound, false)
                i += n
            }
            if (out.none { it.syllable }) out += Piece(A, true)
            return out
        }
    }
}
