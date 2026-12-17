package com.sags.german.ui

import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sags.german.AppViewModel
import com.sags.german.Screen
import com.sags.german.data.Store
import com.sags.german.logic.Mode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun modeGlyph(m: Mode): ImageVector = when (m) {
    Mode.MIX -> Glyphs.Shuffle
    Mode.SPEAK -> Glyphs.Mic
    Mode.WRITE -> Glyphs.Pen
    Mode.WORDS -> Glyphs.Gap
}

@Composable
fun HomeScreen(vm: AppViewModel, dark: Boolean) {
    @Suppress("UNUSED_VARIABLE") val t = vm.tick // re-read store on change
    val s = vm.store
    val cs = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // ---- header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SmallCaps(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)))
                Spacer(Modifier.height(2.dp))
                Text("Sag's auf Deutsch", style = MaterialTheme.typography.headlineMedium)
            }
            GlyphButton(
                if (dark) Glyphs.Sun else Glyphs.Moon,
                if (dark) "Light mode" else "Night mode",
                { vm.setTheme(if (dark) "light" else "dark") },
            )
            GlyphButton(Glyphs.Gear, "Settings", { vm.screen = Screen.SETTINGS })
        }

        // only shown when a new app version is ready (or downloading)
        if (vm.update is AppViewModel.UpdateState.Available || vm.update is AppViewModel.UpdateState.Downloading) {
            UpdatePanel(vm, showCheckButton = false)
        }

        StreakPanel(vm)

        NotificationPrompt(vm)

        WantedToSayRow(vm)

        // ---- modes
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallCaps("Practice")
            ModeList(vm)
        }

        if (vm.starred.isNotEmpty()) StarredRow(vm)

        PrimaryButton(
            text = if (s.practicedToday()) "Another round · ${s.dailyGoal} sentences" else "Start today's round · ${s.dailyGoal} sentences",
            onClick = { vm.startSession() },
        )

        StatsPanel(vm)
    }
}

@Composable
private fun StreakPanel(vm: AppViewModel) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val streak = s.streak
    val doneToday = s.practicedToday()
    // answers anywhere count – rounds and nudges
    val left = (s.dailyGoal - s.answeredToday).coerceAtLeast(1)

    Panel(padding = 0.dp) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (streak > 0) Glyphs.Flame else Glyphs.FlameOutline, null,
                Modifier.size(44.dp), tint = if (streak > 0) acc.flame else cs.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$streak", style = MaterialTheme.typography.displayLarge, color = if (streak > 0) acc.flame else cs.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (streak == 1) "day" else "days",
                        style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                Text(
                    when {
                        doneToday -> "Done for today. See you tomorrow."
                        streak > 0 -> "$left more answers today keep it going."
                        else -> "Answer ${s.dailyGoal} sentences today to start a streak."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
            }
        }
        Hairline()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            MiniStat("Best", "${s.bestStreak}", Modifier.weight(1f))
            VHairline()
            MiniStat("Freezes", "${s.freezes} / ${Store.MAX_FREEZES}", Modifier.weight(1f), Glyphs.Snow)
            VHairline()
            MiniStat("Today", "${s.answeredToday}", Modifier.weight(1f))
        }
        Hairline()
        WeekStrip(vm, Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier, glyph: ImageVector? = null) {
    val acc = LocalAccents.current
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SmallCaps(label)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (glyph != null) {
                Icon(glyph, null, Modifier.size(16.dp), tint = acc.ice)
                Spacer(Modifier.width(4.dp))
            }
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun WeekStrip(vm: AppViewModel, modifier: Modifier) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val today = Store.today()
    val practiced = s.practicedDays
    val frozen = s.frozenDays
    val names = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    val shape = RoundedCornerShape(6.dp)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (offset in 6 downTo 0) {
            val day = today - offset
            val dow = LocalDate.ofEpochDay(day).dayOfWeek.value - 1
            val done = day in practiced
            val froze = day in frozen
            val isToday = offset == 0
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                SmallCaps(names[dow], color = if (isToday) cs.onSurface else cs.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(shape)
                        .background(
                            when {
                                done -> acc.flame.copy(alpha = 0.16f)
                                froze -> acc.ice.copy(alpha = 0.14f)
                                else -> cs.surfaceVariant
                            }
                        )
                        .border(
                            if (isToday) 1.5.dp else 0.dp,
                            if (isToday) cs.onSurface.copy(alpha = 0.6f) else cs.surfaceVariant,
                            shape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        done -> Icon(Glyphs.Flame, null, Modifier.size(18.dp), tint = acc.flame)
                        froze -> Icon(Glyphs.Snow, null, Modifier.size(18.dp), tint = acc.ice)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeList(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    Panel(padding = 0.dp) {
        Mode.entries.forEachIndexed { i, m ->
            if (i > 0) Hairline()
            val sel = vm.mode == m
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .background(if (sel) cs.primary.copy(alpha = 0.08f) else cs.surface)
                    .clickable { vm.mode = m }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(modeGlyph(m), null, Modifier.size(24.dp), tint = if (sel) cs.primary else cs.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.title, style = MaterialTheme.typography.titleMedium)
                    Text(m.desc, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1)
                }
                RadioDot(sel)
            }
        }
    }
}

@Composable
private fun StarredRow(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    val total = vm.starred.size
    val due = vm.dueStarCount()
    Panel(padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).clickable { vm.startStarReview() }.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Glyphs.StarFilled, null, Modifier.size(24.dp), tint = cs.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Starred", style = MaterialTheme.typography.titleMedium)
                Text(
                    "$total saved" + if (due > 0) " · $due due now" else " · next reminder scheduled",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1,
                )
            }
            Text("Review", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
    }
}

/** Asks once for the notification permission while nudges are on but not allowed yet. */
@Composable
private fun NotificationPrompt(vm: AppViewModel) {
    if (Build.VERSION.SDK_INT < 33 || vm.store.nudgeLevel == "off") return
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) com.sags.german.notify.Nudges.schedule(context)
    }
    if (granted) return
    Panel {
        Text("Let me nudge you", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "A few quick quizzes a day, whenever you have a minute – answer right in the notification.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Allow notifications", { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) })
    }
}

/** Entry to "I wanted to say …" – the user's own phrases. */
@Composable
private fun WantedToSayRow(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    val count = vm.myPhrases.size
    Panel(padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).clickable { vm.screen = Screen.MY_PHRASES }.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Glyphs.Pen, null, Modifier.size(24.dp), tint = cs.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("I wanted to say …", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (count == 0) "Turn what you couldn't say into practice" else "$count of your own phrases in practice",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1,
                )
            }
            Text("Add", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
    }
}

@Composable
private fun StatsPanel(vm: AppViewModel) {
    val s = vm.store
    val cards = vm.allCards()
    val srs = s.srs()
    val today = Store.today()
    val seen = cards.count { it.id in srs }
    val known = cards.count { (srs[it.id]?.box ?: 0) >= 3 }
    val due = cards.count { srs[it.id]?.let { x -> x.due <= today } == true }
    val acc = if (s.totalAnswered > 0) "${100 * s.totalCorrect / s.totalAnswered}%" else "–"
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallCaps("Progress")
        Panel(padding = 0.dp) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                BigStat("$seen", "of ${cards.size} seen", Modifier.weight(1f))
                VHairline()
                BigStat("$known", "mastered", Modifier.weight(1f))
                VHairline()
                BigStat("$due", "to review", Modifier.weight(1f))
                VHairline()
                BigStat(acc, "accuracy", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BigStat(value: String, label: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
