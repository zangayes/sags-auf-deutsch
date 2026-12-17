package com.sags.german

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sags.german.ai.AiException
import com.sags.german.ai.AiGrade
import com.sags.german.ai.AiBackend
import com.sags.german.ai.AzureOpenAiBackend
import com.sags.german.ai.ClaudeBackend
import com.sags.german.ai.Tutor
import com.sags.german.logic.AzureVoiceConfig
import com.sags.german.data.Card
import com.sags.german.data.Categories
import com.sags.german.data.CardIO
import com.sags.german.data.Store
import com.sags.german.logic.ExType
import com.sags.german.logic.Item
import com.sags.german.logic.MatchResult
import com.sags.german.logic.Matcher
import com.sags.german.logic.Mode
import com.sags.german.logic.SessionBuilder
import com.sags.german.logic.Speaker
import com.sags.german.logic.Verdict
import com.sags.german.notify.Reminder
import com.sags.german.update.Updater
import kotlinx.coroutines.launch

enum class Screen { HOME, PRACTICE, SUMMARY, SETTINGS, MY_PHRASES }
enum class Phase { ANSWER, FEEDBACK }

sealed interface AiState {
    data object Idle : AiState
    data object Loading : AiState
    data class Done(val grade: AiGrade) : AiState
    data class Error(val message: String) : AiState
}

