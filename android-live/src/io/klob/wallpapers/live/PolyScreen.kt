package io.klob.wallpapers.live

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.klob.design.KlobShape
import io.klob.design.KlobTheme
import io.klob.wallpapers.poly.Poly.*
import io.klob.wallpapers.poly.Poly.Target
import io.klob.wallpapers.poly.Poly.Settings as PolySettings
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun PolyScreen(
    watch: Watch?, connection: String, result: WatchNotice?, progress: String?,
    onClose: () -> Unit, onApply: (WatchCommand) -> Unit
) {
    val colors = KlobTheme.colors
    val saving = progress != null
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
                Copy("Morph tempo drives the shapes. The line marks the confidence needed for each hit to count. The squares fill as hits line up with a candidate tempo.")
                Copy("Four matching hits at 55% or higher lock the beat. It takes 48% to keep it. A steady tempo carries more weight over time. Switching takes 8 to 11 matching hits at 65% or higher.")
                Copy("When the beat drops out, the watch holds the last reliable tempo for 30 seconds, then uses 120 BPM. Last lock stays visible for this session.")
                Copy("Choose 8 beats for two bars of 4/4. Choose 2×, 3× or 4× for multiple changes per beat. Bass pulse adds a synchronized thump and glow.")
                Heading("Watch Gestures")
                Copy("Tap to switch between Pure, Clock and Dim. Double tap to change the morph interval. Hold to toggle bass pulse.")
                Copy("Swipe up to listen or down to stop. Allow microphone access on the watch. Press the crown to exit.")
            }
        }
        HorizontalDivider(color = colors.line)
        if (result != null && (!dirty || result != WatchNotice.SAVED)) {
            Text(result.text, Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp, 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
                color = if (result == WatchNotice.SAVED) colors.accent else colors.error,
                fontSize = 14.sp, lineHeight = 20.sp)
        }
        val action = if (watch != null && selected != null) WatchCommand(watch, selected) else null
        WatchActions(action, progress, onClose, onApply)
    }
}

@Composable
private fun WatchActions(
    action: WatchCommand?, progress: String?, onClose: () -> Unit, onApply: (WatchCommand) -> Unit
) {
    val colors = KlobTheme.colors
    val enabled = action?.enabled == true && progress == null
    val secondary: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedButton(onClick = onClose, enabled = progress == null, shape = KlobShape,
            modifier = modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(8.dp),
            border = BorderStroke(1.dp, colors.edge),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.text)) {
            Text(if (action?.save == true) "Cancel" else "Back")
        }
    }
    val primary: @Composable (Modifier) -> Unit = { modifier ->
        if (action != null) {
            Button(onClick = { onApply(action) }, enabled = enabled, shape = KlobShape,
                modifier = modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(8.dp),
                border = BorderStroke(1.dp, if (enabled) colors.accent else colors.edge),
                colors = ButtonDefaults.buttonColors(containerColor = colors.brandGreen,
                    contentColor = colors.onBrandGreen, disabledContentColor = colors.muted,
                    disabledContainerColor = colors.hover)) {
                Text(progress ?: action.label, textAlign = TextAlign.Center)
            }
        }
    }
    BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp, 10.dp)) {
        if (maxWidth < 260.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                primary(Modifier.fillMaxWidth())
                secondary(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                secondary(Modifier.weight(1f).fillMaxHeight())
                primary(Modifier.weight(1.55f).fillMaxHeight())
            }
        }
    }
}

private fun tempo(bpm: Double) = String.format(Locale.US, "%.1f BPM", bpm)

