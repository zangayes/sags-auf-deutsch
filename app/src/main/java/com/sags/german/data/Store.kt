package com.sags.german.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONObject
import java.time.LocalDate

/** Spaced-repetition state of one card. box 0 = new/failed, higher = better known. */
data class Srs(val box: Int, val due: Long)

/**
 * All persistent state, backed by SharedPreferences.
 *
 * Every read goes through [p], which also reads a Compose state counter, and every write bumps that
 * counter. So any screen showing a stored value redraws as soon as the value changes – no manual refresh.
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("sags", Context.MODE_PRIVATE)
    private val changes = mutableIntStateOf(0)
    // kept as a field: SharedPreferences only holds listeners weakly
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> changes.intValue++ }
    private val p: SharedPreferences
        get() { changes.intValue; return prefs }

    init { prefs.registerOnSharedPreferenceChangeListener(listener) }

    companion object {
        /** Days until the next review, indexed by box after a correct answer. */
        val INTERVALS = intArrayOf(1, 1, 3, 7, 14, 30, 60, 120)
        const val MAX_FREEZES = 2
        /** Box a sentence jumps to when it was known on first sight (INTERVALS[3] = 7 days). */
        const val KNOWN_BOX = 3
        const val DEFAULT_DEPLOYMENT = "gpt-4.1-mini"

        fun fixDeployment(raw: String): String {
            val t = raw.trim().replace(" ", "")
            return Regex("""^(gpt|GPT)(\d)""").replace(t) { "gpt-" + it.groupValues[2] }
        }
        fun today(): Long = LocalDate.now().toEpochDay()
    }

    // ---------- Settings ----------
    var dailyGoal: Int
        get() = p.getInt("goal", 10)
        set(v) = p.edit().putInt("goal", v).apply()

    var categories: Set<String>
        get() {
            val saved = p.getStringSet("cats", null)?.toSet() ?: return Categories.defaults
            // topics were renamed in 1.6 – old selections fall back to the new defaults
            return if (saved.any { it !in Categories.all }) Categories.defaults else saved
        }
        set(v) = p.edit().putStringSet("cats", v).apply()

    var reminderOn: Boolean
        get() = p.getBoolean("rem_on", false)
        set(v) = p.edit().putBoolean("rem_on", v).apply()

    var reminderHour: Int
        get() = p.getInt("rem_h", 19)
        set(v) = p.edit().putInt("rem_h", v).apply()

    var reminderMinute: Int
        get() = p.getInt("rem_m", 0)
        set(v) = p.edit().putInt("rem_m", v).apply()

    // ---------- Nudges (quiz notifications at flexible times) ----------
    /** "off", "few" (2/day), "normal" (4/day) or "often" (6/day). */
    var nudgeLevel: String
        get() = p.getString("nudge_level", "normal") ?: "normal"
        set(v) = p.edit().putString("nudge_level", v).apply()

    /** Waking-hours window for nudges, in minutes after midnight. */
    var nudgeFrom: Int
        get() = p.getInt("nudge_from", 9 * 60)
        set(v) = p.edit().putInt("nudge_from", v).apply()

    var nudgeUntil: Int
        get() = p.getInt("nudge_until", 22 * 60)
        set(v) = p.edit().putInt("nudge_until", v).apply()

    val nudgesToday: Int
        get() = if (p.getLong("nudge_day", -1) == today()) p.getInt("nudge_count", 0) else 0

    fun countNudge() = p.edit().putLong("nudge_day", today()).putInt("nudge_count", nudgesToday + 1).apply()

    var autoSpeak: Boolean
        get() = p.getBoolean("auto_speak", true)
        set(v) = p.edit().putBoolean("auto_speak", v).apply()

    var apiKey: String
        get() = p.getString("api_key", "") ?: ""
        set(v) = p.edit().putString("api_key", v.trim()).apply()

    var model: String
        get() = p.getString("model", "claude-opus-5-5") ?: "claude-opus-5-5"
        set(v) = p.edit().putString("model", v).apply()

    var autoAi: Boolean
        get() = p.getBoolean("auto_ai", true)
        set(v) = p.edit().putBoolean("auto_ai", v).apply()

    /** Text-to-speech engine package, voice name (null = default) and speed. */
    var ttsEngine: String?
        get() = p.getString("tts_engine", null)
        set(v) = p.edit().putString("tts_engine", v).apply()

    var ttsVoice: String?
        get() = p.getString("tts_voice", null)
        set(v) = p.edit().putString("tts_voice", v).apply()

    var ttsRate: Float
        get() = p.getFloat("tts_rate", 0.95f)
        set(v) = p.edit().putFloat("tts_rate", v).apply()

    // ---------- Azure (Microsoft Foundry): one endpoint + key for the AI tutor and the voices ----------
    var azureEndpoint: String
        get() = p.getString("az_ai_endpoint", "") ?: ""
        set(v) = p.edit().putString("az_ai_endpoint", v.trim()).apply()

    var azureKey: String
        get() = (p.getString("az_ai_key", "") ?: "").ifBlank { p.getString("az_speech_key", "") ?: "" }
        set(v) = p.edit().putString("az_ai_key", v.trim()).apply()

    val azureConfigured: Boolean get() = azureEndpoint.isNotBlank() && azureKey.isNotBlank()

    /** Name of the deployed chat model; "gpt4.1-mini"-style typos are corrected to "gpt-4.1-mini". */
    var azureDeployment: String
        get() = fixDeployment(p.getString("az_ai_deployment", "") ?: "").ifBlank { DEFAULT_DEPLOYMENT }
        set(v) = p.edit().putString("az_ai_deployment", v.trim()).apply()

    /** "azure" (natural neural voices) or "phone" (Android text-to-speech). Azure by default once set up. */
    var ttsSource: String
        get() = p.getString("tts_source", null) ?: if (azureConfigured) "azure" else "phone"
        set(v) = p.edit().putString("tts_source", v).apply()

    var azureVoice: String
        get() = p.getString("az_voice", null)
            ?.takeIf { v -> com.sags.german.logic.AzureVoices.options.any { it.first == v } }
            ?: com.sags.german.logic.AzureVoices.DEFAULT
        set(v) = p.edit().putString("az_voice", v).apply()

    /** Free Gemini API key from aistudio.google.com and the model to use. */
    var geminiKey: String
        get() = p.getString("gemini_key", "") ?: ""
        set(v) = p.edit().putString("gemini_key", v.trim()).apply()

    var geminiModel: String
        get() = (p.getString("gemini_model", "") ?: "").trim().ifBlank { com.sags.german.ai.GeminiBackend.DEFAULT_MODEL }
        set(v) = p.edit().putString("gemini_model", v.trim()).apply()

    /** "gemini" (free, Azure as backup), "azure" (models in Microsoft Foundry) or "claude". */
    var aiProvider: String
        get() = p.getString("ai_provider", null) ?: when {
            geminiKey.isNotBlank() -> "gemini"
            azureConfigured -> "azure"
            else -> "claude"
        }
        set(v) = p.edit().putString("ai_provider", v).apply()

    /** "system", "light" or "dark". */
    var themeMode: String
        get() = p.getString("theme", "system") ?: "system"
        set(v) = p.edit().putString("theme", v).apply()

    var lastUpdateCheck: Long
        get() = p.getLong("last_update_check", 0)
        set(v) = p.edit().putLong("last_update_check", v).apply()

    var lastMode: String
        get() = p.getString("last_mode", "MIX") ?: "MIX"
        set(v) = p.edit().putString("last_mode", v).apply()

    // ---------- Streak ----------
    val streak: Int get() = p.getInt("streak", 0)
    val bestStreak: Int get() = p.getInt("best", 0)
    val freezes: Int get() = p.getInt("freezes", 0)
    val lastDay: Long get() = p.getLong("last_day", Long.MIN_VALUE)
    val practicedDays: Set<Long> get() = p.getStringSet("days", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
    val frozenDays: Set<Long> get() = p.getStringSet("frozen", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    fun practicedToday(): Boolean = lastDay == today()

    /**
     * Called on app start. If days were missed, spend freezes to bridge them,
     * otherwise reset the streak. Returns the number of freezes consumed.
     */
    fun refreshStreak(): Int {
        val t = today()
        val last = lastDay
        if (last == Long.MIN_VALUE || streak == 0) return 0
        val missed = (t - last - 1).toInt()
        if (missed <= 0) return 0
        return if (missed <= freezes) {
            val frozen = frozenDays.map { it.toString() }.toMutableSet()
            for (d in 1..missed) frozen += (last + d).toString()
            p.edit()
                .putInt("freezes", freezes - missed)
                .putLong("last_day", t - 1)
                .putStringSet("frozen", frozen)
                .apply()
            missed
        } else {
            p.edit().putInt("streak", 0).apply()
            0
        }
    }

    data class DayResult(val newDay: Boolean, val streak: Int, val earnedFreeze: Boolean)

    /** Marks today as practiced. */
    fun completeDay(): DayResult {
        val t = today()
        if (lastDay == t) return DayResult(false, streak, false)
        val newStreak = if (lastDay == t - 1) streak + 1 else 1
        val earn = newStreak % 7 == 0 && freezes < MAX_FREEZES
        val days = p.getStringSet("days", emptySet())!!.toMutableSet().apply { add(t.toString()) }
        // keep the set small
        val trimmed = days.filter { (it.toLongOrNull() ?: 0) > t - 400 }.toSet()
        p.edit()
            .putInt("streak", newStreak)
            .putInt("best", maxOf(bestStreak, newStreak))
            .putLong("last_day", t)
            .putInt("freezes", if (earn) freezes + 1 else freezes)
            .putStringSet("days", trimmed)
            .apply()
        return DayResult(true, newStreak, earn)
    }

    // ---------- Daily counters & stats ----------
    val answeredToday: Int
        get() = if (p.getLong("count_day", -1) == today()) p.getInt("count_today", 0) else 0

    val totalAnswered: Int get() = p.getInt("total", 0)
    val totalCorrect: Int get() = p.getInt("total_ok", 0)

    // ---------- Spaced repetition ----------
    private var srsCache: MutableMap<String, Srs>? = null

    fun srs(): Map<String, Srs> {
        srsCache?.let { return it }
        val map = HashMap<String, Srs>()
        val raw = p.getString("srs", null)
        if (raw != null) {
            val o = JSONObject(raw)
            o.keys().forEach { k ->
                val parts = o.getString(k).split(",")
                if (parts.size == 2) map[k] = Srs(parts[0].toInt(), parts[1].toLong())
            }
        }
        srsCache = map
        return map
    }

    /**
     * Saves an answer. [firstSightKnown]: a new sentence answered correctly on first sight is
     * clearly known already, so it skips ahead to a 1-week interval instead of returning tomorrow.
     * [tooEasy]: the user said "I know this" – it comes back only after a couple of months.
     * Reaching the daily goal (answers anywhere, also in notifications) completes the day.
     */
    fun record(cardId: String, correct: Boolean, firstSightKnown: Boolean = true, tooEasy: Boolean = false) {
        val map = srs() as MutableMap
        val t = today()
        val old = map[cardId]
        val newBox = when {
            tooEasy -> INTERVALS.size - 2
            !correct -> 0
            old == null && firstSightKnown -> KNOWN_BOX
            else -> ((old?.box ?: 0) + 1).coerceAtMost(INTERVALS.size - 1)
        }
        val due = if (correct || tooEasy) t + INTERVALS[newBox] else t + 1
        map[cardId] = Srs(newBox, due)
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, "${v.box},${v.due}") }
        val countToday = answeredToday + 1
        p.edit()
            .putString("srs", o.toString())
            .putLong("count_day", t)
            .putInt("count_today", countToday)
            .putInt("total", totalAnswered + 1)
            .putInt("total_ok", totalCorrect + if (correct) 1 else 0)
            .apply()
        if (countToday >= dailyGoal && lastDay != t) completeDay()
    }

    // ---------- Removed sentences (the user didn't like them) ----------
    val hiddenIds: Set<String> get() = p.getStringSet("hidden", emptySet())!!.toSet()

    fun hide(id: String) = p.edit().putStringSet("hidden", hiddenIds + id).apply()

    fun unhideAll() = p.edit().remove("hidden").apply()

    // ---------- Starred cards (reminder notifications) ----------
    /** stage = index into the reminder intervals, nextAt = epoch millis of the next reminder. */
    /** [streak] = correct answers in a row; at 3 the star is removed ("learned"). */
    data class Star(val stage: Int, val nextAt: Long, val streak: Int = 0)

    var starReminders: Boolean
        get() = p.getBoolean("star_reminders", true)
        set(v) = p.edit().putBoolean("star_reminders", v).apply()

    fun stars(): Map<String, Star> {
        val raw = p.getString("stars", null) ?: return emptyMap()
        val o = JSONObject(raw)
        return o.keys().asSequence().mapNotNull { k ->
            val parts = o.getString(k).split(",")
            if (parts.size >= 2) k to Star(parts[0].toInt(), parts[1].toLong(), parts.getOrNull(2)?.toIntOrNull() ?: 0) else null
        }.toMap()
    }

    fun setStar(id: String, star: Star?) {
        val m = stars().toMutableMap()
        if (star == null) m.remove(id) else m[id] = star
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, "${v.stage},${v.nextAt},${v.streak}") }
        p.edit().putString("stars", o.toString()).apply()
    }

    // ---------- Custom (AI-generated) cards ----------
    var customCardsJson: String
        get() = p.getString("custom_cards", "[]") ?: "[]"
        set(v) = p.edit().putString("custom_cards", v).apply()

    fun resetProgress() {
        srsCache = null
        p.edit()
            .remove("srs").remove("streak").remove("best").remove("freezes")
            .remove("last_day").remove("days").remove("frozen")
            .remove("count_day").remove("count_today").remove("total").remove("total_ok")
            .apply()
    }
}
