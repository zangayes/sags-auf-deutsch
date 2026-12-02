package com.sags.german.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Corner = RoundedCornerShape(8.dp)

@Composable
fun SmallCaps(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text.uppercase(), modifier = modifier, style = MaterialTheme.typography.labelSmall, color = color)
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
fun VHairline() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
}

/** A bordered paper panel. */
@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(Corner)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, Corner)
            .padding(padding),
        content = content,
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = Corner,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = MaterialTheme.colorScheme.onPrimary),
        elevation = null,
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = Corner,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = color)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun GlyphButton(glyph: ImageVector, description: String, onClick: () -> Unit, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    IconButton(onClick = onClick) { Icon(glyph, description, Modifier.size(22.dp), tint = tint) }
}

/** Equal-width segmented control. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(Corner).border(1.dp, cs.outline, Corner),
    ) {
        options.forEachIndexed { i, o ->
            if (i > 0) VHairline()
            val sel = o == selected
            Box(
                Modifier
                    .weight(1f)
                    .background(if (sel) cs.primary else cs.surface)
                    .clickable { onSelect(o) }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(o), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    color = if (sel) cs.onPrimary else cs.onSurface, maxLines = 1,
                )
            }
        }
    }
}

enum class Tone { GOOD, ALMOST, BAD, NEUTRAL }

@Composable
fun toneColor(t: Tone): Color {
    val a = LocalAccents.current
    return when (t) {
        Tone.GOOD -> a.good
        Tone.ALMOST -> a.almost
        Tone.BAD -> a.bad
        Tone.NEUTRAL -> MaterialTheme.colorScheme.primary
    }
}

/** Result heading: a coloured rule, a glyph and a serif title. */
@Composable
fun ResultLine(tone: Tone, title: String, sub: String? = null) {
    val c = toneColor(tone)
    val glyph = when (tone) {
        Tone.GOOD -> Glyphs.Check
        Tone.ALMOST -> Glyphs.Tilde
        Tone.BAD -> Glyphs.Cross
        Tone.NEUTRAL -> Glyphs.Spark
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(c))
        Spacer(Modifier.width(14.dp))
        Box(
            Modifier.size(34.dp).clip(CircleShape).border(1.5.dp, c, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(glyph, null, Modifier.size(20.dp), tint = c) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = c)
            sub?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** Short note with a thin rule on the left. */
@Composable
fun Note(text: String, ruleColor: Color = MaterialTheme.colorScheme.primary) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(2.dp).fillMaxHeight().background(ruleColor))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Labeled(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SmallCaps(label)
        content()
    }
}

/** Round radio indicator. */
@Composable
fun RadioDot(selected: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(20.dp).clip(CircleShape).border(1.5.dp, if (selected) cs.primary else cs.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(cs.primary))
    }
}

/** Square check indicator. */
@Composable
fun CheckSquare(checked: Boolean) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.size(20.dp).clip(shape)
            .background(if (checked) cs.primary else Color.Transparent)
            .border(1.5.dp, if (checked) cs.primary else cs.outline, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Glyphs.Check, null, Modifier.size(16.dp), tint = cs.onPrimary)
    }
}
