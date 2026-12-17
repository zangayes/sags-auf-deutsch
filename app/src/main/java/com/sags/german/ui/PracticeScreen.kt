package com.sags.german.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.sags.german.AiState
import com.sags.german.AppViewModel
import com.sags.german.Phase
import com.sags.german.data.Categories
import com.sags.german.logic.ExType
import com.sags.german.logic.Item
import com.sags.german.logic.Mode
import com.sags.german.logic.Verdict

@Composable
fun PracticeScreen(vm: AppViewModel) {
    val item = vm.current ?: return
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val results = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            if (results.isNotEmpty()) vm.submitTranslation(results, fromSpeech = true)
        }
    }
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove this sentence?") },
            text = { Text("You won't see „${item.card.en}“ again. You can bring removed sentences back in Settings.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; vm.removeCurrent() }) { Text("Remove", color = LocalAccents.current.bad) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) vm.message = "Without notifications I can't remind you of starred sentences."
    }
    val listen: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "de-DE")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Sag's auf Deutsch …")
        }
        try { speechLauncher.launch(intent) } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No speech recognition on this phone – install/enable the Google app.", Toast.LENGTH_LONG).show()
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        // ---- top bar
        Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Close, "Quit", { vm.quitSession() })
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(cs.surfaceVariant)) {
                Box(
                    Modifier.fillMaxWidth(vm.index.toFloat() / vm.items.size).fillMaxHeight()
                        .clip(CircleShape).background(cs.primary)
                )
            }
            Spacer(Modifier.width(14.dp))
            Text("${vm.index + 1} / ${vm.items.size}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            GlyphButton(Glyphs.Trash, "Remove this sentence", { confirmRemove = true })
            val starred = vm.isStarred(item.card)
            GlyphButton(
                if (starred) Glyphs.StarFilled else Glyphs.Star,
                if (starred) "Remove star" else "Star – remind me later",
                {
                    if (vm.toggleStar(item.card) && Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                tint = if (starred) cs.primary else cs.onSurfaceVariant,
            )
        }
        if (vm.starReview) {
            SmallCaps("Starred review", Modifier.padding(horizontal = 20.dp), color = cs.primary)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallCaps(
                        Categories.short(item.card.cat) + "  ·  " + when (item.type) {
                            ExType.TRANSLATE -> "Say it in German"
                            ExType.GAP_CHOICE -> "Pick the word"
                            ExType.GAP_TYPE -> "Type the word"
                        }
                    )
                    if (item.card.custom) {
                        Spacer(Modifier.width(8.dp))
                        SmallCaps("·  AI", color = cs.primary)
                    }
                }
                Text(item.card.en, style = MaterialTheme.typography.headlineMedium)
                item.card.ctx?.let {
                    Text("— $it", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant)
                }
            }

            when (item.type) {
                ExType.TRANSLATE -> TranslateBody(vm, item, listen)
                ExType.GAP_CHOICE -> GapChoiceBody(vm, item)
                ExType.GAP_TYPE -> GapTypeBody(vm, item)
            }
            Spacer(Modifier.height(4.dp))
        }

        BottomBar(vm, item)
    }
}

@Composable
private fun inputColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)

// ------------------------------------------------------------------ Translate

@Composable
private fun TranslateBody(vm: AppViewModel, item: Item, listen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    // clear focus first: otherwise the Enter key-up lands on the next focusable view (the quit button)
    val submit = { focusManager.clearFocus(); vm.submitTranslation(listOf(vm.input)) }
    if (vm.phase == Phase.ANSWER) {
        val speakFirst = vm.mode == Mode.SPEAK
        val focus = remember { FocusRequester() }
        if (speakFirst) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(104.dp).clip(CircleShape).border(1.5.dp, cs.primary, CircleShape)
                        .background(cs.primary.copy(alpha = 0.07f)).clickable { listen() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Glyphs.Mic, "Speak", Modifier.size(42.dp), tint = cs.primary) }
                Spacer(Modifier.height(10.dp))
                Text("Tap and say it out loud", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
        }
        OutlinedTextField(
            value = vm.input,
            onValueChange = {
                // the Enter key in a multi-line field inserts "\n": treat it as "Check"
                if (it.contains('\n')) {
                    vm.input = it.replace("\n", " ").trim()
                    submit()
                } else vm.input = it
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).submitOnEnter(submit),
            placeholder = { Text(if (speakFirst) "…or type it" else "Auf Deutsch …", fontStyle = FontStyle.Italic) },
            textStyle = MaterialTheme.typography.titleLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            minLines = 2,
            shape = Corner,
            colors = inputColors(),
        )
        if (!speakFirst) {
            LaunchedEffect(item) { runCatching { focus.requestFocus() } }
            QuietButton("Speak instead", listen, Modifier.fillMaxWidth(), icon = Glyphs.Mic)
        }
        TextButton(onClick = { vm.reveal() }, modifier = Modifier.fillMaxWidth()) {
            Text("I said it in my head — show the answer", color = cs.onSurfaceVariant)
        }
        return
    }

    // ---- feedback
    val m = vm.match
    if (vm.revealed) {
        ResultLine(Tone.NEUTRAL, "Compare", "Be honest — did you get it?")
    } else if (m != null) {
        when (m.verdict) {
            Verdict.CORRECT -> ResultLine(Tone.GOOD, "Richtig.", "That's how a native would say it.")
            Verdict.CLOSE -> ResultLine(Tone.ALMOST, "Fast.", "Check the underlined words. Does it count?")
            Verdict.WRONG -> ResultLine(Tone.BAD, "Nicht ganz.", "Here's a natural way to say it.")
        }
        Labeled("You said") {
            Text(vm.input, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant)
        }
    }

    val almost = LocalAccents.current.almost
    val best = m?.best ?: item.card.de.first()
    Labeled("Answer") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // underline only for near-misses; a completely different answer would be all underlined
            val text = if (m != null && m.verdict == Verdict.CLOSE) {
                buildAnnotatedString {
                    m.diff.forEachIndexed { i, (w, ok) ->
                        if (i > 0) append(" ")
                        if (ok) append(w) else withStyle(SpanStyle(color = almost, textDecoration = TextDecoration.Underline)) { append(w) }
                    }
                }
            } else buildAnnotatedString { append(best) }
            Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(best) })
        }
    }
    val others = item.card.de.filter { it != best }
    if (others.isNotEmpty()) AlsoNatural(vm, others)
    item.card.note?.let { Note(it) }
    if (!vm.revealed) AiSection(vm)
}

