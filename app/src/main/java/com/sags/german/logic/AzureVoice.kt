package com.sags.german.logic

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Natural neural voices from Azure Speech (free tier: 0.5 million characters a month). */
object AzureVoices {
    /** name to label – German, Austrian and Swiss voices. */
    val options = listOf(
        "de-DE-KatjaNeural" to "Katja · German, female",
        "de-DE-ConradNeural" to "Conrad · German, male",
        "de-DE-SeraphinaMultilingualNeural" to "Seraphina · German, female, very natural",
        "de-DE-FlorianMultilingualNeural" to "Florian · German, male, very natural",
        "de-DE-AmalaNeural" to "Amala · German, female",
        "de-DE-KillianNeural" to "Killian · German, male",
        "de-AT-IngridNeural" to "Ingrid · Austrian, female",
        "de-AT-JonasNeural" to "Jonas · Austrian, male",
        "de-CH-LeniNeural" to "Leni · Swiss, female",
        "de-CH-JanNeural" to "Jan · Swiss, male",
    )
    const val DEFAULT = "de-DE-SeraphinaMultilingualNeural"
}

class AzureSpeechException(message: String) : Exception(message)

/** Fetches speech audio from Azure and keeps it in the app's cache, so each sentence is downloaded once. */
class AzureVoice(context: Context) {
    private val dir = File(context.cacheDir, "tts").apply { mkdirs() }

    private fun cacheFile(voice: String, rate: Float, text: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest("$voice|$rate|$text".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.mp3")
    }

    fun cached(voice: String, rate: Float, text: String): File? =
        cacheFile(voice, rate, text).takeIf { it.exists() && it.length() > 0 }

    /** [endpoint]: any URL of the Foundry / Azure AI resource – the voices are served from the same resource. */
    suspend fun audio(key: String, endpoint: String, voice: String, rate: Float, text: String): File =
        withContext(Dispatchers.IO) {
            cached(voice, rate, text)?.let { return@withContext it }
            val locale = voice.split("-").take(2).joinToString("-")
            val pct = ((rate - 0.95f) * 100).toInt().coerceIn(-50, 50)
            val ssml = """<speak version="1.0" xmlns="http://www.w3.org/2001/10/synthesis" xml:lang="$locale">""" +
                """<voice name="$voice"><prosody rate="${if (pct >= 0) "+" else ""}$pct%">${escape(text)}</prosody></voice></speak>"""
            val url = com.sags.german.ai.AzureOpenAiBackend.normalizeEndpoint(endpoint) + "/tts/cognitiveservices/v1"
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 10_000; c.readTimeout = 20_000
                c.doOutput = true
                c.setRequestProperty("Ocp-Apim-Subscription-Key", key.trim())
                c.setRequestProperty("Content-Type", "application/ssml+xml")
                c.setRequestProperty("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
                c.setRequestProperty("User-Agent", "SagsAufDeutsch")
                c.outputStream.use { it.write(ssml.toByteArray(Charsets.UTF_8)) }
                when (val code = c.responseCode) {
                    200 -> Unit
                    401, 403 -> throw AzureSpeechException("Azure rejected the key for voices – check the Azure key in Settings.")
                    400 -> throw AzureSpeechException("Azure didn't accept the voice \"$voice\".")
                    404 -> throw AzureSpeechException("No Azure voices at this endpoint – check the endpoint in Settings.")
                    429 -> throw AzureSpeechException("Azure Speech free limit reached for now – using the phone voice.")
                    else -> throw AzureSpeechException("Azure Speech error ($code).")
                }
                val out = cacheFile(voice, rate, text)
                val tmp = File(out.path + ".part")
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (!tmp.renameTo(out)) tmp.copyTo(out, overwrite = true).also { tmp.delete() }
                out
            } catch (e: IOException) {
                throw AzureSpeechException("No connection to Azure Speech (${e.javaClass.simpleName}).")
            } finally {
                c.disconnect()
            }
        }

    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&apos;")
}
