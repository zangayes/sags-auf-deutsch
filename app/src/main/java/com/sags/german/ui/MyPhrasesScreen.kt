package com.sags.german.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.sags.german.AppViewModel
import com.sags.german.AppViewModel.PhraseState
import com.sags.german.Screen

/** "I wanted to say …": turn things the user couldn't say into practice cards. */
@Composable
fun MyPhrasesScreen(vm: AppViewModel) {
    val cs = MaterialTheme.colorScheme
    val acc = LocalAccents.current
    var wanted by remember { mutableStateOf("") }
    var situation by remember { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = cs.surface, unfocusedContainerColor = cs.surface, unfocusedBorderColor = cs.outline,
    )

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyphs.Back, "Back", { vm.discardPhrase(); vm.screen = Screen.HOME }, tint = cs.onSurface)
            Text("I wanted to say …", style = MaterialTheme.typography.headlineSmall)
        }
        Hairline()
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val st = vm.phrase) {
                is PhraseState.Preview -> {
                    val card = st.card
                    SmallCaps("Natural German")
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(card.de.first(), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                            GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(card.de.first()) })
                        }
                        card.de.drop(1).forEach { alt ->
                            Hairline()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(alt, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(alt) })
                            }
                        }
                    }
                    Labeled("You'll practise it as") {
                        Text(card.en, style = MaterialTheme.typography.titleLarge)
                        card.ctx?.let { Text("— $it", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = cs.onSurfaceVariant) }
                    }
                    card.note?.let { Note(it) }
                    PrimaryButton("Add to my practice", { vm.savePhrase(card); wanted = ""; situation = "" })
                    QuietButton("Not quite – try again", { vm.makePhrase(wanted, situation) }, Modifier.fillMaxWidth())
                }
                else -> {
                    Text(
                        "Couldn't find the words in a conversation? Write what you wanted to say – in English, " +
                            "in messy German, or mixed. You'll get the natural way to say it, and it becomes part of your practice.",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = wanted, onValueChange = { wanted = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("What did you want to say?") },
                        placeholder = { Text("e.g. I wanted to tell her I'm fed up with cleaning up after everyone", fontStyle = FontStyle.Italic) },
                        minLines = 3,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        shape = Corner, colors = fieldColors,
                    )
                    OutlinedTextField(
                        value = situation, onValueChange = { situation = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Where / to whom? (optional)") },
                        placeholder = { Text("e.g. my flatmate, at the Bürgeramt", fontStyle = FontStyle.Italic) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        shape = Corner, colors = fieldColors,
                    )
                    if (st is PhraseState.Working) {
                        Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.primary)
                            Spacer(Modifier.width(12.dp))
                            Text("Finding the natural way to say it …", color = cs.onSurfaceVariant)
                        }
                    } else {
                        PrimaryButton("Make it German", { vm.makePhrase(wanted, situation) }, enabled = wanted.isNotBlank() && vm.hasApiKey)
                    }
                    if (!vm.hasApiKey) Hint("This needs the AI tutor – set it up in Settings (Gemini is free).")
                    if (st is PhraseState.Error) Note(st.message, acc.bad)
                }
            }

            val mine = vm.myPhrases
            if (mine.isNotEmpty()) {
                Spacer(Modifier.heightIn(min = 4.dp))
                SmallCaps("My phrases · ${mine.size}")
                Panel(padding = 0.dp) {
                    mine.forEachIndexed { i, card ->
                        if (i > 0) Hairline()
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(card.de.first(), style = MaterialTheme.typography.bodyLarge)
                                Text(card.en, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                            }
                            GlyphButton(Glyphs.Speaker, "Listen", { vm.speak(card.de.first()) })
                            GlyphButton(Glyphs.Trash, "Delete", { vm.deletePhrase(card) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
