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
import com.sags.german.data.Categories
import com.sags.german.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * "Nudges": a few quiz notifications a day at irregular times inside the user's waking hours
 * (no fixed schedule – the user's free time differs every day). Each one asks for one sentence;
 * it can be answered right in the notification. "Later" and swiping it away bring it back.
 */
object Nudges {
    private const val CHANNEL = "nudges"
    private const val NOTIF_ID = 3
    private const val DONE_ID = 4
    private const val REQ_ALARM = 4713
    private const val MIN = 60_000L

    const val ACTION_ALARM = "com.sags.german.nudge.ALARM"
    const val ACTION_SHOW = "com.sags.german.nudge.SHOW"
    const val ACTION_KNEW = "com.sags.german.nudge.KNEW"
    const val ACTION_AGAIN = "com.sags.german.nudge.AGAIN"
    const val ACTION_LATER = "com.sags.german.nudge.LATER"
    const val ACTION_DISMISSED = "com.sags.german.nudge.DISMISSED"
    const val EXTRA_CARD = "card"

    /** Snooze ("Later") and re-nudge after swiping away. */
    const val LATER_MS = 60 * MIN
    const val AFTER_DISMISS_MS = 90 * MIN

    fun perDay(level: String) = when (level) {
        "off" -> 0
        "few" -> 2
        "often" -> 6
        else -> 4
    }

    private val zone get() = ZoneId.systemDefault()
    private fun toMillis(t: LocalDateTime) = t.atZone(zone).toInstant().toEpochMilli()
    private fun toTime(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    private fun windowStart(store: Store, day: LocalDate) = day.atStartOfDay().plusMinutes(store.nudgeFrom.toLong())
    private fun windowEnd(store: Store, day: LocalDate) = day.atStartOfDay().plusMinutes(store.nudgeUntil.toLong())

    fun inWindow(store: Store, millis: Long): Boolean {
        val t = toTime(millis)
        return !t.isBefore(windowStart(store, t.toLocalDate())) && t.isBefore(windowEnd(store, t.toLocalDate()))
    }

    /** Moves a time into the waking-hours window (keeps it if it is inside already). */
    fun intoWindow(store: Store, millis: Long, rnd: Random = Random.Default): Long {
        if (inWindow(store, millis)) return millis
        val t = toTime(millis)
        val day = if (t.isBefore(windowStart(store, t.toLocalDate()))) t.toLocalDate() else t.toLocalDate().plusDays(1)
        return toMillis(windowStart(store, day)) + rnd.nextLong(0, 45 * MIN)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQ_ALARM,
        Intent(context, NudgeReceiver::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Plans the next nudge. [delayMs] is used for "Later" and after swiping away; otherwise the
     * gap is the waking-hours window divided by the nudges per day, randomised by ±40 %.
     */
    fun schedule(context: Context, delayMs: Long? = null) {
        val store = Store(context)
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(alarmIntent(context))
        val n = perDay(store.nudgeLevel)
        if (n == 0) return
        val now = System.currentTimeMillis()
        val at = if (delayMs != null) {
            intoWindow(store, now + delayMs)
        } else if (store.nudgesToday >= n + 1) {
            // enough for today: first nudge tomorrow, somewhere in the first 1½ hours
            toMillis(windowStart(store, LocalDate.now().plusDays(1))) + Random.nextLong(0, 90 * MIN)
        } else {
            val windowMs = (store.nudgeUntil - store.nudgeFrom).coerceAtLeast(60) * MIN
            val gap = (windowMs / n * Random.nextDouble(0.6, 1.4)).toLong().coerceAtLeast(30 * MIN)
            intoWindow(store, now + gap)
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
    }

    fun onAlarm(context: Context) {
        val store = Store(context)
        if (perDay(store.nudgeLevel) == 0) return
        val now = System.currentTimeMillis()
        if (inWindow(store, now)) {
            // only nudges that were really shown count towards the daily number
            val shown = pickCard(context, store)?.let { showQuiz(context, it) } ?: false
            if (shown) store.countNudge()
        }
        schedule(context)
    }

    /** Due starred → own phrases → due reviews → new sentences → anything. */
    fun pickCard(context: Context, store: Store): Card? {
        val cats = store.categories
        val hidden = store.hiddenIds
        val cards = Stars.allCards(context).filter { (it.cat in cats || it.cat == Categories.MINE) && it.id !in hidden }
        if (cards.isEmpty()) return null
        val srs = store.srs()
        val today = Store.today()
        val now = System.currentTimeMillis()
        val stars = store.stars()
        val byId = cards.associateBy { it.id }
        stars.filter { it.value.nextAt <= now }.keys.mapNotNull { byId[it] }.randomOrNull()?.let { return it }
        cards.filter { it.cat == Categories.MINE && (srs[it.id]?.due ?: 0) <= today }.randomOrNull()?.let { return it }
        cards.filter { srs[it.id]?.let { s -> s.due <= today } == true }.minByOrNull { srs[it.id]!!.box }?.let { return it }
        cards.filter { it.id !in srs }.randomOrNull()?.let { return it }
        return cards.random()
    }

    private fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Practice nudges", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Short quizzes during the day, answerable right in the notification"
                }
            )
        }
    }

    private fun action(context: Context, action: String, card: Card, req: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, req,
            Intent(context, NudgeReceiver::class.java).setAction(action).putExtra(EXTRA_CARD, card.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    /** Question side: the English sentence, "Show answer" and "Later". Returns false if it couldn't be shown. */
    fun showQuiz(context: Context, card: Card, header: String? = null): Boolean {
        if (!allowed(context)) return false
        ensureChannel(context)
        val store = Store(context)
        val left = (store.dailyGoal - store.answeredToday).coerceAtLeast(0)
        val lateInDay = toTime(System.currentTimeMillis()).isAfter(windowEnd(store, LocalDate.now()).minusHours(2))
        val title = header ?: when {
            !store.practicedToday() && lateInDay && store.streak > 0 -> "Noch $left Sätze für deinen ${store.streak}-Tage-Streak"
            else -> "Wie sagt man das?"
        }
        val body = card.en + (card.ctx?.let { "\n— $it" } ?: "")
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(card.en)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp(context))
            .setDeleteIntent(action(context, ACTION_DISMISSED, card, 15))
            .addAction(0, "Show answer", action(context, ACTION_SHOW, card, 11))
            .addAction(0, "Later", action(context, ACTION_LATER, card, 14))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID, n)
        return true
    }

    /** Safety net (called when the app opens): plans a nudge if none is pending. */
    fun ensureScheduled(context: Context) {
        val pending = PendingIntent.getBroadcast(
            context, REQ_ALARM,
            Intent(context, NudgeReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending == null) schedule(context)
    }

    /** Answer side: the German, then "Knew it" / "Again". Updates silently. */
    fun showAnswer(context: Context, card: Card) {
        if (!allowed(context)) return
        ensureChannel(context)
        val text = buildString {
            append(card.de.first())
            card.de.drop(1).forEach { append("\n· ").append(it) }
            card.note?.let { append("\n\n").append(it) }
        }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(card.en)
            .setContentText(card.de.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, "✓ Knew it", action(context, ACTION_KNEW, card, 12))
            .addAction(0, "✗ Again", action(context, ACTION_AGAIN, card, 13))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID, n)
    }

    /** Records an answer given in the notification; celebrates when it completes today's goal. */
    fun answer(context: Context, card: Card, knew: Boolean) {
        val store = Store(context)
        val wasDone = store.practicedToday()
        store.record(card.id, knew, firstSightKnown = card.cat != Categories.MINE)
        if (card.id in store.stars()) Stars.reviewed(context, card.id, knew)
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(NOTIF_ID)
        if (!wasDone && store.practicedToday() && allowed(context)) {
            ensureChannel(context)
            nm.notify(
                DONE_ID,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("Tagesziel geschafft!")
                    .setContentText("Streak: ${store.streak} ${if (store.streak == 1) "Tag" else "Tage"}. Weiter so.")
                    .setContentIntent(openApp(context))
                    .setTimeoutAfter(4 * 60 * MIN)
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIF_ID)
}

class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val card = intent.getStringExtra(Nudges.EXTRA_CARD)?.let { id -> Stars.allCards(context).firstOrNull { it.id == id } }
        when (intent.action) {
            Nudges.ACTION_SHOW -> card?.let { Nudges.showAnswer(context, it) }
            Nudges.ACTION_KNEW -> card?.let { Nudges.answer(context, it, knew = true) }
            Nudges.ACTION_AGAIN -> card?.let { Nudges.answer(context, it, knew = false) }
            Nudges.ACTION_LATER -> { Nudges.cancel(context); Nudges.schedule(context, delayMs = Nudges.LATER_MS) }
            Nudges.ACTION_DISMISSED -> Nudges.schedule(context, delayMs = Nudges.AFTER_DISMISS_MS)
            else -> Nudges.onAlarm(context)
        }
    }
}
