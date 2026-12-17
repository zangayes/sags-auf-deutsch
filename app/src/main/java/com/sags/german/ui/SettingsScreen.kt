package com.sags.german.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sags.german.AppViewModel
import com.sags.german.Screen
import com.sags.german.ai.ClaudeModels
import com.sags.german.logic.Speaker
import com.sags.german.data.Categories
import com.sags.german.data.Store

@Composable
fun SettingsScreen(vm: AppViewModel) {
    @Suppress("UNUSED_VARIABLE") val t = vm.tick
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val context = LocalContext.current

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.message = "Without the notification permission, nudges can't be shown."
        com.sags.german.notify.Nudges.schedule(context)
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Back, "Back", { vm.screen = Screen.HOME }, tint = cs.onSurface)
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }
        Hairline()
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Group("Appearance") {
                Segmented(
                    listOf("system", "light", "dark"), vm.themeMode,
                    label = { when (it) { "light" -> "Light"; "dark" -> "Night"; else -> "System" } },
                    onSelect = { vm.setTheme(it) },
                )
            }

            Group("Sentences per round") {
                Segmented(listOf(5, 10, 15, 20), s.dailyGoal, label = { "$it" }, onSelect = { s.dailyGoal = it; vm.bump() })
                Hint("One finished round a day keeps your streak.")
            }

            Group("Topics") {
                Panel(padding = 0.dp) {
                    Categories.all.forEachIndexed { i, c ->
                        if (i > 0) Hairline()
                        val on = c in s.categories
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                val new = if (on) s.categories - c else s.categories + c
                                if (new.isNotEmpty()) { s.categories = new; vm.bump() }
                            }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(Categories.label(c), style = MaterialTheme.typography.titleMedium)
                                Text(Categories.desc(c), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                            }
                            CheckSquare(on)
                        }
                    }
                }
            }

            Group("Nudges") {
                Hint("A few short quizzes a day at changing times, answerable right in the notification. 'Later' or swiping one away brings it back after a while.")
                Segmented(
                    listOf("off", "few", "normal", "often"), s.nudgeLevel,
                    label = { when (it) { "off" -> "Off"; "few" -> "Few"; "normal" -> "Normal"; else -> "Often" } },
                    onSelect = { level ->
                        if (level != "off" && Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        s.nudgeLevel = level
                        com.sags.german.notify.Nudges.schedule(context)
                    },
                )
                Hint(when (s.nudgeLevel) { "off" -> "No nudges."; "few" -> "About 2 a day."; "often" -> "About 6 a day."; else -> "About 4 a day." })
                Panel(padding = 0.dp) {
                    fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Only between", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = {
                            TimePickerDialog(context, { _, h, m ->
                                s.nudgeFrom = h * 60 + m; com.sags.german.notify.Nudges.schedule(context)
                            }, s.nudgeFrom / 60, s.nudgeFrom % 60, true).show()
                        }) { Text(hm(s.nudgeFrom), style = MaterialTheme.typography.titleLarge, color = cs.primary) }
                        Text("and", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        TextButton(onClick = {
                            TimePickerDialog(context, { _, h, m ->
                                s.nudgeUntil = h * 60 + m; com.sags.german.notify.Nudges.schedule(context)
                            }, s.nudgeUntil / 60, s.nudgeUntil % 60, true).show()
                        }) { Text(hm(s.nudgeUntil), style = MaterialTheme.typography.titleLarge, color = cs.primary) }
                    }
                    Hairline()
                    SwitchRow("Starred sentences", "Bring them back at growing intervals until you know them 3 times in a row", s.starReminders) { on ->
                        s.starReminders = on
                        com.sags.german.notify.Stars.schedule(context)
                    }
                }
            }

            AzureSettings(vm)

            VoiceSettings(vm)

            AiSettings(vm)

            Group("Updates") { UpdatePanel(vm, showCheckButton = true) }

            var confirmReset by remember { mutableStateOf(false) }
            Group("Progress") {
                Hint("${vm.totalCardCount()} sentences in your deck, ${vm.customCards.size} written by AI.")
                val hiddenCount = s.hiddenIds.size
                if (hiddenCount > 0) {
                    QuietButton("Restore $hiddenCount removed sentence${if (hiddenCount == 1) "" else "s"}", { vm.restoreHidden() })
                }
                QuietButton("Reset streak and progress", { confirmReset = true }, color = acc.bad)
            }
            if (confirmReset) {
                AlertDialog(
                    onDismissRequest = { confirmReset = false },
                    title = { Text("Reset everything?") },
                    text = { Text("Your streak, history and learning progress will be deleted. Settings and AI sentences stay.") },
                    confirmButton = { TextButton(onClick = { vm.resetProgress(); confirmReset = false }) { Text("Reset", color = acc.bad) } },
                    dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SecretField(label: String, value: String, placeholder: String, secret: Boolean = true, onChange: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it; onChange(it) },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        shape = Corner,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = cs.surface, unfocusedContainerColor = cs.surface, unfocusedBorderColor = cs.outline,
        ),
    )
}