@Composable
private fun AlsoNatural(vm: AppViewModel, others: List<String>) {
    Labeled("Also natural") {
        Column {
            others.forEachIndexed { i, alt ->
                if (i > 0) Hairline()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(alt, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(alt) })
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Gap: choose

@Composable
private fun GapChoiceBody(vm: AppViewModel, item: Item) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    GappedSentence(vm, item)
    val answered = vm.phase == Phase.FEEDBACK
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item.options.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { opt ->
                    val isAnswer = opt == item.card.gap
                    val isChosen = opt == vm.chosen
                    val tone = when {
                        answered && isAnswer -> acc.good
                        answered && isChosen -> acc.bad
                        else -> null
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(Corner)
                            .background(tone?.copy(alpha = 0.12f) ?: cs.surface)
                            .border(if (tone != null) 1.5.dp else 1.dp, tone ?: cs.outline, Corner)
                            .clickable(enabled = !answered) { vm.choose(opt) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(opt, style = MaterialTheme.typography.titleLarge, color = tone ?: cs.onSurface)
                    }
                }
            }
        }
    }
    if (answered) {
        if (vm.counted == true) ResultLine(Tone.GOOD, "Richtig.")
        else ResultLine(Tone.BAD, "Nicht ganz.", "The word is „${item.card.gap}“.")
        FullSentenceExtras(vm, item)
    }
}

// ------------------------------------------------------------------ Gap: type

@Composable
private fun GapTypeBody(vm: AppViewModel, item: Item) {
    val focusManager = LocalFocusManager.current
    GappedSentence(vm, item)
    if (vm.phase == Phase.ANSWER) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(item) { runCatching { focus.requestFocus() } }
        OutlinedTextField(
            value = vm.input,
            onValueChange = { vm.input = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).submitOnEnter { focusManager.clearFocus(); vm.submitWord() },
            placeholder = { Text("Missing word", fontStyle = FontStyle.Italic) },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus(); vm.submitWord() }),
            shape = Corner,
            colors = inputColors(),
        )
        TextButton(onClick = { vm.giveUpWord() }, modifier = Modifier.fillMaxWidth()) {
            Text("No idea — show me", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        when (vm.wordVerdict) {
            Verdict.CORRECT -> ResultLine(Tone.GOOD, "Richtig.")
            Verdict.CLOSE -> ResultLine(Tone.ALMOST, "Fast.", "Watch the spelling: „${item.card.gap}“.")
            else -> ResultLine(Tone.BAD, "Nicht ganz.", "The word is „${item.card.gap}“.")
        }
        if (vm.input.isNotBlank() && vm.wordVerdict != Verdict.CORRECT) {
            Labeled("You typed") {
                Text(vm.input, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FullSentenceExtras(vm, item)
    }
}

@Composable
private fun GappedSentence(vm: AppViewModel, item: Item) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    val card = item.card
    val s = card.de.first()
    val g = card.gap ?: return
    val i = card.gapIndex
    val filled = vm.phase == Phase.FEEDBACK
    val text = buildAnnotatedString {
        append(s.substring(0, i))
        if (filled) withStyle(SpanStyle(color = acc.good, textDecoration = TextDecoration.Underline)) { append(g) }
        else withStyle(SpanStyle(color = cs.primary)) { append(" _______ ") }
        append(s.substring(i + g.length))
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (filled) GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(s) })
        }
    }
}

