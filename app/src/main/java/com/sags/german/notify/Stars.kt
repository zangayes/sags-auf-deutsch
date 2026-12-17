package com.sags.german.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sags.german.MainActivity
import com.sags.german.R
import com.sags.german.data.Card
import com.sags.german.data.CardIO
import com.sags.german.data.Store
import com.sags.german.update.Updater
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Starred sentences come back as notifications at growing intervals:
 * 2 h → 1 day → 3 days → 1 week → 2 weeks. A wrong answer starts again at 2 h; an ignored
 * reminder repeats the next day. Only sent inside the nudge window (waking hours from Settings).
 */
object Stars {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    val INTERVALS = longArrayOf(2 * HOUR, DAY, 3 * DAY, 7 * DAY, 14 * DAY)

    const val EXTRA_REVIEW = "star_review"
    private const val CHANNEL = "starred"
    private const val REQ = 4712
    private const val NOTIF_ID = 2

    fun star(context: Context, id: String) {
        val now = System.currentTimeMillis()
        val store = Store(context)
        store.setStar(id, Store.Star(0, Nudges.intoWindow(store, now + INTERVALS[0])))
        schedule(context)
    }

    fun unstar(context: Context, id: String) {
        Store(context).setStar(id, null)
        schedule(context)
    }

    /** Correct answers in a row after which a starred sentence counts as learned and is unstarred. */
    const val LEARNED_AFTER = 3

    /**
     * Called after a starred card was answered (in the app or in a notification).
     * Returns true when it was answered right [LEARNED_AFTER] times in a row and got unstarred.
     */
    fun reviewed(context: Context, id: String, correct: Boolean): Boolean {
        val store = Store(context)
        val s = store.stars()[id] ?: return false
        val streak = if (correct) s.streak + 1 else 0
        if (streak >= LEARNED_AFTER) {
            store.setStar(id, null)
            schedule(context)
            return true
        }
        val stage = if (correct) (s.stage + 1).coerceAtMost(INTERVALS.size - 1) else 0
        store.setStar(id, Store.Star(stage, Nudges.intoWindow(store, System.currentTimeMillis() + INTERVALS[stage]), streak))
        schedule(context)
        return false
    }

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQ, Intent(context, StarReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** One alarm for the earliest upcoming reminder. */
    fun schedule(context: Context) {
        val store = Store(context)
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context))
        val stars = store.stars()
        if (!store.starReminders || stars.isEmpty()) return
        val next = maxOf(stars.values.minOf { it.nextAt }, System.currentTimeMillis() + 60_000L)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(context))
    }

    /** All cards the app knows (built-in, downloaded, AI-generated). */
    fun allCards(context: Context): List<Card> {
        val store = Store(context)
        val deck = Updater.mergedDeck(context, CardIO.loadBuiltIn(context))
        val custom = runCatching { CardIO.parse(store.customCardsJson, custom = true) }.getOrDefault(emptyList())
        return deck + custom
    }

    fun onAlarm(context: Context) {
        val store = Store(context)
        val now = System.currentTimeMillis()
        val due = store.stars().filter { it.value.nextAt <= now + 60_000L }
        if (due.isNotEmpty() && store.starReminders) {
            if (!Nudges.inWindow(store, now)) {
                // quiet hours: push everything due to 09:00
                due.forEach { (id, s) -> store.setStar(id, s.copy(nextAt = Nudges.intoWindow(store, now))) }
            } else {
                val byId = allCards(context).associateBy { it.id }
                val cards = due.keys.mapNotNull { byId[it] }
                // same answerable quiz notification as the nudges
                if (cards.isNotEmpty()) Nudges.showQuiz(context, cards.random(), header = "Starred – weißt du's noch?")
                // ignored reminders come back tomorrow (answering reschedules them properly)
                due.forEach { (id, s) -> store.setStar(id, s.copy(nextAt = Nudges.intoWindow(store, now + DAY))) }
            }
        }
        schedule(context)
    }

    fun cancelNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID)
        Nudges.cancel(context)
    }
}

class StarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Stars.onAlarm(context)
}
