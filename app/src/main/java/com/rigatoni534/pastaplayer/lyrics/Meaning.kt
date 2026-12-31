package com.rigatoni534.pastaplayer.lyrics

import java.text.Normalizer

/*
 * What the words of a song call for on the full screen lyrics' stage: the song's own name, the
 * artists', and words that mean something there's a picture or a movement for. No drawing here.
 */

/** What a word calls for. [big] ones change the whole stage, so a line only gets one of them. */
internal enum class Means(val big: Boolean = false) {
    Name, Artist,

    // The scenery turns into these.
    Fire(true), Rain(true), Snow(true), Stars(true), Sea(true), Wind(true), Sun(true), Moon(true), Night(true), Storm(true), Flowers(true),

    // The stage changes colour.
    Light(true), Dark(true), Colour(true),

    // The word moves.
    Rise, Fly, Fall, Run, Spin, Jump, Shake, Roll, Slide, Swing, Float,

    // And the rest.
    Break, Heart, Quiet, Loud, Number, Time, Money, Cold, Hot, Sleep, Stop, Gone, Big, Small, Echo, Dance, Gold,
}

/**
 * One effect: what it is and which words of its line it's on ([from]..[to]). [value] is a number's
 * value or a colour's ARGB. For the song's name, [nth] of [of] is which time this is.
 */
internal data class Cue(val means: Means, val from: Int, val to: Int = from, val value: Long = 0, val nth: Int = 0, val of: Int = 1) {
    val last: Boolean get() = nth == of - 1
}

/** A line as it's sung: its words, and when each starts. */
internal class Said(val words: List<String>, val at: List<Long>)

/** Reads a whole song at once, so it knows what's come before and what's still to come. */
internal class Meaning(title: String, artists: List<String>) {
    /** The song's name without "(feat. …)", "- Live" and the like. */
    val name: String = cleanTitle(title)

    private val names: List<List<String>> = listOf(name, keepBrackets(title)).map(::tokens).filter { it.isNotEmpty() }.distinct().sortedByDescending { it.size }

    private val artists: List<List<String>> = (artists.map { it.replace(Featuring, "") } + featured(title) + artists.flatMap(::featured))
        .map(::tokens).filter { it.isNotEmpty() && !(it.size == 1 && (it[0] in Common || it[0].length < 3)) }.distinct().sortedByDescending { it.size }

    /** The effects of each line. */
    fun read(lines: List<Said>): List<List<Cue>> {
        val parts = lines.map { parts(it.words) }
        val takeovers = takeovers(lines, parts)
        val lastSmall = HashMap<Means, Long>()
        var lastArtist = Long.MIN_VALUE / 2
        return lines.indices.map { i ->
            val line = lines[i]
            // Everything else clears away for the name.
            takeovers[i]?.let { return@map listOf(it) }
            val out = ArrayList<Cue>()
            val taken = BooleanArray(line.words.size)
            for (a in artists) {
                val found = find(parts[i], a) ?: continue
                if (line.at[found.first] - lastArtist < ArtistGap || (found.first..found.last).any { taken[it] }) continue
                lastArtist = line.at[found.first]
                out += Cue(Means.Artist, found.first, found.last)
                for (k in found) taken[k] = true
                break
            }
            val folded = line.words.map(::fold)
            val numbers = folded.indices.filter { number(folded[it]) != null }
            // "One" is in too many sayings, unless it's being counted with.
            val counting = numbers.size >= 2
            var big = false
            var small = 0
            for (w in folded.indices) {
                if (taken[w]) continue
                val word = folded[w]
                if (word.isEmpty()) continue
                val n = number(word)
                if (n != null) {
                    if (!counting && word in Ones) continue
                    if (!counting && line.at[w] - (lastSmall[Means.Number] ?: (Long.MIN_VALUE / 2)) < SmallGap) continue
                    lastSmall[Means.Number] = line.at[w]
                    out += Cue(Means.Number, w, value = n)
                    continue
                }
                val means = lookUp(word) ?: continue
                if (means.big) {
                    if (big) continue
                    big = true
                    out += Cue(means, w, value = if (means == Means.Colour) colour(word) else 0)
                } else {
                    if (small >= SmallPerLine || line.at[w] - (lastSmall[means] ?: (Long.MIN_VALUE / 2)) < SmallGap) continue
                    lastSmall[means] = line.at[w]
                    small++
                    out += Cue(means, w)
                }
            }
            out.sortedBy { it.from }
        }
    }

