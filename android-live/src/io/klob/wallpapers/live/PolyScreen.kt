package io.klob.wallpapers.live

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.klob.design.KlobShape
import io.klob.design.KlobTheme
import io.klob.wallpapers.poly.Poly.*
import io.klob.wallpapers.poly.Poly.Settings as PolySettings
import java.util.Locale

@Composable
internal fun PolyScreen(
    watch: Watch?, connection: String, result: String, saving: Boolean,
    onClose: () -> Unit, onApply: (Change) -> Unit
) {
    val colors = KlobTheme.colors
    val status = watch?.status
    // Only restart the draft on a real configuration change, never on a BPM update.
    var draft by remember(watch?.id, status?.settings) { mutableStateOf(status?.settings) }
    val selected = draft
    val dirty = selected != status?.settings
    Column(Modifier.fillMaxSize().background(colors.surface).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 600.dp).weight(1f).verticalScroll(rememberScrollState())
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(buildAnnotatedString {
                append("rgb poly ")
                withStyle(SpanStyle(color = colors.accent)) { append("//") }
                append(" Watch")
            }, Modifier.clearAndSetSemantics { heading(); contentDescription = "rgb poly, Watch" },
                color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Panel {
                if (status == null) {
                    Copy(connection, colors.muted)
                    Copy("Install rgb poly and rgb poly link on your paired watch. Open rgb poly once. This screen reconnects automatically.")
                } else {
                    Copy(watch.name + " // Connected", colors.accent)
                    Readings(status)
                }
                if (result.isNotEmpty() && !dirty) {
                    Copy(result, if (result.startsWith("Saved")) colors.accent else colors.warning)
                }
            }
            if (selected != null) {
                Panel {
                    Heading("Watch Settings")
                    val mode = selected.mode
                    val rate = selected.rate
                    val listen = selected.listen
                    val bass = selected.bass
                    Copy("Display mode")
                    Choices(Mode.values().toList(), mode, !saving,
                        { it.name.lowercase().replaceFirstChar(Char::uppercaseChar) }) {
                        draft = PolySettings(it, rate, listen, bass)
                    }
                    Copy("Beats per morph")
                    Choices(listOf(Rate.EIGHT, Rate.FOUR, Rate.TWO, Rate.BEAT), rate, !saving,
                        { it.beats.toInt().toString() },
                        { if (it == "1") "1 beat per morph" else "$it beats per morph" }) {
                        draft = PolySettings(mode, it, listen, bass)
                    }
                    Copy("Morphs per beat")
                    Choices(listOf(Rate.DOUBLE, Rate.TRIPLE, Rate.QUAD), rate, !saving,
                        { it.label.substringBefore(" ") }, { "$it per beat" }) {
                        draft = PolySettings(mode, it, listen, bass)
                    }
                    Toggle("Watch microphone", listen, !saving) {
                        draft = PolySettings(mode, rate, it, bass)
                    }
                    Toggle("Bass pulse", bass, !saving) {
                        draft = PolySettings(mode, rate, listen || it, it)
                    }
                    if (!listen) Copy("Beat detection and bass pulse pause while the microphone is off.")
                }
            }
            Panel {
                Heading("How It Works")
                Copy("The watch listens for bass hits while rgb poly is open. Only settings and beat readings reach the phone.")
                Copy("Confidence shows how regularly the hits line up. If the beat drops out, the watch holds the last reliable tempo for 30 seconds, then uses 120 BPM.")
                Copy("Choose 8 beats for two bars of 4/4. Choose 2×, 3× or 4× for multiple changes per beat. Bass pulse adds a synchronized thump and glow.")
                Heading("Watch Gestures")
                Copy("Tap to switch between Pure, Clock and Dim. Double tap to change the morph interval. Hold to toggle bass pulse.")
                Copy("Swipe up to listen or down to stop. Allow microphone access on the watch. Press the crown to exit.")
            }
        }
        HorizontalDivider(color = colors.line)
        Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp, 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onClose, enabled = !saving, shape = KlobShape,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                border = BorderStroke(1.dp, colors.edge),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text)) {
                Text(if (dirty) "Cancel" else "Back")
            }
            if (selected != null && watch != null) {
                Button(onClick = { onApply(Change(watch, selected)) }, enabled = dirty && !saving,
                    shape = KlobShape, modifier = Modifier.weight(1.3f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(8.dp),
                    border = BorderStroke(1.dp, if (dirty) colors.accent else colors.edge),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.brandGreen,
                        contentColor = colors.onBrandGreen, disabledContentColor = colors.muted,
                        disabledContainerColor = colors.hover)) {
                    Text(if (saving) "SAVING…" else "APPLY TO WATCH")
                }
            }
        }
    }
}

