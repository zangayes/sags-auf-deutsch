package com.sags.german.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.sags.german.AppViewModel
import com.sags.german.AppViewModel.UpdateState
import com.sags.german.BuildConfig

/** Update status + actions. Used in Settings (with "check" button) and on Home (only when an update is ready). */
@Composable
fun UpdatePanel(vm: AppViewModel, showCheckButton: Boolean) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val st = vm.update
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showCheckButton) {
            Text(
                "Version ${BuildConfig.VERSION_NAME} · ${vm.totalCardCount()} sentences",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
        }
        when (st) {
            UpdateState.Idle -> Unit
            UpdateState.Checking -> Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
                Spacer(Modifier.width(12.dp))
                Text("Checking…", color = cs.onSurfaceVariant)
            }
            is UpdateState.Done -> Note(st.message, acc.good)
            is UpdateState.Error -> Note(st.message, acc.bad)
            is UpdateState.Available -> Panel {
                SmallCaps("New version ${st.release.versionCode}", color = cs.primary)
                if (st.release.notes.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(st.release.notes, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Update now", { vm.installUpdate() })
            }
            is UpdateState.Downloading -> Panel {
                SmallCaps("Downloading… ${(st.progress * 100).toInt()} %")
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(cs.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth(st.progress.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(cs.primary))
                }
            }
        }
        val busy = st is UpdateState.Checking || st is UpdateState.Downloading || st is UpdateState.Available
        if (showCheckButton && !busy) {
            QuietButton("Check for updates", { vm.checkForUpdates() }, Modifier.fillMaxWidth())
        }
    }
}