    /** Which lines the name takes over, and which time each is. */
    private fun takeovers(lines: List<Said>, parts: List<List<Part>>): Map<Int, Cue> {
        class Hit(val line: Int, val range: IntRange, val at: Long)
        val hits = lines.indices.mapNotNull { i ->
            names.firstNotNullOfOrNull { n ->
                val found = find(parts[i], n) ?: return@firstNotNullOfOrNull null
                // A word like "you" is only the name when it's sung on its own.
                if (n.size == 1 && n[0] in Common && !parts[i].all { same(it.text, n[0]) || it.text in Fillers }) null else found
            }?.let { Hit(i, it, lines[i].at[it.first]) }
        }
        val kept = ArrayList<Hit>()
        for (h in hits) if (kept.isEmpty() || h.at - kept.last().at >= NameGap) kept += h
        // The very last time is the one that counts, whatever it follows.
        val end = hits.lastOrNull()
        if (end != null && kept.last() !== end) {
            kept.removeAt(kept.lastIndex)
            while (kept.isNotEmpty() && end.at - kept.last().at < NameGap) kept.removeAt(kept.lastIndex)
            kept += end
        }
        return kept.withIndex().associate { (n, h) -> h.line to Cue(Means.Name, h.range.first, h.range.last, nth = n, of = kept.size) }
    }

    /** A bit of a word: hyphenated words are several. */
    private class Part(val text: String, val word: Int)

    private fun parts(words: List<String>) = words.flatMapIndexed { i, w -> tokens(w).map { Part(it, i) } }

    /** The words (by their place in the line) that say [name], if the line does. */
    private fun find(parts: List<Part>, name: List<String>): IntRange? {
        for (start in 0..parts.size - name.size) {
            if (name.indices.all { same(parts[start + it].text, name[it]) }) return parts[start].word..parts[start + name.size - 1].word
        }
        return null
    }

