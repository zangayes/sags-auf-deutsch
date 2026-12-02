package com.sags.german.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sags.german.AppViewModel
import com.sags.german.Screen

@Composable
fun SummaryScreen(vm: AppViewModel) {
    val s = vm.summary ?: return
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val scale = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    val pct = if (s.total > 0) 100 * s.correct / s.total else 0
    val praise = when {
        pct >= 90 -> "Hervorragend."
        pct >= 70 -> "Sehr gut."
        pct >= 50 -> "Gut gemacht."
        else -> "Dranbleiben."
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Glyphs.Flame, null, Modifier.size(96.dp).scale(scale.value), tint = acc.flame)
            Spacer(Modifier.height(12.dp))
            Text("${s.streak}", style = MaterialTheme.typography.displayLarge, color = acc.flame)
            SmallCaps(if (s.streak == 1) "day in a row" else "days in a row")
            Spacer(Modifier.height(14.dp))
            Text(
                when {
                    s.starReview -> "Starred review done. The ones you knew come back later, the others sooner."
                    s.newDay -> if (s.streak == 1) "Streak started. Come back tomorrow." else "Streak extended. See you tomorrow."
                    else -> "Today already counted — extra practice never hurts."
                },
                style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            if (s.earnedFreeze) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyphs.Snow, null, Modifier.size(18.dp), tint = acc.ice)
                    Spacer(Modifier.width(8.dp))
                    Text("You earned a streak freeze.", color = acc.ice, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(36.dp))
            Panel(padding = 0.dp) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Column(Modifier.weight(1f).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${s.correct} / ${s.total}", style = MaterialTheme.typography.headlineSmall)
                        SmallCaps("correct")
                    }
                    VHairline()
                    Column(Modifier.weight(1f).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(praise, style = MaterialTheme.typography.headlineSmall)
                        SmallCaps("$pct %")
                    }
                }
            }
        }
        PrimaryButton("Done", { vm.screen = Screen.HOME })
        Spacer(Modifier.height(10.dp))
        QuietButton("Another round", { vm.startSession() }, Modifier.fillMaxWidth().height(52.dp))
    }
}
