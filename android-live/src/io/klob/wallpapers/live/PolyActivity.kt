package io.klob.wallpapers.live

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.concurrent.futures.await
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import io.klob.design.KlobTheme
import io.klob.design.KlobThemeMode
import io.klob.wallpapers.poly.Poly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class PolyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val theme = Settings.open(this).getInt(Settings.THEME, AppStyle.SYSTEM)
        setTheme(if (AppStyle.light(this, theme)) R.style.AppThemeLight else R.style.AppTheme)
        super.onCreate(savedInstanceState)
        val font = FontFamily(
            Font(R.font.space_grotesk),
            Font(R.font.space_grotesk_semibold, FontWeight.SemiBold)
        )
        setContent {
            KlobTheme(KlobThemeMode.entries.getOrElse(theme) { KlobThemeMode.System }, font) {
                var watch by remember { mutableStateOf<Watch?>(null) }
                var message by remember { mutableStateOf("Looking for a watch…") }
                var command by remember { mutableStateOf<WatchCommand?>(null) }
                var result by remember { mutableStateOf<WatchNotice?>(null) }
                var opening by remember { mutableStateOf(false) }
                LaunchedEffect(result) {
                    if (result == WatchNotice.SAVED) {
                        delay(2_500)
                        result = null
                    }
                }
                // Only this foreground screen polls. A write cancels the previous read, then
                // waits for a fresh watch snapshot. Never queue commands for an offline node.
                LaunchedEffect(command) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        try {
                            while (isActive) {
                                val action = command
                                try {
                                    if (action == null) {
                                        watch = withTimeout(4_000) { exchange(null, watch) }
                                        if (watch?.status?.mic != Poly.Mic.IDLE &&
                                            (result == WatchNotice.OPEN_FAILED || result == WatchNotice.SAVED_CLOSED)) {
                                            result = null
                                        }
                                    } else {
                                        val outcome = action.execute(::exchange) {
                                            opening = true
                                            openOnWatch(it)
                                        }
                                        watch = outcome.watch
                                        result = outcome.notice
                                    }
                                } catch (e: Exception) {
                                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                                    watch = null
                                    message = (e as? LinkProblem)?.message ?: "Watch not reachable"
                                    if (action != null) result = action.unconfirmed
                                }
                                if (action != null) {
                                    command = null
                                    break
                                }
                                delay(if (watch?.status?.mic == Poly.Mic.LISTENING) 400 else 3_000)
                            }
                        } finally {
                            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                                watch = null
                                message = "Looking for a watch…"
                                command?.let { result = it.unconfirmed }
                                command = null
                            }
                        }
                    }
                }
                val progress = command?.let { if (opening) "OPENING…" else "SAVING…" }
                PolyScreen(watch, message, result, progress, onClose = { finish() }) {
                    result = null
                    opening = !it.save
                    command = it
                }
            }
        }
    }

    private class LinkProblem(message: String) : Exception(message)

    private suspend fun openOnWatch(nodeId: String) {
        // The URL can only open the launcher. Settings travel separately over the paired link.
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("${Poly.WATCH}://rgb-poly/open"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        RemoteActivityHelper(this, mainExecutor).startRemoteActivity(intent, nodeId).await()
    }

    private suspend fun exchange(edit: WatchCommand?, connected: Watch?): Watch {
        // Reuse the selected node while polling. A failed read clears it and restarts discovery.
        val previous = edit?.watch ?: connected
        val (id, name) = if (previous != null) previous.id to previous.name else {
            val nodes = Wearable.getCapabilityClient(this)
                .getCapability(Poly.CAPABILITY, CapabilityClient.FILTER_REACHABLE).await().nodes
            val node = nodes.sortedWith(compareByDescending<com.google.android.gms.wearable.Node> { it.isNearby }
                .thenBy { it.id }).firstOrNull() ?: throw LinkProblem("No linked watch in reach")
            node.id to node.displayName
        }
        val request = edit?.request() ?: Poly.readDetails()
        val bytes = Wearable.getMessageClient(this).sendRequest(id, Poly.PATH, request).await()
        if (bytes.isEmpty()) throw LinkProblem("Install or update rgb poly on the watch")
        val status = Poly.Status.decode(bytes)
        // Writes receive the compact, backwards-compatible acknowledgement. Keep the
        // last complete meter frame until the immediate follow-up read replaces it.
        val frame = edit?.watch?.status
        if (frame?.evidence != null && frame.mic == Poly.Mic.LISTENING && status.mic == frame.mic) {
            return Watch(id, name, Poly.Status(status.settings, frame.source, frame.mic,
                frame.bpm, frame.confidence, frame.evidence))
        }
        return Watch(id, name, status)
    }
}
