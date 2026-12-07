package com.sags.german.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * GPT models on Azure OpenAI (paid from the user's Azure credit), via the REST chat-completions API.
 * [endpoint] is the resource URL from the Azure portal, [deployment] the name given to the deployed model.
 */
class AzureOpenAiBackend(endpoint: String, private val apiKey: String, private val deployment: String) : AiBackend {

    private val base = normalizeEndpoint(endpoint)

    companion object {
        private const val API_VERSION = "2024-10-21"

        /** Accepts the plain resource URL or a full "target URI" copied from the portal. */
        fun normalizeEndpoint(raw: String): String {
            var e = raw.trim().trimEnd('/')
            if (!e.startsWith("http")) e = "https://$e"
            val cut = listOf("/openai", "/api/projects", "/models").map { e.indexOf(it) }.filter { it > 8 }.minOrNull()
            return if (cut != null) e.substring(0, cut) else e
        }
    }

    override suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String =
        withContext(Dispatchers.IO) {
            val name = deployment.trim()
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user))
            fun body(tokenField: String) = JSONObject()
                .put("model", name).put("messages", messages).put(tokenField, maxTokens)

            // The v1 API works for every model deployed in Foundry (also non-OpenAI ones sold by Azure);
            // older resources only know the per-deployment URL, so fall back to that on 404.
            val v1 = "$base/openai/v1/chat/completions"
            val classic = "$base/openai/deployments/$name/chat/completions?api-version=$API_VERSION"
            var url = v1
            var (code, text) = post(url, body("max_completion_tokens"))
            if (code == 404) {
                url = classic
                val r = post(url, body("max_completion_tokens")); code = r.first; text = r.second
            }
            // newer models want max_completion_tokens, some older ones only know max_tokens
            if (code == 400 && text.contains("max_completion_tokens")) {
                val r = post(url, body("max_tokens")); code = r.first; text = r.second
            }
            // some of the newest models only support the Responses API
            if (code == 400 && RESPONSES_ONLY.any { text.contains(it, ignoreCase = true) }) {
                val r = post(
                    "$base/openai/v1/responses",
                    JSONObject().put("model", name).put("instructions", system).put("input", user)
                        .put("max_output_tokens", maxTokens),
                )
                code = r.first; text = r.second
                if (code == 200) return@withContext responsesText(text)
            }
            when (code) {
                200 -> Unit
                401, 403 -> throw AiException("Azure rejected the key. Check the Azure OpenAI key in Settings.")
                404 -> throw AiException("Azure couldn't find the deployment \"$deployment\". Check the endpoint and deployment name.")
                429 -> throw AiException("Azure rate limit reached – wait a moment and try again.")
                else -> throw AiException("Azure OpenAI error ($code): ${errorMessage(text)}")
            }
            val choice = JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                ?: throw AiException("Azure OpenAI returned no answer.")
            if (choice.optString("finish_reason") == "content_filter") {
                throw AiException("Azure's content filter blocked this answer.")
            }
            choice.optJSONObject("message")?.optString("content").orEmpty()
        }

    /** Error texts meaning "this model doesn't do chat completions, use /responses". */
    private val RESPONSES_ONLY = listOf("OperationNotSupported", "responses api", "/responses", "chat completions operation")

    /** Joins the output_text parts of a Responses API answer. */
    private fun responsesText(text: String): String {
        val o = JSONObject(text)
        o.optString("output_text").takeIf { it.isNotBlank() }?.let { return it }
        val out = StringBuilder()
        val items = o.optJSONArray("output") ?: JSONArray()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            if (item.optString("type") != "message") continue
            val parts = item.optJSONArray("content") ?: continue
            for (j in 0 until parts.length()) {
                val p = parts.optJSONObject(j) ?: continue
                if (p.optString("type") == "output_text") out.append(p.optString("text"))
            }
        }
        if (out.isEmpty()) throw AiException("The model returned no text.")
        return out.toString()
    }

    private fun post(url: String, body: JSONObject): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 180_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("api-key", apiKey.trim())
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return code to text
        } catch (e: IOException) {
            throw AiException("No connection to Azure. Are you online? (${e.javaClass.simpleName})")
        } finally {
            c.disconnect()
        }
    }

    private fun errorMessage(text: String): String =
        runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull()?.take(200)
            ?: text.take(200)
}
