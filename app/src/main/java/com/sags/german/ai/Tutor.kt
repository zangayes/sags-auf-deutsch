package com.sags.german.ai

import com.sags.german.data.Card
import com.sags.german.data.CardIO
import org.json.JSONArray
import org.json.JSONObject

/** One AI provider: sends a system + user prompt, returns the text answer. */
interface AiBackend {
    suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String
}

open class AiException(message: String) : Exception(message)

data class AiGrade(
    val verdict: String,      // "correct" | "minor" | "wrong"
    val feedback: String,
    val corrected: String?,
    val natural: String?,
) {
    val countsAsCorrect get() = verdict == "correct" || verdict == "minor"
}

/** Grading and sentence generation – the same prompts for every provider. */
object Tutor {

    suspend fun grade(ai: AiBackend, card: Card, answer: String): AiGrade {
        val system = """
            You are a friendly, precise German teacher for a C1-level learner who wants to sound natural in everyday spoken German.
            The learner sees an English prompt and says or types a German version. Judge whether their German conveys the same meaning naturally and correctly.
            Accept any natural alternative wording – the reference answers are only examples. Speech-to-text input may lack punctuation and capitalisation; ignore that.
            Verdicts: "correct" = natural and correct; "minor" = understandable and basically right, but with a small error or slightly unidiomatic; "wrong" = meaning wrong, a serious grammar error, or very unnatural.
            Reply with ONLY a JSON object, no markdown fences:
            {"verdict":"correct|minor|wrong","feedback":"1-3 short sentences in English explaining what is good or wrong (mention case/gender/word order/idiom issues specifically)","corrected":"the learner's sentence with minimal fixes, or null if nothing to fix","natural":"how a native speaker would most naturally say it in this situation"}
        """.trimIndent()
        val user = buildString {
            appendLine("English prompt: ${card.en}")
            card.ctx?.let { appendLine("Situation: $it") }
            appendLine("Reference answers: ${card.de.joinToString(" | ")}")
            appendLine("Learner's answer: $answer")
        }
        val text = ai.complete(system, user, 4000L, longTask = false)
        val o = extractJsonObject(text) ?: throw AiException("Couldn't read the AI's answer.")
        return AiGrade(
            verdict = o.optString("verdict", "wrong").lowercase(),
            feedback = o.optString("feedback", ""),
            corrected = o.optString("corrected").takeIf { it.isNotBlank() && it != "null" },
            natural = o.optString("natural").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    suspend fun generate(ai: AiBackend, category: String, count: Int, existing: List<Card>): List<Card> {
        val catDesc = when (category) {
            "friends" -> "talking with friends and flatmates: making and cancelling plans, texting, WG life, small talk, reactions"
            "errands" -> "errands and appointments: doctor, pharmacy, Bürgeramt, bank, landlord, shops, post office, phone calls with customer service"
            "opinions" -> "discussions: giving an opinion, agreeing and disagreeing, explaining something, telling what happened"
            "idioms" -> "German idioms and Redewendungen that natives actually use in conversation"
            "work" -> "work: meetings, emails, video calls, colleagues"
            else -> "colloquial spoken German (Umgangssprache): particles like halt/eben/doch/mal, slang, casual reactions"
        }
        val system = """
            You create practice items for a C1 German learner whose weak spot is producing natural spoken German quickly.
            Avoid textbook sentences; use what natives really say. Each item has an English prompt and several natural German versions.
            Reply with ONLY a JSON array, no markdown fences. Each element:
            {"en":"English prompt","ctx":"short situation hint or empty string","de":["most natural German","alternative","alternative"],"note":"short English note on the key phrase or a typical learner trap","gap":"ONE key word copied exactly from de[0] (an idiomatic word, particle or preposition)","wrong":["3 plausible but wrong single words for the gap"]}
            The gap word MUST appear exactly, as a whole word, in de[0]. The wrong words must clearly not fit (no valid synonyms).
        """.trimIndent()
        val avoid = existing.filter { it.cat == category }.takeLast(150).joinToString("\n") { "- " + it.de.first() }
        val user = "Create $count new items for the category: $catDesc.\nDo not repeat these existing ones:\n$avoid"
        val text = ai.complete(system, user, 16000L, longTask = true)
        val arr = extractJsonArray(text) ?: throw AiException("Couldn't read the generated sentences.")
        val stamp = System.currentTimeMillis()
        val out = ArrayList<Card>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            o.put("id", "g$stamp-$i"); o.put("cat", category)
            val card = CardIO.parseOne(o, custom = true) ?: continue
            // Drop the gap if the model broke the rules; the card still works for translation.
            out += if (card.gap != null && !card.hasGap) card.copy(gap = null, wrong = emptyList()) else card
        }
        if (out.isEmpty()) throw AiException("The AI didn't return any usable sentences.")
        return out
    }

    /**
     * "I wanted to say …": turns something the learner couldn't express in a real conversation
     * into a practice card with natural spoken German.
     */
    suspend fun phrase(ai: AiBackend, wanted: String, situation: String): Card {
        val system = """
            You help a C1 German learner who couldn't find the words in a real conversation in Germany.
            They tell you what they wanted to say – in English, in broken German, or mixed – and maybe the situation.
            Produce what a native speaker would naturally SAY there: spoken everyday German, in the register the situation needs
            (casual "du" with friends and flatmates, polite "Sie" at offices, doctors, shops, on the phone). Not textbook German.
            Reply with ONLY a JSON object, no markdown fences:
            {"en":"short, natural English version of what they meant (this is the prompt they will practise with)","ctx":"short situation hint, or empty string","de":["most natural German","alternative","alternative"],"note":"one short English tip about the key phrase or a typical learner trap","gap":"ONE key word copied exactly from de[0]","wrong":["3 plausible but wrong single words for the gap"]}
            The gap word MUST appear as a whole word in de[0]; the wrong words must clearly not fit.
        """.trimIndent()
        val user = buildString {
            appendLine("What I wanted to say: ${wanted.trim()}")
            if (situation.isNotBlank()) appendLine("Situation: ${situation.trim()}")
        }
        val text = ai.complete(system, user, 4000L, longTask = false)
        val o = extractJsonObject(text) ?: throw AiException("Couldn't read the AI's answer.")
        o.put("id", "m${System.currentTimeMillis()}")
        o.put("cat", com.sags.german.data.Categories.MINE)
        val card = CardIO.parseOne(o, custom = true) ?: throw AiException("The AI didn't return a usable sentence.")
        return if (card.gap != null && !card.hasGap) card.copy(gap = null, wrong = emptyList()) else card
    }

    private fun extractJsonObject(text: String): JSONObject? {
        val s = text.indexOf('{'); val e = text.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return runCatching { JSONObject(text.substring(s, e + 1)) }.getOrNull()
    }

    private fun extractJsonArray(text: String): JSONArray? {
        val s = text.indexOf('['); val e = text.lastIndexOf(']')
        if (s < 0 || e <= s) return null
        return runCatching { JSONArray(text.substring(s, e + 1)) }.getOrNull()
    }
}
