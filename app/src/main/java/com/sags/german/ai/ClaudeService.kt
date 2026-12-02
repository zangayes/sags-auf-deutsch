package com.sags.german.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.sags.german.data.Card
import com.sags.german.data.CardIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class AiGrade(
    val verdict: String,      // "correct" | "minor" | "wrong"
    val feedback: String,
    val corrected: String?,
    val natural: String?,
) {
    val countsAsCorrect get() = verdict == "correct" || verdict == "minor"
}

class AiException(message: String) : Exception(message)

object ClaudeModels {
    val options = listOf(
        "claude-opus-5-5" to "Claude Opus 5.5 – best feedback",
        "claude-sonnet-5-5" to "Claude Sonnet 5.5 – balanced",
        "claude-haiku-5-5" to "Claude Haiku 5.5 – cheapest",
    )
}

/** Talks to the Claude API with the official Anthropic Java SDK. */
class ClaudeService {
    private var client: AnthropicClient? = null
    private var clientKey: String? = null

    private fun client(apiKey: String): AnthropicClient {
        if (client == null || clientKey != apiKey) {
            client?.close()
            client = AnthropicOkHttpClient.builder().apiKey(apiKey).build()
            clientKey = apiKey
        }
        return client!!
    }

    private fun baseParams(model: String, system: String, user: String, maxTokens: Long, effort: OutputConfig.Effort) =
        MessageCreateParams.builder()
            .model(model)
            .maxTokens(maxTokens)
            .system(system)
            .addUserMessage(user)
            .outputConfig(OutputConfig.builder().effort(effort).build())
            .apply {
                // Server-side refusal fallback (Opus/Sonnet 5.5 only; Haiku has none).
                if (model != "claude-haiku-5-5") {
                    putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                }
            }
            .build()

    private suspend fun call(apiKey: String, params: MessageCreateParams): String = withContext(Dispatchers.IO) {
        val msg: Message = try {
            client(apiKey).messages().create(params)
        } catch (e: UnauthorizedException) {
            throw AiException("Your API key was rejected. Check it in Settings.")
        } catch (e: PermissionDeniedException) {
            throw AiException("This API key isn't allowed to use that model.")
        } catch (e: RateLimitException) {
            throw AiException("Rate limited – wait a moment and try again.")
        } catch (e: AnthropicServiceException) {
            throw AiException("Claude API error (${e.statusCode()}). Try again later.")
        } catch (e: AnthropicIoException) {
            throw AiException("No connection to Claude. Are you online?")
        }
        if (msg.stopReason().orElse(null) == StopReason.REFUSAL) {
            throw AiException("Claude declined this request.")
        }
        msg.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
    }

    suspend fun grade(apiKey: String, model: String, card: Card, answer: String): AiGrade {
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
        val text = call(apiKey, baseParams(model, system, user, 4000L, OutputConfig.Effort.LOW))
        val o = extractJsonObject(text) ?: throw AiException("Couldn't read Claude's answer.")
        return AiGrade(
            verdict = o.optString("verdict", "wrong").lowercase(),
            feedback = o.optString("feedback", ""),
            corrected = o.optString("corrected").takeIf { it.isNotBlank() && it != "null" },
            natural = o.optString("natural").takeIf { it.isNotBlank() && it != "null" },
        )
    }

    suspend fun generate(apiKey: String, model: String, category: String, count: Int, existing: List<Card>): List<Card> {
        val catDesc = when (category) {
            "everyday" -> "everyday conversation: small talk, plans, shops, phone calls, neighbours, transport, reactions"
            "idioms" -> "German idioms and Redewendungen that natives actually use in conversation"
            "work" -> "work and opinions: meetings, emails, agreeing/disagreeing politely, hedging, arguing a point"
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
        val text = call(apiKey, baseParams(model, system, user, 16000L, OutputConfig.Effort.MEDIUM))
        val arr = extractJsonArray(text) ?: throw AiException("Couldn't read the generated sentences.")
        val stamp = System.currentTimeMillis()
        val out = ArrayList<Card>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            o.put("id", "g$stamp-$i"); o.put("cat", category)
            val card = CardIO.parseOne(o, custom = true) ?: continue
            // Drop the gap if the model broke the rules, the card still works for translation.
            out += if (card.gap != null && !card.hasGap) card.copy(gap = null, wrong = emptyList()) else card
        }
        if (out.isEmpty()) throw AiException("Claude didn't return any usable sentences.")
        return out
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
