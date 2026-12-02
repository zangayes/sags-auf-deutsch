package com.sags.german.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.sags.german.BuildConfig
import com.sags.german.data.Card
import com.sags.german.data.CardIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Online updates from the GitHub repo in [BuildConfig.UPDATE_REPO]:
 *  - sentences: the repo's cards.json (merged with the built-in deck, no reinstall needed)
 *  - app: the latest GitHub release, tagged "v<versionCode>", with the APK attached
 */
object Updater {
    private val repo get() = BuildConfig.UPDATE_REPO
    val configured: Boolean get() = repo.isNotBlank() && !repo.startsWith("OWNER/")

    private val cardsUrl get() = "https://raw.githubusercontent.com/$repo/main/app/src/main/assets/cards.json"
    private val releaseUrl get() = "https://api.github.com/repos/$repo/releases/latest"

    private fun remoteFile(context: Context) = File(context.filesDir, "cards_remote.json")

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "SagsAufDeutsch-Android")
        c.setRequestProperty("Cache-Control", "no-cache")
        try {
            if (c.responseCode != 200) throw Exception("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    // ------------------------------------------------------------ sentences

    /** Built-in deck with the downloaded deck on top: same id -> downloaded version wins. */
    fun mergedDeck(context: Context, builtIn: List<Card>): List<Card> {
        val f = remoteFile(context)
        if (!f.exists()) return builtIn
        val remote = runCatching { CardIO.parse(f.readText(), custom = false) }.getOrNull() ?: return builtIn
        val byId = LinkedHashMap<String, Card>()
        builtIn.forEach { byId[it.id] = it }
        remote.forEach { byId[it.id] = it }
        return byId.values.toList()
    }

    /** Downloads the latest sentences. Returns the new deck. */
    suspend fun refreshSentences(context: Context, builtIn: List<Card>): List<Card> = withContext(Dispatchers.IO) {
        val text = get(cardsUrl)
        val cards = CardIO.parse(text, custom = false)
        // a broken or truncated file must never replace the deck
        require(cards.size >= 50) { "Downloaded sentence list looks incomplete." }
        remoteFile(context).writeText(text)
        mergedDeck(context, builtIn)
    }

    // ------------------------------------------------------------ app

    /** versionCode = internal build number (from the tag "vN"), name = what the user sees ("1.1"). */
    data class Release(val versionCode: Int, val apkUrl: String, val notes: String, val name: String)

    /** Returns the latest release if it is newer than the installed app, else null. */
    suspend fun checkApp(): Release? = withContext(Dispatchers.IO) {
        val o = JSONObject(get(releaseUrl))
        val code = o.optString("tag_name").removePrefix("v").toIntOrNull() ?: return@withContext null
        if (code <= BuildConfig.VERSION_CODE) return@withContext null
        val assets = o.optJSONArray("assets") ?: return@withContext null
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk") } ?: return@withContext null
        Release(
            code, apk.getString("browser_download_url"), o.optString("body").trim(),
            name = o.optString("name").removePrefix("Version ").ifBlank { code.toString() },
        )
    }

    /** Downloads the APK into the cache, reporting progress 0..1. */
    suspend fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "sags-v${release.versionCode}.apk")
        var url = release.apkUrl
        // follow GitHub's redirect to its download host by hand (cross-host redirects aren't automatic)
        repeat(5) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000; c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", "SagsAufDeutsch-Android")
            try {
                when (c.responseCode) {
                    in 300..399 -> { url = c.getHeaderField("Location"); return@repeat }
                    200 -> {
                        val total = c.contentLengthLong.takeIf { it > 0 } ?: -1L
                        c.inputStream.use { input ->
                            out.outputStream().use { o ->
                                val buf = ByteArray(64 * 1024)
                                var done = 0L
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    o.write(buf, 0, n); done += n
                                    if (total > 0) onProgress(done.toFloat() / total)
                                }
                            }
                        }
                        return@withContext out
                    }
                    else -> throw Exception("Download failed (HTTP ${c.responseCode})")
                }
            } finally { c.disconnect() }
        }
        throw Exception("Too many redirects")
    }

    /** Android must allow this app to install updates ("Install unknown apps"). */
    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Opens Android's install confirmation for the downloaded APK. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