/** One endpoint + key for everything Azure (AI tutor and natural voices). */
@Composable
private fun AzureSettings(vm: AppViewModel) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    Group("Azure (Microsoft Foundry)") {
        Hint("Paste these two once from the Foundry home page – they're used for the AI tutor and the natural voices. Any of the endpoint URLs shown there works.")
        SecretField("Endpoint", s.azureEndpoint, "https://….openai.azure.com", secret = false) { s.azureEndpoint = it; vm.applyVoiceSettings() }
        SecretField("API key", s.azureKey, "API key") { s.azureKey = it; vm.applyVoiceSettings() }
        if (vm.azureTesting) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
                Spacer(Modifier.width(12.dp))
                Text("Testing…", color = cs.onSurfaceVariant)
            }
        } else {
            QuietButton("Test connection", { vm.testAzure() }, Modifier.fillMaxWidth(), enabled = s.azureConfigured)
        }
        vm.azureTest?.let { t ->
            Note(t.aiMessage, if (t.aiOk) acc.good else acc.bad)
            Note(t.voiceMessage, if (t.voiceOk) acc.good else acc.bad)
        }
    }
}

@Composable
private fun AiSettings(vm: AppViewModel) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    var genCat by remember { mutableStateOf("friends") }
    var confirmDelete by remember { mutableStateOf(false) }

    Group("AI tutor (optional)") {
        Hint("An AI checks your exact wording, explains mistakes and writes new sentences. Keys stay on this phone.")
        Segmented(
            listOf("gemini", "azure", "claude"), s.aiProvider,
            label = { when (it) { "gemini" -> "Gemini"; "azure" -> "Azure"; else -> "Claude" } },
            onSelect = { s.aiProvider = it },
        )
        if (s.aiProvider == "gemini") {
            Hint(
                "Free key from aistudio.google.com. When Gemini's free daily limit is used up, the app switches to Azure automatically" +
                    if (s.azureConfigured) " (model \"${s.azureDeployment}\")." else " – fill in the Azure box above for that."
            )
            SecretField("Gemini API key", s.geminiKey, "API key") { s.geminiKey = it }
            SecretField("Gemini model", s.geminiModel, com.sags.german.ai.GeminiBackend.DEFAULT_MODEL, secret = false) { s.geminiModel = it }
            Panel(padding = 0.dp) {
                SwitchRow("Ask the AI automatically", "When your answer doesn't match a saved version", s.autoAi) { s.autoAi = it }
            }
        } else if (s.aiProvider == "azure") {
            if (!s.azureConfigured) Hint("Fill in the Azure box above first.")
            SecretField("Model (deployment name)", s.azureDeployment, Store.DEFAULT_DEPLOYMENT, secret = false) { s.azureDeployment = it }
            Panel(padding = 0.dp) {
                SwitchRow("Ask the AI automatically", "When your answer doesn't match a saved version", s.autoAi) { s.autoAi = it; vm.bump() }
            }
        } else {
            Hint("Uses your own API key from console.anthropic.com.")
            SecretField("API key", s.apiKey, "sk-ant-…") { s.apiKey = it; vm.bump() }
            Panel(padding = 0.dp) {
                ClaudeModels.options.forEachIndexed { i, (id, label) ->
                    if (i > 0) Hairline()
                    Row(
                        Modifier.fillMaxWidth().clickable { s.model = id; vm.bump() }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        RadioDot(s.model == id)
                    }
                }
                Hairline()
                SwitchRow("Ask Claude automatically", "When your answer doesn't match a saved version", s.autoAi) { s.autoAi = it; vm.bump() }
            }
        }

        if (vm.aiTesting) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
                Spacer(Modifier.width(12.dp))
                Text("Testing…", color = cs.onSurfaceVariant)
            }
        } else {
            QuietButton("Test AI tutor", { vm.testAi() }, Modifier.fillMaxWidth())
        }
        vm.aiTest?.let { (ok, msg) -> Note(msg, if (ok) acc.good else acc.bad) }

        Spacer(Modifier.height(4.dp))
        SmallCaps("Write new sentences")
        Segmented(Categories.all, genCat, label = { Categories.short(it) }, onSelect = { genCat = it })
        if (vm.generating) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
                Spacer(Modifier.width(12.dp))
                Text("Writing sentences…", color = cs.onSurfaceVariant)
            }
        } else {
            QuietButton(
                "Add 10 ${Categories.short(genCat).lowercase()} sentences", { vm.generate(genCat) },
                Modifier.fillMaxWidth(), icon = Glyphs.Spark, color = cs.primary, enabled = vm.hasApiKey,
            )
        }
        if (vm.customCards.isNotEmpty()) {
            TextButton(onClick = { confirmDelete = true }) { Text("Delete all ${vm.customCards.size} AI sentences", color = acc.bad) }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete AI sentences?") },
            text = { Text("All ${vm.customCards.size} generated sentences will be removed. The built-in ones stay.") },
            confirmButton = { TextButton(onClick = { vm.deleteCustomCards(); confirmDelete = false }) { Text("Delete", color = acc.bad) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun VoiceSettings(vm: AppViewModel) {
    val s = vm.store
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val sp = vm.speaker
    Group("Voice") {
        Panel(padding = 0.dp) {
            SwitchRow("Read answers aloud", "Hear the German after each answer", s.autoSpeak) { s.autoSpeak = it }
        }

        // one list = one decision: which voice. Tapping a row selects it and plays a sample.
        // "selected" shows the voice that will really play (natural ones need the Azure box).
        val natural = s.ttsSource == "azure" && s.azureConfigured
        Panel(padding = 0.dp) {
            com.sags.german.logic.AzureVoices.options.forEach { (name, label) ->
                VoiceRow(
                    title = label.substringBefore(" ·"),
                    detail = "Natural · " + label.substringAfter("· "),
                    selected = natural && s.azureVoice == name,
                    enabled = s.azureConfigured,
                ) { s.ttsSource = "azure"; vm.chooseAzureVoice(name) }
                Hairline()
            }
            VoiceRow(
                title = "Phone voice",
                detail = "Built into your phone · works offline",
                selected = !natural,
                enabled = true,
            ) { vm.usePhoneVoice() }
        }
        if (!s.azureConfigured) Hint("The natural voices need the Azure box above.")

        if (!natural) {
            if (sp.engines.size > 1) {
                SmallCaps("Phone speech engine")
                Panel(padding = 0.dp) {
                    sp.engines.forEachIndexed { i, (pkg, label) ->
                        if (i > 0) Hairline()
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.chooseEngine(pkg) }.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            RadioDot(sp.currentEngine == pkg)
                        }
                    }
                }
            }
            if (sp.ready) {
                SmallCaps("Phone voice")
                val options = listOf(Triple<String?, String, String>(null, "Default", "Whatever the engine picks")) +
                    sp.voices.map { Triple<String?, String, String>(it.name, it.label, it.detail) }
                CollapsibleChoice(options, s.ttsVoice) { vm.chooseVoice(it) }
            }
            QuietButton("More phone voices (Android settings)", { Speaker.openSystemSettings(context) }, Modifier.fillMaxWidth())
        }

        // speed: its own labelled row, so it reads as a separate setting
        Panel(padding = 0.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Speed", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(12.dp))
                val rates = listOf(0.75f, 0.95f, 1.15f)
                Segmented(
                    rates, rates.minByOrNull { kotlin.math.abs(it - s.ttsRate) }!!,
                    label = { when (it) { 0.75f -> "Slower"; 0.95f -> "Normal"; else -> "Faster" } },
                    onSelect = { vm.chooseRate(it) },
                    modifier = Modifier.width(250.dp),
                )
            }
        }
    }
}

@Composable
private fun VoiceRow(title: String, detail: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Glyphs.Speaker, null, Modifier.size(20.dp), tint = if (selected) cs.primary else cs.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        RadioDot(selected)
    }
}

/** Shows only the current choice; tapping opens the list, choosing closes it again. */
@Composable
private fun <T> CollapsibleChoice(options: List<Triple<T, String, String>>, selected: T, onSelect: (T) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Panel(padding = 0.dp) {
        if (!open) {
            val current = options.firstOrNull { it.first == selected } ?: options.first()
            Row(
                Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(current.second, style = MaterialTheme.typography.titleMedium)
                    Text(current.third, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
                Text("Change", style = MaterialTheme.typography.labelLarge, color = cs.primary)
            }
        } else {
            options.forEachIndexed { i, (value, title, detail) ->
                if (i > 0) Hairline()
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(value); open = false }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(detail, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    }
                    RadioDot(value == selected)
                }
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SmallCaps(title)
        content()
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = cs.primary, checkedThumbColor = cs.onPrimary,
                uncheckedTrackColor = cs.surfaceVariant, uncheckedBorderColor = cs.outline,
            ),
        )
    }
}