@Composable
private fun FullSentenceExtras(vm: AppViewModel, item: Item) {
    val others = item.card.de.drop(1)
    if (others.isNotEmpty()) AlsoNatural(vm, others)
    item.card.note?.let { Note(it) }
}

// ------------------------------------------------------------------ AI

@Composable
private fun AiSection(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    when (val a = vm.ai) {
        AiState.Idle -> if (vm.hasApiKey) {
            QuietButton("Ask ${vm.aiName} about my sentence", { vm.askAi() }, Modifier.fillMaxWidth(), icon = Glyphs.Spark, color = cs.primary)
        }
        AiState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
            Spacer(Modifier.width(12.dp))
            Text("${vm.aiName.replaceFirstChar { it.uppercase() }} is reading your sentence…", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        is AiState.Error -> Note(a.message, acc.bad)
        is AiState.Done -> {
            val g = a.grade
            val (tone, title) = when (g.verdict) {
                "correct" -> Tone.GOOD to "That works."
                "minor" -> Tone.ALMOST to "Nearly — a small issue."
                else -> Tone.BAD to "Not quite."
            }
            val c = toneColor(tone)
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyphs.Spark, null, Modifier.size(16.dp), tint = c)
                    Spacer(Modifier.width(8.dp))
                    SmallCaps(if (vm.aiName == "Claude") "Claude" else "AI tutor", color = c)
                }
                Spacer(Modifier.height(6.dp))
                Text(title, style = MaterialTheme.typography.titleLarge, color = c)
                if (g.feedback.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(g.feedback, style = MaterialTheme.typography.bodyLarge)
                }
                g.corrected?.takeIf { it.trim() != vm.input.trim() }?.let { fixed ->
                    Spacer(Modifier.height(12.dp)); Hairline(); Spacer(Modifier.height(10.dp))
                    SmallCaps("Corrected")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fixed, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(fixed) })
                    }
                }
                g.natural?.let { n ->
                    Spacer(Modifier.height(10.dp)); Hairline(); Spacer(Modifier.height(10.dp))
                    SmallCaps("Most natural")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(n, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(n) })
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Bottom bar

@Composable
private fun BottomBar(vm: AppViewModel, item: Item) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    Column(Modifier.fillMaxWidth().background(cs.background)) {
        Hairline()
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            when {
                vm.phase == Phase.ANSWER && item.type == ExType.TRANSLATE ->
                    PrimaryButton("Check", { vm.submitTranslation(listOf(vm.input)) }, enabled = vm.input.isNotBlank())
                vm.phase == Phase.ANSWER && item.type == ExType.GAP_TYPE ->
                    PrimaryButton("Check", { vm.submitWord() }, enabled = vm.input.isNotBlank())
                vm.phase == Phase.ANSWER ->
                    Text("Choose the word that fits.", Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                vm.counted == null -> {
                    // self-assessment (revealed, or close answer)
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { vm.override(false); vm.next() },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = Corner,
                            border = androidx.compose.foundation.BorderStroke(1.dp, acc.bad),
                        ) {
                            Icon(Glyphs.Cross, null, Modifier.size(18.dp), tint = acc.bad)
                            Spacer(Modifier.width(8.dp))
                            Text("Not quite", color = acc.bad, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = { vm.override(true); vm.next() },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = Corner,
                            elevation = null,
                            colors = ButtonDefaults.buttonColors(containerColor = acc.good, contentColor = cs.surface),
                        ) {
                            Icon(Glyphs.Check, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Got it", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                else -> {
                    val ok = vm.counted == true
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (item.type == ExType.TRANSLATE && vm.ai !is AiState.Loading) {
                            TextButton(onClick = { vm.override(!ok) }, modifier = Modifier.weight(1f)) {
                                Text(
                                    if (ok) "Counts as correct · change" else "Counts as wrong · change",
                                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                                )
                            }
                        } else Spacer(Modifier.weight(1f))
                        // already known → don't show it again for months
                        if (ok) TextButton(onClick = { vm.next(tooEasy = true) }) {
                            Text("I know this", style = MaterialTheme.typography.bodyMedium, color = cs.primary)
                        }
                    }
                    PrimaryButton(
                        if (vm.index + 1 >= vm.items.size) "Finish" else "Weiter",
                        { vm.next() },
                        color = if (ok) acc.good else cs.primary,
                    )
                }
            }
        }
    }
}

/**
 * A hardware Enter key submits on key-UP and both events are consumed. Submitting on key-down
 * removed the text field, and the leftover key-up then clicked whatever got focus next (the quit button).
 */
private fun Modifier.submitOnEnter(onSubmit: () -> Unit): Modifier = onPreviewKeyEvent { e ->
    if (e.key != Key.Enter && e.key != Key.NumPadEnter) return@onPreviewKeyEvent false
    if (e.type == KeyEventType.KeyUp) onSubmit()
    true
}