@Composable
private fun Readings(status: Status) {
    val colors = KlobTheme.colors
    if (status.mic == Mic.IDLE) {
        Copy("rgb poly is closed on the watch.")
        return
    }
    val evidence = status.evidence
    val listening = status.mic == Mic.LISTENING
    val confidence = status.confidence
    val source = when (status.source) {
        Source.LIVE -> "Live"
        Source.HELD -> if (evidence == null) "Held" else "Held // ${evidence.holdSeconds} s left"
        else -> "Default"
    }
    val goal = when (evidence?.target) {
        Target.KEEP -> "Keep"
        Target.SWITCH -> "Switch"
        else -> "Lock"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1.15f)) {
            Copy("Morph tempo")
            Reading(tempo(status.bpm))
            Copy(source, when (status.source) {
                Source.LIVE -> colors.accent
                Source.HELD -> colors.warning
                else -> colors.muted
            })
        }
        if (listening) {
            Column(Modifier.weight(1f)) {
                Copy("Confidence")
                Reading(if (confidence >= 0) "$confidence%" else null)
                if (evidence != null) Copy("$goal at ${evidence.threshold}%")
            }
        }
    }
    if (listening && evidence != null) {
        ConfidenceBar(confidence, evidence.threshold, goal)
        if (evidence.required > 0) {
            val candidate = when {
                evidence.candidateBpm > 0 -> "Candidate // ${tempo(evidence.candidateBpm)}"
                status.source == Source.DEFAULT && evidence.lastBpm > 0 -> "Last lock // ${tempo(evidence.lastBpm)}"
                else -> "Listening for a steady beat…"
            }
            Copy(candidate, if (evidence.candidateBpm > 0) colors.text else colors.muted)
            HitProgress(evidence.hits, evidence.required)
        } else {
            Copy(if (confidence >= evidence.threshold) "Beat locked" else "Waiting for the next beat", colors.text)
            val interval = 60_000 * status.settings.rate.beats / status.bpm
            Copy("Morph interval // ${interval.roundToInt()} ms")
        }
    }
    if (status.source == Source.DEFAULT && evidence != null && evidence.lastBpm > 0 &&
        (!listening || evidence.candidateBpm > 0)) {
        Copy("Last lock // ${tempo(evidence.lastBpm)}")
    }
    val mic = when (status.mic) {
        Mic.OFF -> "Watch microphone off"
        Mic.PERMISSION -> "Swipe up in rgb poly and allow microphone access."
        Mic.STARTING -> "Starting watch microphone…"
        Mic.UNAVAILABLE -> "Microphone unavailable. Reopen rgb poly on the watch."
        Mic.LISTENING -> if (evidence == null) "Update rgb poly for detailed beat readings." else null
        else -> null
    }
    if (mic != null) Copy(mic,
        if (status.mic == Mic.UNAVAILABLE || status.mic == Mic.PERMISSION) colors.warning else colors.muted)
}

@Composable
private fun ConfidenceBar(confidence: Int, threshold: Int, goal: String) {
    val colors = KlobTheme.colors
    Canvas(Modifier.fillMaxWidth().height(18.dp).semantics {
        contentDescription = "Beat confidence. $goal at $threshold percent."
        if (confidence >= 0) progressBarRangeInfo = ProgressBarRangeInfo(confidence.toFloat(), 0f..100f)
        else stateDescription = "Waiting for a reading"
    }) {
        val top = 5.dp.toPx()
        val height = size.height - 2 * top
        drawRect(colors.edge, Offset(0f, top), Size(size.width, height))
        val border = 1.dp.toPx()
        drawRect(colors.hover, Offset(border, top + border), Size(size.width - 2 * border, height - 2 * border))
        if (confidence > 0) drawRect(if (confidence >= threshold) colors.accent else colors.muted,
            Offset(0f, top), Size(size.width * confidence / 100f, height))
        val x = size.width * threshold / 100f
        val end = Offset(x, size.height)
        drawLine(colors.surface, Offset(x, 0f), end, 4.dp.toPx())
        drawLine(colors.text, Offset(x, 0f), end, 2.dp.toPx())
    }
}

@Composable
private fun HitProgress(hits: Int, required: Int) {
    val colors = KlobTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Copy("$hits of $required hits")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(required) { index ->
                Box(Modifier.size(8.dp).then(if (index < hits) Modifier.background(colors.accent)
                    else Modifier.border(1.dp, colors.edge)))
            }
        }
    }
}

@Composable
private fun Reading(value: String?) {
    Text(value ?: "–", color = if (value == null) KlobTheme.colors.muted else KlobTheme.colors.text,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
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
