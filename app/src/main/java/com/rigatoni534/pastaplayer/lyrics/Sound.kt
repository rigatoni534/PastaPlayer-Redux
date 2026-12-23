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
    /** M, n, ng: hummed through the nose. */
    Nasal(false, 0.8f, 0.2f, -0.2f, -0.1f, -0.1f, 0.0f, -0.1f, -0.3f, -0.3f),
    /** L, r, w, y: a vowel going somewhere. */
    Glide(false, 0.7f, 0.6f, 0.2f, 0.1f, 0.1f, 0.0f, -0.1f, -0.3f, -0.3f),
    /** S, sh, ch, z: all hiss. */
    Hiss(false, -0.7f, -0.7f, -0.6f, -0.4f, -0.1f, 0.4f, 0.8f, 1.8f, 1.8f),
    /** F, th, h, v: soft air. */
    Air(false, -0.3f, -0.4f, -0.5f, -0.4f, -0.3f, -0.1f, 0.0f, 0.4f, 0.4f),
    /** P, t, k: a stop, then a tick. */
    Stop(false, -0.6f, -0.7f, -0.7f, -0.5f, -0.4f, -0.1f, 0.1f, 0.4f, 0.4f),
    /** B, d, g: a stop with the voice still in it. */
    Tap(false, -0.2f, -0.4f, -0.5f, -0.5f, -0.4f, -0.3f, -0.2f, 0.0f, 0.0f),
    ;

    val like: FloatArray = like

    /** One sound of a word; [syllable] if it's where a new syllable's vowel is. */
    class Piece(val sound: Sound, val syllable: Boolean)

    companion object {
        /** How many bands a voice's colour has. */
        const val Dims = 9

        private const val Vowels = "aeiouy"

        /**
         * Words that aren't said the way they're spelled, among those songs use most. A letter for each
         * sound: capitals are vowels (a small i or u after one is where it slides to), m is [Nasal], l
         * [Glide], h [Hiss], f [Air], t [Stop] and d [Tap].
         */
        private val known: Map<String, String> = (
            "the=fA you=lU one=lAm once=lAmh are=Al was=lAh said=hEd love=lAf loves=lAfh loved=lAfd loving=lAfIm lover=lAfEl come=tAm " +
                "some=hAm done=dAm none=mAm gone=dOm through=flU though=fOu know=mOu knows=mOuh now=mAu how=fAu down=dAum out=Aut " +
                "about=AdAut around=AlAumd sound=hAumd found=fAumd night=mAit right=lAit light=lAit fight=fAit my=mAi by=dAi why=lAi " +
                "try=tlAi cry=tlAi sky=htAi fly=flAi high=fAi i=Ai im=Aim ill=Ail ive=Aif id=Aid dont=dOumt wont=lOumt cant=tAmt " +
                "could=tUd would=lUd should=hUd have=fAf give=dIf live=lIf eyes=Aih your=lOl youre=lOl yours=lOlh youll=lUl youve=lUf " +
                "they=fEi there=fEl theres=fElh their=fEl where=lEl were=lEl what=lAt whats=lAth who=fU do=dU to=tU too=tU two=tU " +
                "into=ImtU every=EflI everybody=EflIdAdI everything=EflIfIm heart=fAlt world=lElld girl=dEll girls=dEllh never=mEfEl " +
                "ever=EfEl over=OufEl forever=fOlEfEl away=AlEi again=AdEm baby=dEidI people=tItAl money=mAmI nothing=mAfIm " +
                "something=hAmfIm because=dItOh cause=tOh alright=OlAit tonight=tUmAit together=tUdEfEl only=OumlI woman=lUmAm " +
                "women=lImEm enough=ImAf yeah=lEA oh=Ou ooh=U whoa=lOu hey=fEi of=Af is=Ih his=fIh this=fIh these=fIh us=Ah use=lUh " +
                "new=mU few=flU friend=flEmd friends=flEmdh great=dlEit break=dlEit heard=fEld head=fEd dead=dEd ready=lEdI been=dIm " +
                "any=EmI many=mEmI gonna=dAmA wanna=lAmA gotta=dAdA so=hOu go=dOu no=mOu old=Ould cold=tOuld hold=fOuld told=tOuld " +
                "mind=mAimd find=fAimd kind=tAimd behind=dIfAimd time=tAim times=tAimh life=lAif die=dAi lie=lAi our=Aul hour=Aul " +
                "power=tAuEl talk=tOt walk=lOt day=dEi say=hEi way=lEi stay=htEi play=tlEi make=mEit take=tEit sure=hUl beautiful=dlUdIfUl"
            ).split(' ').associate { it.substringBefore('=') to it.substringAfter('=') }

        /** How many syllables [word] has, if it's one of the [known] ones: "every" is sung as two. */
        fun sung(word: String): Int? = known[word]?.count { it in "AEIOU" }

        private fun spelled(code: String): List<Piece> = code.map { c ->
            when (c) {
                'A' -> Piece(A, true)
                'E' -> Piece(E, true)
                'I' -> Piece(I, true)
                'O' -> Piece(O, true)
                'U' -> Piece(U, true)
                'i' -> Piece(I, false)
                'u' -> Piece(U, false)
                'm' -> Piece(Nasal, false)
                'l' -> Piece(Glide, false)
                'h' -> Piece(Hiss, false)
                'f' -> Piece(Air, false)
                't' -> Piece(Stop, false)
                else -> Piece(Tap, false)
            }
        }

        /** The sounds of a word, going by its spelling. Other alphabets come out as plain syllables. */
        fun of(word: String, syllables: Int): List<Piece> {
            val w = java.text.Normalizer.normalize(word.lowercase(), java.text.Normalizer.Form.NFD).filter { it.isLetterOrDigit() }
            if (w.isEmpty() || w.any { it !in 'a'..'z' }) return List(syllables.coerceAtLeast(1)) { Piece(A, true) }.flatMap { listOf(Piece(Stop, false), it) }
            known[w]?.let { return spelled(it) }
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
                    two == "ng" || two == "kn" -> Nasal to 2
                    two == "wr" -> Glide to 2
                    two == "gh" -> null to 2
                    two == "ck" || two == "qu" -> Stop to 2
                    c in "szx" -> Hiss to 1
                    c == 'c' && i + 1 < w.length && w[i + 1] in "eiy" || c == 'j' -> Hiss to 1
                    c in "mn" -> Nasal to 1
                    c in "lrwy" -> Glide to 1
                    c in "bdg" -> Tap to 1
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
