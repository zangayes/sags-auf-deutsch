package com.sags.german.logic

import java.text.Normalizer

enum class Verdict { CORRECT, CLOSE, WRONG }

data class MatchResult(
    val verdict: Verdict,
    val score: Double,
    /** The accepted answer closest to what the user said. */
    val best: String,
    /** Words of [best] with whether the user produced them. */
    val diff: List<Pair<String, Boolean>>,
)

object Matcher {
    private const val CLOSE_AT = 0.75

    /** Spoken short forms mapped to their full form. */
    private val SHORT_FORMS = mapOf(
        "ne" to "eine", "nen" to "einen", "nem" to "einem", "ner" to "einer",
        "grad" to "gerade", "nix" to "nichts", "nich" to "nicht", "is" to "ist",
        "nee" to "nein", "noe" to "nein", "nochmal" to "noch mal", "son" to "so ein",
    )

    /** Stems whose "-e" ending carries grammar (gender/case), so it must not be dropped. */
    private val KEEP_E = setOf(
        "ein", "kein", "mein", "dein", "sein", "ihr", "unser", "euer", "eur",
        "dies", "jen", "welch", "solch", "manch", "all", "jed", "viel", "wenig",
    )

    /**
     * Normalises German text for lenient comparison: lower case, no punctuation,
     * umlaut spellings unified, "geht's" -> "geht es", spoken short forms expanded,
     * and the colloquially dropped verb "-e" ignored ("hab"/"habe", "steh"/"stehe")
     * while keeping endings that matter ("mein"/"meine" stay different).
     */
    fun normalize(s: String): String {
        var t = s.lowercase()
            .replace("ß", "ss")
            .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")
            .replace(Regex("[’'`]s\\b"), " es")
            .replace("’", "").replace("'", "").replace("`", "")
        t = Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        t = t.replace(Regex("[^a-z0-9 ]"), " ")
        return t.split(' ').filter { it.isNotBlank() }
            .flatMap { w -> (SHORT_FORMS[w] ?: w).split(' ') }
            .joinToString(" ") { w ->
                if (w.length > 3 && w.endsWith("e") && w.dropLast(1) !in KEEP_E) w.dropLast(1) else w
            }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return prev[b.length]
    }

    fun similarity(a: String, b: String): Double {
        val na = normalize(a); val nb = normalize(b)
        val max = maxOf(na.length, nb.length)
        if (max == 0) return 1.0
        // also compare without spaces ("gehts" vs "geht s")
        val d1 = levenshtein(na, nb)
        val d2 = levenshtein(na.replace(" ", ""), nb.replace(" ", ""))
        return 1.0 - minOf(d1, d2).toDouble() / max
    }

    /** Compares a user's sentence with all accepted answers (any of several attempts, e.g. speech alternatives). */
    fun check(attempts: List<String>, accepted: List<String>): MatchResult {
        var bestScore = -1.0
        var bestAns = accepted.first()
        var bestAttempt = attempts.firstOrNull() ?: ""
        for (a in attempts) for (ref in accepted) {
            val s = similarity(a, ref)
            if (s > bestScore) { bestScore = s; bestAns = ref; bestAttempt = a }
        }
        val exact = normalize(bestAttempt).replace(" ", "") == normalize(bestAns).replace(" ", "")
        val verdict = when {
            exact -> Verdict.CORRECT
            bestScore >= CLOSE_AT -> Verdict.CLOSE
            else -> Verdict.WRONG
        }
        return MatchResult(verdict, bestScore, bestAns, wordDiff(bestAttempt, bestAns))
    }

    /** Checks a single gap word. Allows one typo in longer words. */
    fun checkWord(input: String, answer: String): Verdict {
        val a = normalize(input); val b = normalize(answer)
        if (a == b) return Verdict.CORRECT
        if (b.length >= 5 && levenshtein(a, b) <= 1) return Verdict.CLOSE
        return Verdict.WRONG
    }

    /** Marks each word of [reference] as matched/unmatched using an LCS over normalised words. */
    fun wordDiff(user: String, reference: String): List<Pair<String, Boolean>> {
        val refWords = reference.split(Regex("\\s+")).filter { it.isNotBlank() }
        // one written word can normalise to several ("geht's" -> "geht es"); diff on the parts
        val owner = ArrayList<Int>()
        val r = ArrayList<String>()
        refWords.forEachIndexed { idx, w ->
            normalize(w).split(' ').filter { it.isNotBlank() }.forEach { part -> r += part; owner += idx }
        }
        val u = normalize(user).split(' ').filter { it.isNotBlank() }
        val n = r.size; val m = u.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        // Words are compared strictly (after normalisation), so a wrong ending gets highlighted.
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            dp[i][j] = if (r[i] == u[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        }
        val matched = BooleanArray(n)
        var i = 0; var j = 0
        while (i < n && j < m) {
            when {
                r[i] == u[j] -> { matched[i] = true; i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }
        val wordOk = BooleanArray(refWords.size) { true }
        for (k in 0 until n) if (!matched[k]) wordOk[owner[k]] = false
        return refWords.mapIndexed { idx, w -> w to wordOk[idx] }
    }
}
