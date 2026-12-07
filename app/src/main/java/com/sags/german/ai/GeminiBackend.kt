package com.sags.german.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Google Gemini via its OpenAI-compatible endpoint, with a free API key from aistudio.google.com.
 * The free tier has a small daily limit; [AiLimitException] tells the caller to fall back.
 */
class GeminiBackend(private val apiKey: String, private val model: String) : AiBackend {

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-latest"
        private const val URL_CHAT = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
    }

    override suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String =
        withContext(Dispatchers.IO) {
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user))
            fun body(tokenField: String) = JSONObject()
                .put("model", model.trim()).put("messages", messages).put(tokenField, maxTokens)

            var (code, text) = post(body("max_completion_tokens"))
            if (code == 400 && text.contains("max_completion_tokens")) {
                val r = post(body("max_tokens")); code = r.first; text = r.second
            }
            when (code) {
                200 -> Unit
                400 -> if (text.contains("API key", ignoreCase = true)) {
                    throw AiException("Google rejected the Gemini key. Check it in Settings.")
                } else throw AiException("Gemini error: ${errorMessage(text)}")
                401, 403 -> throw AiException("Google rejected the Gemini key. Check it in Settings.")
                404 -> throw AiException("Gemini doesn't know the model \"$model\".")
                429 -> throw AiLimitException("Gemini's free limit is used up for now.")
                else -> throw AiException("Gemini error ($code): ${errorMessage(text)}")
            }
            val choice = JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                ?: throw AiException("Gemini returned no answer.")
            choice.optJSONObject("message")?.optString("content").orEmpty()
                .ifBlank { throw AiException("Gemini returned an empty answer.") }
        }

    private fun post(body: JSONObject): Pair<Int, String> {
        val c = URL(URL_CHAT).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 180_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            return code to stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        } catch (e: IOException) {
            throw AiException("No connection to Gemini. Are you online? (${e.javaClass.simpleName})")
        } finally {
            c.disconnect()
        }
    }

    private fun errorMessage(text: String): String {
        val root = runCatching { JSONArray(text).getJSONObject(0) }.getOrNull()
            ?: runCatching { JSONObject(text) }.getOrNull()
        return root?.optJSONObject("error")?.optString("message")?.take(200) ?: text.take(200)
    }
}

/** The free limit (or a temporary limit) was reached – a fallback provider may take over. */
class AiLimitException(message: String) : AiException(message)

/**
 * Uses [primary] (Gemini, free) and switches to [backup] (Azure) whenever the primary fails –
 * most often because its free daily limit is used up.
 */
class FallbackBackend(private val primary: AiBackend, private val backup: AiBackend) : AiBackend {
    override suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String =
        try {
            primary.complete(system, user, maxTokens, longTask)
        } catch (e: AiException) {
            backup.complete(system, user, maxTokens, longTask)
        }
}
