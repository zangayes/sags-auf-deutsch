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
 * reminder repeats the next day. Nothing is sent between 22:00 and 08:00.
 */
object Stars {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    val INTERVALS = longArrayOf(2 * HOUR, DAY, 3 * DAY, 7 * DAY, 14 * DAY)

    const val EXTRA_REVIEW = "star_review"
    private const val CHANNEL = "starred"
    private const val REQ = 4712
    private const val NOTIF_ID = 2

    private const val QUIET_FROM = 22  // no notifications from 22:00 …
    private const val QUIET_UNTIL = 8  // … until 08:00 (sent at 09:00 instead)

    /** Moves a time out of the quiet hours to 09:00. */
    fun outsideQuietHours(millis: Long): Long {
        val zone = ZoneId.systemDefault()
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
        val fixed = when {
            t.hour >= QUIET_FROM -> t.toLocalDate().plusDays(1).atTime(9, 0)
            t.hour < QUIET_UNTIL -> t.toLocalDate().atTime(9, 0)
            else -> return millis
        }
        return fixed.atZone(zone).toInstant().toEpochMilli()
    }

    fun star(context: Context, id: String) {
        val now = System.currentTimeMillis()
        Store(context).setStar(id, Store.Star(0, outsideQuietHours(now + INTERVALS[0])))
        schedule(context)
    }

    fun unstar(context: Context, id: String) {
        Store(context).setStar(id, null)
        schedule(context)
    }

    /** Called after a starred card was answered in any session. */
    fun reviewed(context: Context, id: String, correct: Boolean) {
        val store = Store(context)
        val s = store.stars()[id] ?: return
        val stage = if (correct) (s.stage + 1).coerceAtMost(INTERVALS.size - 1) else 0
        store.setStar(id, Store.Star(stage, outsideQuietHours(System.currentTimeMillis() + INTERVALS[stage])))
        schedule(context)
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
            if (outsideQuietHours(now) != now) {
                // quiet hours: push everything due to 09:00
                due.forEach { (id, s) -> store.setStar(id, s.copy(nextAt = outsideQuietHours(now))) }
            } else {
                val byId = allCards(context).associateBy { it.id }
                val cards = due.keys.mapNotNull { byId[it] }
                if (cards.isNotEmpty()) show(context, cards)
                // ignored reminders come back tomorrow (answering reschedules them properly)
                due.forEach { (id, s) -> store.setStar(id, s.copy(nextAt = outsideQuietHours(now + DAY))) }
            }
        }
        schedule(context)
    }

    private fun show(context: Context, cards: List<Card>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Starred sentences", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Reminds you of sentences you starred"
                }
            )
        }
        val first = cards.first()
        val more = if (cards.size > 1) "\n+ ${cards.size - 1} more starred sentence${if (cards.size > 2) "s" else ""}" else ""
        val text = "Wie sagt man: „${first.en}“?$more"
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_REVIEW, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Weißt du's noch?")
            .setContentText("Wie sagt man: „${first.en}“?")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID, n)
    }

    fun cancelNotification(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIF_ID)
}

class StarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Stars.onAlarm(context)
}