    companion object {
        private const val SmallGap = 5_000L
        private const val NameGap = 7_000L
        private const val ArtistGap = 10_000L
        private const val SmallPerLine = 3

        private val Marks = Regex("\\p{M}+")
        private val NotWord = Regex("[^\\p{L}\\p{N}]+")
        private val Spaces = Regex("[\\s\\-–—/]+")
        private val Brackets = Regex("""\s*[(\[{（][^()\[\]{}（）]*[)\]}）]""")
        private val Featuring = Regex("""(?i)[\s(\[]+(feat\.?|ft\.|featuring)\s.*$""")
        private val Junk = Regex("""(?i)\b(feat|ft|featuring|with|remaster(ed)?|live|version|edit|mix|remix|mono|stereo|deluxe|bonus|acoustic|demo|from|soundtrack|instrumental|radio|explicit|clean|single|sped up|slowed|reprise|karaoke|cover|\d{4})\b""")

        /** A word as it's compared: no case, accents or punctuation, and "running" the same as "runnin'". */
        fun fold(word: String): String {
            var w = Normalizer.normalize(word.lowercase(), Normalizer.Form.NFD).replace(Marks, "").replace("&", "and").replace(NotWord, "")
            if (w.length > 4 && w.endsWith("ing")) w = w.dropLast(1)
            return w
        }

        private fun tokens(text: String) = text.split(Spaces).map(::fold).filter { it.isNotEmpty() }

        /** The same word, or one the plural of the other. */
        fun same(a: String, b: String): Boolean {
            if (a == b) return true
            val (short, long) = if (a.length < b.length) a to b else b to a
            if (short.length < 3) return false
            return long == short + "s" || long == short + "es" && (short.last() in "sxzo" || short.endsWith("ch") || short.endsWith("sh")) ||
                short.endsWith("y") && long == short.dropLast(1) + "ies"
        }

        fun cleanTitle(title: String): String {
            var t = title.replace(Featuring, "")
            var before: String
            do {
                before = t
                t = t.replace(Brackets, "")
            } while (t != before)
            val dash = t.indexOf(" - ")
            if (dash > 0 && Junk.containsMatchIn(t.substring(dash + 3))) t = t.substring(0, dash)
            return t.trim().ifEmpty { title.trim() }
        }

        /** The title with any brackets that are part of the name, like "(I Just) Died". */
        private fun keepBrackets(title: String): String {
            val t = title.replace(Brackets) { if (Junk.containsMatchIn(it.value)) "" else it.value }
            val dash = t.indexOf(" - ")
            val cut = if (dash > 0 && Junk.containsMatchIn(t.substring(dash + 3))) t.substring(0, dash) else t
            return cut.replace(Featuring, "").trim()
        }

        private fun featured(text: String): List<String> {
            val found = Regex("""(?i)\b(?:feat\.?|ft\.|featuring)\s+([^()\[\]]+)""").find(text) ?: return emptyList()
            return found.groupValues[1].split(Regex("""(?i)\s*(?:,|&|\band\b|\bx\b|\s-\s)\s*""")).filter { it.isNotBlank() }
        }

        private val Common = ("the a an i you me my we us it is am are was be on in at to of and or so no yes oh yeah ah ooh la na hey her him his she he they them " +
            "this that these what who all do go up down out now one if but for as not dont just like with your our can get got im its how why when where there here").split(' ').toSet()
        private val Fillers = "oh ooh yeah ah hey na la uh woah whoa".split(' ').toSet()

        /** Words for each effect, a language at a time. Add a language by adding a table like these. */
        private val English = mapOf(
            Means.Fire to "fire fires flame flames burn burns burned burnt burning blaze ashes inferno bonfire ignite",
            Means.Rain to "rain rains raining rainfall raindrops pouring drizzle teardrops",
            Means.Snow to "snow snows snowing snowfall snowflake snowflakes blizzard",
            Means.Stars to "star stars starlight stardust galaxy constellation constellations universe",
            Means.Sea to "ocean oceans sea seas wave waves tide tides underwater",
            Means.Wind to "wind winds windy breeze hurricane tornado",
            Means.Sun to "sun sunshine sunlight sunrise sunset summer",
            Means.Moon to "moon moonlight moonlit",
            Means.Night to "night nights midnight tonight nighttime",
            Means.Storm to "lightning thunder thunderstorm storm storms",
            Means.Flowers to "flower flowers bloom blooms blooming rose roses petals blossom garden",
            Means.Light to "light lights lighting bright shine shines shining glow glowing",
            Means.Dark to "dark darkness shadow shadows blackout",
            Means.Colour to "red blue green yellow purple pink orange white black grey gray violet crimson scarlet indigo turquoise",
            Means.Rise to "up rise rises rising high higher lift",
            Means.Fly to "fly flies flying flew wings soar soaring",
            Means.Fall to "fall falls falling fell down drop drops dropping low lower sink sinking",
            Means.Run to "run runs running ran racing race chase chasing",
            Means.Spin to "spin spins spinning turn turns turning round around twist whirl",
            Means.Jump to "jump jumps jumping bounce bouncing leap",
            Means.Shake to "shake shakes shaking shook tremble trembling quake shiver",
            Means.Roll to "roll rolls rolling rolled",
            Means.Slide to "slide slides sliding slip slipping glide",
            Means.Swing to "swing swings swinging sway swaying",
            Means.Float to "float floats floating drift drifting hover",
            Means.Break to "break breaks breaking broke broken crash crashes crashing shatter shattered shattering crack cracks cracked",
            Means.Heart to "heart hearts heartbeat love loves loved loving lover",
            Means.Quiet to "whisper whispers whispering quiet quietly silence silent hush",
            Means.Loud to "scream screams screaming screamed shout shouts shouting loud louder yell roar",
            Means.Time to "time clock clocks hour hours minute minutes forever",
            Means.Money to "money cash dollar dollars rich bank",
            Means.Cold to "cold ice icy frozen freezing chill",
            Means.Hot to "hot heat warm fever sweat",
            Means.Sleep to "sleep sleeping asleep dream dreams dreaming dreamed",
            Means.Stop to "stop stopped freeze still wait pause",
            Means.Gone to "gone away disappear disappearing vanish leaving goodbye",
            Means.Big to "big bigger huge giant enormous",
            Means.Small to "small little tiny smaller",
            Means.Echo to "echo echoes echoing again",
            Means.Dance to "dance dances dancing danced",
            Means.Gold to "gold golden diamond diamonds shimmer glitter sparkle sparkling",
        )

        private val Spanish = mapOf(
            Means.Fire to "fuego llama llamas quema arde ardiendo",
            Means.Rain to "lluvia llueve lloviendo",
            Means.Snow to "nieve nevando",
            Means.Stars to "estrella estrellas",
            Means.Sea to "mar oceano olas ola marea",
            Means.Wind to "viento brisa",
            Means.Sun to "sol verano amanecer",
            Means.Moon to "luna",
            Means.Night to "noche noches medianoche",
            Means.Storm to "rayo rayos trueno tormenta relampago",
            Means.Flowers to "flor flores rosa rosas",
            Means.Light to "luz luces brilla brillar brillando",
            Means.Dark to "oscuridad oscuro sombra sombras",
            Means.Colour to "rojo azul verde amarillo morado blanco negro naranja",
            Means.Rise to "arriba sube subir",
            Means.Fly to "vuela volar volando vuelo",
            Means.Fall to "caer cae cayendo abajo",
            Means.Run to "corre correr corriendo",
            Means.Spin to "gira girar girando vuelta vueltas",
            Means.Jump to "salta saltar brinca",
            Means.Break to "rompe romper roto rota quiebra",
            Means.Heart to "corazon corazones amor amo",
            Means.Quiet to "silencio susurro callado",
            Means.Loud to "grita gritar grito fuerte",
            Means.Time to "tiempo reloj hora horas siempre",
            Means.Money to "dinero plata",
            Means.Cold to "frio hielo",
            Means.Hot to "calor caliente",
            Means.Sleep to "sueno suenos dormir duerme",
            Means.Dance to "baila bailar bailando",
            Means.Gold to "oro diamante diamantes",
        )

        private val table: Map<String, Means> = HashMap<String, Means>().also { out ->
            for (language in listOf(English, Spanish)) for ((means, words) in language) for (w in words.split(' ')) out.putIfAbsent(fold(w), means)
        }

        private fun lookUp(word: String): Means? = table[word] ?: if (word.length > 3 && word.endsWith("s")) table[word.dropLast(1)] else null

        private val Colours = mapOf(
            "red" to 0xFFD3202E, "crimson" to 0xFFB0102A, "scarlet" to 0xFFE02818, "blue" to 0xFF1B55D9, "indigo" to 0xFF35249A, "turquoise" to 0xFF0C9C96,
            "green" to 0xFF12873F, "yellow" to 0xFFFFD21F, "purple" to 0xFF6B25B8, "violet" to 0xFF7A35C9, "pink" to 0xFFF0468C, "orange" to 0xFFF26A0F,
            "white" to 0xFFF4F2EE, "black" to 0xFF000000, "grey" to 0xFF5E6066, "gray" to 0xFF5E6066,
            "rojo" to 0xFFD3202E, "azul" to 0xFF1B55D9, "verde" to 0xFF12873F, "amarillo" to 0xFFFFD21F, "morado" to 0xFF6B25B8, "blanco" to 0xFFF4F2EE,
            "negro" to 0xFF000000, "naranja" to 0xFFF26A0F,
        )

        private fun colour(word: String): Long = Colours[word] ?: Colours[word.removeSuffix("s")] ?: 0xFF5E6066

        private val Ones = setOf("one", "uno", "1")

        private val Numbers: Map<String, Long> = HashMap<String, Long>().also { out ->
            "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty"
                .split(' ').forEachIndexed { i, w -> out[w] = i.toLong() }
            "thirty forty fifty sixty seventy eighty ninety".split(' ').forEachIndexed { i, w -> out[w] = 30L + i * 10 }
            out["hundred"] = 100
            out["thousand"] = 1_000
            out["million"] = 1_000_000
            out["billion"] = 1_000_000_000
            // "Once" is left out: in English it isn't a number.
            "cero uno dos tres cuatro cinco seis siete ocho nueve diez".split(' ').forEachIndexed { i, w -> out[w] = i.toLong() }
        }

        private fun number(word: String): Long? =
            Numbers[word] ?: if (word.length in 1..9 && word.all { it in '0'..'9' }) word.toLong() else null
    }
}
