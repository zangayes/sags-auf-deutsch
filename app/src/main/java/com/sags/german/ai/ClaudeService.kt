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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ClaudeModels {
    val options = listOf(
        "claude-opus-5-5" to "Claude Opus 5.5 – best feedback",
        "claude-sonnet-5-5" to "Claude Sonnet 5.5 – balanced",
        "claude-haiku-5-5" to "Claude Haiku 5.5 – cheapest",
    )
}

/** Claude via the official Anthropic Java SDK, with the user's own API key. */
class ClaudeBackend(private val apiKey: String, private val model: String) : AiBackend {

    companion object {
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
    }

    override suspend fun complete(system: String, user: String, maxTokens: Long, longTask: Boolean): String =
        withContext(Dispatchers.IO) {
            val params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .system(system)
                .addUserMessage(user)
                .outputConfig(
                    OutputConfig.builder()
                        .effort(if (longTask) OutputConfig.Effort.MEDIUM else OutputConfig.Effort.LOW)
                        .build()
                )
                .apply {
                    // Server-side refusal fallback (Opus/Sonnet 5.5 only; Haiku has none).
                    if (model != "claude-haiku-5-5") {
                        putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                        putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                    }
                }
                .build()
            val msg: Message = try {
                client(apiKey).messages().create(params)
            } catch (e: UnauthorizedException) {
                throw AiException("Your Claude API key was rejected. Check it in Settings.")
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
}