data class Summary(
    val correct: Int,
    val total: Int,
    val streak: Int,
    val newDay: Boolean,
    val earnedFreeze: Boolean,
    val starReview: Boolean = false,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    val speaker = Speaker(app, store.ttsEngine, store.ttsVoice, store.ttsRate).also { sp ->
        sp.onError = { msg -> message = msg }
    }

    /** Applies the voice settings (Azure neural voice or the phone voice). */
    fun applyVoiceSettings() {
        val useAzure = store.ttsSource == "azure" && store.azureConfigured
        speaker.configureAzure(if (useAzure) AzureVoiceConfig(store.azureKey, store.azureEndpoint, store.azureVoice) else null)
    }

    data class AzureTest(val aiOk: Boolean, val aiMessage: String, val voiceOk: Boolean, val voiceMessage: String)

    var azureTest by mutableStateOf<AzureTest?>(null); private set
    var azureTesting by mutableStateOf(false); private set

    /** Checks the Azure endpoint + key: one tiny AI request and one voice clip. */
    fun testAzure() {
        if (!store.azureConfigured) return
        azureTesting = true; azureTest = null
        applyVoiceSettings()
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ai = try {
                AzureOpenAiBackend(store.azureEndpoint, store.azureKey, store.azureDeployment)
                    .complete("Reply with exactly: OK", "Connection test", 200, longTask = false)
                true to "AI tutor works (model \"${store.azureDeployment}\")."
            } catch (e: Exception) { false to (e.message ?: "AI test failed.") }
            val sample = "Alles klar, die Verbindung funktioniert."
            val voice = try {
                com.sags.german.logic.AzureVoice(app).audio(store.azureKey, store.azureEndpoint, store.azureVoice, store.ttsRate, sample)
                if (store.ttsSource == "azure") speaker.speak(sample)
                true to "Natural voices work."
            } catch (e: Exception) { false to (e.message ?: "Voice test failed.") }
            azureTest = AzureTest(ai.first, ai.second, voice.first, voice.second)
            azureTesting = false
        }
    }

    fun usePhoneVoice() {
        store.ttsSource = "phone"
        applyVoiceSettings()
        speaker.speak("Hallo! So klinge ich. Lass es dir schmecken!")
    }

    fun chooseAzureVoice(name: String) {
        store.azureVoice = name
        applyVoiceSettings()
        speaker.speak("Hallo! So klinge ich. Lass es dir schmecken!")
    }

    fun chooseEngine(pkg: String) {
        store.ttsEngine = pkg; store.ttsVoice = null
        speaker.setEngine(pkg)
    }

    fun chooseVoice(name: String?) {
        store.ttsVoice = name
        speaker.setVoice(name)
        speaker.speak("Hallo! So klinge ich. Lass es dir schmecken!")
    }

    fun chooseRate(rate: Float) {
        store.ttsRate = rate
        speaker.setRate(rate)
        speaker.speak("Ich steh gerade total auf dem Schlauch.")
    }

    private val builtIn: List<Card> = CardIO.loadBuiltIn(app)
    /** Built-in sentences plus any downloaded from the repo. */
    private var deck by mutableStateOf(Updater.mergedDeck(app, builtIn))
    var customCards by mutableStateOf(
        runCatching { CardIO.parse(store.customCardsJson, custom = true) }.getOrDefault(emptyList())
    )
        private set

    var screen by mutableStateOf(Screen.HOME)
    /** Bumped whenever persistent values change, so composables re-read the store. */
    var tick by mutableIntStateOf(0)
        private set
    var mode by mutableStateOf(runCatching { Mode.valueOf(store.lastMode) }.getOrDefault(Mode.MIX))
    var message by mutableStateOf<String?>(null)
    var themeMode by mutableStateOf(store.themeMode)
        private set

    fun setTheme(mode: String) { themeMode = mode; store.themeMode = mode }

    // ----- session state -----
    val items = mutableStateListOf<Item>()
    var index by mutableIntStateOf(0); private set
    var phase by mutableStateOf(Phase.ANSWER); private set
    var input by mutableStateOf("")
    var match by mutableStateOf<MatchResult?>(null); private set
    var revealed by mutableStateOf(false); private set
    var chosen by mutableStateOf<String?>(null); private set
    var wordVerdict by mutableStateOf<Verdict?>(null); private set
    /** Whether the current answer will be counted as correct; null = user must decide. */
    var counted by mutableStateOf<Boolean?>(null); private set
    var overridden by mutableStateOf(false); private set
    var ai by mutableStateOf<AiState>(AiState.Idle); private set
    var summary by mutableStateOf<Summary?>(null); private set
    private var sessionCorrect = 0
    private var sessionTotal = 0
    private var requeued = 0
    /** True while reviewing starred sentences (doesn't count as the daily round). */
    var starReview by mutableStateOf(false); private set
    /** Whether today already counted before the current round started. */
    private var doneBeforeSession = false

    // ----- starred sentences -----
    var starred by mutableStateOf(store.stars()); private set

    fun isStarred(card: Card) = card.id in starred

    /** Returns true if the card is now starred. */
    fun toggleStar(card: Card): Boolean {
        val app = getApplication<Application>()
        val nowStarred = card.id !in starred
        if (nowStarred) com.sags.german.notify.Stars.star(app, card.id) else com.sags.german.notify.Stars.unstar(app, card.id)
        starred = store.stars()
        message = if (nowStarred) "Starred. I'll remind you of it in about 2 hours." else "Removed from starred."
        return nowStarred
    }

    fun dueStarCount(): Int {
        val now = System.currentTimeMillis()
        return starred.values.count { it.nextAt <= now }
    }

    /** Session made of starred sentences: the due ones first, at most 20. */
    fun startStarReview() {
        com.sags.german.notify.Stars.cancelNotification(getApplication())
        starred = store.stars()
        val hidden = store.hiddenIds
        val byId = (deck + customCards).filter { it.id !in hidden }.associateBy { it.id }
        val now = System.currentTimeMillis()
        // only the ones that are due – a sentence answered right recently waits for its next turn
        val due = starred.entries.filter { it.value.nextAt <= now }.sortedBy { it.value.nextAt }.map { it.key }
        val cards = due.mapNotNull { byId[it] }.take(20)
        if (cards.isEmpty()) {
            val next = starred.values.minOfOrNull { it.nextAt }
            message = if (next == null) "No starred sentences yet – tap the star on a hard one."
            else "Nothing due right now. Next starred sentence: " +
                java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm").format(
                    java.time.Instant.ofEpochMilli(next).atZone(java.time.ZoneId.systemDefault()))
            return
        }
        // the reminder asks "How do you say …?", so review the whole sentence (unless Words mode is chosen)
        val reviewMode = when (mode) { Mode.WORDS -> Mode.WORDS; Mode.SPEAK -> Mode.SPEAK; else -> Mode.WRITE }
        items.clear(); items.addAll(cards.map { SessionBuilder.makeItem(it, reviewMode) })
        index = 0; sessionCorrect = 0; sessionTotal = 0; requeued = 0
        starReview = true
        doneBeforeSession = store.practicedToday()
        resetItemState()
        screen = Screen.PRACTICE
    }

    // ----- generation -----
    var generating by mutableStateOf(false); private set

    init {
        val used = store.refreshStreak()
        if (used > 0) message = "❄️ A streak freeze saved your streak!"
        Reminder.sync(app)
        applyVoiceSettings()
        com.sags.german.notify.Stars.schedule(app)
    }

    val current: Item? get() = items.getOrNull(index)
    /** The AI chosen in Settings, or null when its keys are missing. */
    private fun azureBackend(): AiBackend? =
        if (store.azureConfigured) AzureOpenAiBackend(store.azureEndpoint, store.azureKey, store.azureDeployment) else null

    fun aiBackend(): AiBackend? = when (store.aiProvider) {
        // Gemini is free but has a daily limit: when it fails, Azure (if set up) takes over
        "gemini" -> if (store.geminiKey.isNotBlank()) {
            val gemini = com.sags.german.ai.GeminiBackend(store.geminiKey, store.geminiModel)
            azureBackend()?.let { com.sags.german.ai.FallbackBackend(gemini, it) } ?: gemini
        } else azureBackend()
        "azure" -> azureBackend()
        else -> if (store.apiKey.isNotBlank()) ClaudeBackend(store.apiKey, store.model) else null
    }

    val hasApiKey: Boolean get() = aiBackend() != null
    val aiName: String get() = if (store.aiProvider == "claude") "Claude" else "the AI"

    /** Result of the AI tutor test in Settings: ok + message. */
    var aiTest by mutableStateOf<Pair<Boolean, String>?>(null); private set
    var aiTesting by mutableStateOf(false); private set

    /** Tests the chosen provider directly (for Gemini without the Azure backup, so problems show). */
    fun testAi() {
        val backend: AiBackend = when (store.aiProvider) {
            "gemini" -> if (store.geminiKey.isNotBlank()) com.sags.german.ai.GeminiBackend(store.geminiKey, store.geminiModel) else null
            else -> aiBackend()
        } ?: run { aiTest = false to "Enter the key first."; return }
        aiTesting = true; aiTest = null
        viewModelScope.launch {
            aiTest = try {
                backend.complete("Reply with exactly: OK", "Connection test", 200, longTask = false)
                true to "It works."
            } catch (e: Exception) { false to (e.message ?: "Test failed.") }
            aiTesting = false
        }
    }

    fun allCards(): List<Card> {
        val cats = store.categories.ifEmpty { com.sags.german.data.Categories.all.toSet() }
        val hidden = store.hiddenIds
        // the user's own phrases ("mine") are always included
        return (deck + customCards).filter { (it.cat in cats || it.cat == Categories.MINE) && it.id !in hidden }
    }

    fun totalCardCount() = deck.size + customCards.size

    fun bump() { tick++ }

    // ---------------- Session flow ----------------

    fun startSession(m: Mode = mode) {
        mode = m
        store.lastMode = m.name
        val list = SessionBuilder.build(allCards(), store.srs(), m, store.dailyGoal, Store.today())
        if (list.isEmpty()) { message = "No sentences available – check your categories in Settings."; return }
        items.clear(); items.addAll(list)
        index = 0; sessionCorrect = 0; sessionTotal = 0; requeued = 0
        starReview = false
        doneBeforeSession = store.practicedToday()
        resetItemState()
        screen = Screen.PRACTICE
    }

    private fun resetItemState() {
        phase = Phase.ANSWER; input = ""; match = null; revealed = false
        chosen = null; wordVerdict = null; counted = null; overridden = false; ai = AiState.Idle
        speaker.stop()
        // fetch the answer audio while the learner thinks, so it plays instantly
        current?.let { speaker.prefetch(it.card.de.first()) }
    }

    /** A typed sentence or the alternatives returned by speech recognition. */
    /**
     * A typed sentence, or speech results (most likely first). Speech is graded on the recogniser's
     * first guess only, so its alternatives can't hide a real mistake; if only an alternative is
     * exactly right, the answer becomes "close" and the learner decides.
     */
    fun submitTranslation(attempts: List<String>, fromSpeech: Boolean = false) {
        val item = current ?: return
        val clean = attempts.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        input = clean.first()
        var res = Matcher.check(listOf(clean.first()), item.card.de)
        if (fromSpeech && res.verdict != Verdict.CORRECT && clean.size > 1 &&
            Matcher.check(clean.drop(1), item.card.de).verdict == Verdict.CORRECT
        ) res = res.copy(verdict = Verdict.CLOSE)
        match = res
        // close answers: the learner (or Claude) decides whether the difference matters
        counted = when (res.verdict) {
            Verdict.CORRECT -> true
            Verdict.CLOSE -> null
            Verdict.WRONG -> false
        }
        phase = Phase.FEEDBACK
        if (store.autoSpeak) speaker.speak(res.best)
        if (res.verdict != Verdict.CORRECT && hasApiKey && store.autoAi) askAi()
    }

    fun reveal() {
        val item = current ?: return
        revealed = true; counted = null; phase = Phase.FEEDBACK
        if (store.autoSpeak) speaker.speak(item.card.de.first())
    }

    fun choose(option: String) {
        val item = current ?: return
        if (phase != Phase.ANSWER) return
        chosen = option
        counted = option == item.card.gap
        phase = Phase.FEEDBACK
        if (store.autoSpeak) speaker.speak(item.card.de.first())
    }

    fun submitWord() {
        val item = current ?: return
        if (input.isBlank()) return
        val v = Matcher.checkWord(input, item.card.gap ?: return)
        wordVerdict = v; counted = v != Verdict.WRONG; phase = Phase.FEEDBACK
        if (store.autoSpeak) speaker.speak(item.card.de.first())
    }

    fun giveUpWord() {
        val item = current ?: return
        wordVerdict = Verdict.WRONG; counted = false; phase = Phase.FEEDBACK
        if (store.autoSpeak) speaker.speak(item.card.de.first())
    }

    fun override(correct: Boolean) { counted = correct; overridden = true }

    fun askAi() {
        val item = current ?: return
        val answer = input.takeIf { it.isNotBlank() } ?: return
        val backend = aiBackend() ?: run { ai = AiState.Error("Set up the AI in Settings first."); return }
        ai = AiState.Loading
        val idx = index
        viewModelScope.launch {
            val result = try {
                AiState.Done(Tutor.grade(backend, item.card, answer))
            } catch (e: AiException) {
                AiState.Error(e.message ?: "Something went wrong.")
            } catch (e: Exception) {
                AiState.Error("Something went wrong: ${e.javaClass.simpleName}")
            }
            if (index != idx || phase != Phase.FEEDBACK) return@launch // user moved on
            ai = result
            if (result is AiState.Done && !overridden) counted = result.grade.countsAsCorrect
        }
    }

    /** [tooEasy]: "I know this" – counts as correct and the sentence comes back only after months. */
    fun next(tooEasy: Boolean = false) {
        val item = current ?: return
        val ok = tooEasy || (counted ?: return)
        // the user's own phrases are gaps they noticed – keep them coming back even when answered right
        store.record(item.card.id, ok, firstSightKnown = item.card.cat != Categories.MINE, tooEasy = tooEasy)
        if (item.card.id in starred) {
            val mastered = com.sags.german.notify.Stars.reviewed(getApplication(), item.card.id, ok || tooEasy)
            if (mastered) message = "Learned! 3 times right in a row – removed from starred."
            starred = store.stars()
        }
        sessionTotal++
        if (ok) sessionCorrect++
        else if (requeued < 3) {
            // see it once more at the end of this round, possibly as another exercise type
            items.add(SessionBuilder.makeItem(item.card, mode))
            requeued++
        }
        if (index + 1 >= items.size) finish() else { index++; resetItemState() }
    }

    private fun finish() {
        speaker.stop()
        // a finished round always counts; the day may also have been completed during the round
        // (reaching the daily goal counts answers anywhere, also in notifications)
        if (!starReview && !store.practicedToday()) store.completeDay()
        val newDay = !doneBeforeSession && store.practicedToday()
        val earned = newDay && store.streak > 0 && store.streak % 7 == 0 && store.freezes > 0
        summary = Summary(sessionCorrect, sessionTotal, store.streak, newDay, earned, starReview = starReview)
        bump()
        screen = Screen.SUMMARY
    }

    /**
     * Removes the current sentence for good: AI-written ones are deleted, built-in ones are hidden
     * (restorable in Settings). The round continues with the next sentence.
     */
    fun removeCurrent() {
        val item = current ?: return
        val card = item.card
        val app = getApplication<Application>()
        if (card.custom) {
            customCards = customCards.filter { it.id != card.id }
            store.customCardsJson = CardIO.toJson(customCards)
        } else {
            store.hide(card.id)
        }
        if (card.id in starred) { com.sags.german.notify.Stars.unstar(app, card.id); starred = store.stars() }
        // drop this sentence from the rest of the round (including re-queued copies)
        for (i in items.lastIndex downTo index) if (items[i].card.id == card.id) items.removeAt(i)
        message = "Removed. You won't see this sentence again."
        when {
            index < items.size -> resetItemState()
            sessionTotal > 0 -> finish()
            else -> quitSession()
        }
    }

    fun restoreHidden() {
        store.unhideAll()
        message = "All removed sentences are back."
    }

    fun quitSession() {
        speaker.stop()
        bump()
        screen = Screen.HOME
    }

    fun speak(text: String) = speaker.speak(text)

    // ---------------- Settings actions ----------------

    fun generate(category: String, count: Int = 10) {
        val backend = aiBackend() ?: run { message = "Set up the AI in Settings first."; return }
        if (generating) return
        generating = true
        viewModelScope.launch {
            try {
                val cards = Tutor.generate(backend, category, count, deck + customCards)
                customCards = customCards + cards
                store.customCardsJson = CardIO.toJson(customCards)
                message = "✨ Added ${cards.size} new sentences – they'll show up in your next rounds."
                bump()
            } catch (e: AiException) {
                message = e.message
            } catch (e: Exception) {
                message = "Generation failed: ${e.javaClass.simpleName}"
            } finally {
                generating = false
            }
        }
    }

    /** Deletes the AI-generated topic sentences (the user's own phrases stay). */
    fun deleteCustomCards() {
        customCards = customCards.filter { it.cat == Categories.MINE }
        store.customCardsJson = CardIO.toJson(customCards)
        bump()
    }

    // ---------------- "I wanted to say…" ----------------

    sealed interface PhraseState {
        data object Idle : PhraseState
        data object Working : PhraseState
        data class Preview(val card: Card) : PhraseState
        data class Error(val message: String) : PhraseState
    }

    var phrase by mutableStateOf<PhraseState>(PhraseState.Idle); private set

    val myPhrases: List<Card> get() = customCards.filter { it.cat == Categories.MINE }.reversed()

    fun makePhrase(wanted: String, situation: String) {
        if (wanted.isBlank()) return
        val backend = aiBackend() ?: run { phrase = PhraseState.Error("Set up the AI tutor in Settings first."); return }
        phrase = PhraseState.Working
        viewModelScope.launch {
            phrase = try {
                PhraseState.Preview(Tutor.phrase(backend, wanted, situation))
            } catch (e: Exception) {
                PhraseState.Error(e.message ?: "Something went wrong.")
            }
        }
    }

    fun savePhrase(card: Card) {
        customCards = customCards + card
        store.customCardsJson = CardIO.toJson(customCards)
        phrase = PhraseState.Idle
        message = "Added. It'll come up in your next rounds and nudges."
        speaker.prefetch(card.de.first())
    }

    fun discardPhrase() { phrase = PhraseState.Idle }

    fun deletePhrase(card: Card) {
        customCards = customCards.filter { it.id != card.id }
        store.customCardsJson = CardIO.toJson(customCards)
        if (card.id in starred) { com.sags.german.notify.Stars.unstar(getApplication(), card.id); starred = store.stars() }
    }

    fun resetProgress() {
        store.resetProgress()
        bump()
    }

    fun syncReminder() = Reminder.sync(getApplication())

    // ---------------- Online updates ----------------

    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data class Done(val message: String) : UpdateState
        data class Available(val release: Updater.Release) : UpdateState
        data class Downloading(val progress: Float) : UpdateState
        data class Error(val message: String) : UpdateState
    }

    var update by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    init {
        // quiet background check, at most every 6 hours (must run after `update` is initialised)
        if (Updater.configured && System.currentTimeMillis() - store.lastUpdateCheck > 6 * 3600_000L) {
            checkForUpdates(manual = false)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (!Updater.configured) {
            if (manual) update = UpdateState.Error("Updates aren't set up for this build.")
            return
        }
        if (update is UpdateState.Checking || update is UpdateState.Downloading) return
        if (manual) update = UpdateState.Checking
        viewModelScope.launch {
            val app = getApplication<Application>()
            var added = 0
            var failure: String? = null
            try {
                val before = deck.map { it.id }.toSet()
                deck = Updater.refreshSentences(app, builtIn)
                added = deck.count { it.id !in before }
                if (added > 0) { message = "$added new sentences downloaded."; bump() }
            } catch (e: Exception) {
                failure = "${e.javaClass.simpleName}: ${e.message}"
            }
            val release = try { Updater.checkApp() } catch (e: Exception) {
                failure = failure ?: "${e.javaClass.simpleName}: ${e.message}"
                null
            }
            store.lastUpdateCheck = System.currentTimeMillis()
            update = when {
                release != null -> UpdateState.Available(release)
                !manual -> UpdateState.Idle
                failure != null -> UpdateState.Error("Couldn't check for updates ($failure).")
                added > 0 -> UpdateState.Done("$added new sentences added. The app is up to date.")
                else -> UpdateState.Done("Everything is up to date.")
            }
        }
    }

    fun installUpdate() {
        val st = update as? UpdateState.Available ?: return
        val app = getApplication<Application>()
        if (!Updater.canInstall(app)) {
            message = "Allow 'Install unknown apps' for Sag's, then come back and tap Update again."
            Updater.openInstallPermissionSettings(app)
            return
        }
        update = UpdateState.Downloading(0f)
        viewModelScope.launch {
            try {
                val file = Updater.download(app, st.release) { p -> update = UpdateState.Downloading(p) }
                update = st // back to "available" in case the install is cancelled
                Updater.install(app, file)
            } catch (e: Exception) {
                update = UpdateState.Error("Download failed: ${e.message}")
            }
        }
    }

    override fun onCleared() {
        speaker.shutdown()
    }

    // --------- helpers for UI ---------
    val isTranslate get() = current?.type == ExType.TRANSLATE
}