@Composable
private fun Readings(status: Status) {
    val colors = KlobTheme.colors
    val live = status.source == Source.LIVE
    val idle = status.mic == Mic.IDLE
    val bpm = String.format(Locale.US, "%.1f BPM", status.bpm)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1.3f)) {
            Copy("Detected tempo")
            Reading(if (live) bpm else null)
        }
        Column(Modifier.weight(1f)) {
            Copy("Confidence")
            Reading(if (status.confidence >= 0) "${status.confidence}%" else null)
        }
    }
    if (!idle && !live) Copy("Morph tempo // $bpm " +
            if (status.source == Source.HELD) "(held)" else "(default)")
    val mic = when (status.mic) {
        Mic.IDLE -> "Open rgb poly on your watch to see live readings."
        Mic.OFF -> "Watch microphone off"
        Mic.PERMISSION -> "Swipe up in rgb poly and allow microphone access."
        Mic.STARTING -> "Starting watch microphone…"
        Mic.LISTENING -> if (live) "Watch microphone // Beat locked" else "Listening for a steady beat…"
        else -> "Microphone unavailable. Reopen rgb poly on the watch."
    }
    Copy(mic, if (status.mic == Mic.UNAVAILABLE || status.mic == Mic.PERMISSION) colors.warning else colors.muted)
}

@Composable
private fun Reading(value: String?) {
    Text(value ?: "–", color = if (value == null) KlobTheme.colors.muted else KlobTheme.colors.text,
        fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
        modifier = if (value == null) Modifier.clearAndSetSemantics { contentDescription = "Unavailable" } else Modifier)
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().border(1.dp, KlobTheme.colors.line).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.semantics { heading() }, color = KlobTheme.colors.text, fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Copy(text: String, color: Color = KlobTheme.colors.muted) {
    Text(text, color = color, fontSize = 14.sp, lineHeight = 20.sp)
}

@Composable
private fun <T> Choices(values: List<T>, selected: T, enabled: Boolean, label: (T) -> String,
    spoken: (String) -> String = { it }, onSelect: (T) -> Unit) {
    val colors = KlobTheme.colors
    Row(Modifier.selectableGroup().fillMaxWidth().height(IntrinsicSize.Min)) {
        for (value in values) {
            val active = value == selected
            val name = label(value)
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                .background(if (active) colors.accentSoft else colors.surface)
                .border(1.dp, if (active) colors.accentBorder else colors.edge)
                .selectable(active, enabled, Role.RadioButton) { onSelect(value) }
                .padding(4.dp), contentAlignment = Alignment.Center) {
                Text(name, color = if (active) colors.accent else colors.text, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = spoken(name) })
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    val colors = KlobTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = colors.text, fontSize = 15.sp)
        Switch(checked, null, enabled = enabled, colors = SwitchDefaults.colors(
            checkedTrackColor = colors.accent, checkedThumbColor = colors.surface,
            uncheckedTrackColor = colors.hover, uncheckedBorderColor = colors.edge,
            uncheckedThumbColor = colors.muted))
    }
}
