package io.klob.wallpapers.live

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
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

internal data class Watch(val id: String, val name: String, val status: Poly.Status)
internal data class Change(val watch: Watch, val desired: Poly.Settings)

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
                var change by remember { mutableStateOf<Change?>(null) }
                var result by remember { mutableStateOf("") }
                // Only this foreground screen polls. A write cancels the previous read, then
                // waits for a fresh watch snapshot. Never queue commands for an offline node.
                LaunchedEffect(change) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        try {
                            while (isActive) {
                                val edit = change
                                try {
                                    val reply = withTimeout(4_000) { exchange(edit) }
                                    watch = reply
                                    if (edit != null) {
                                        result = if (reply.status.settings == edit.desired) "Saved on watch"
                                        else "Watch settings changed. Review them and try again."
                                    }
                                } catch (e: Exception) {
                                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                                    watch = null
                                    message = (e as? LinkProblem)?.message ?: "Watch not reachable"
                                    if (edit != null) result = "Save unconfirmed. Check the watch."
                                }
                                if (edit != null) {
                                    change = null
                                    break
                                }
                                delay(if (watch?.status?.mic == Poly.Mic.LISTENING) 900 else 3_000)
                            }
                        } finally {
                            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                                watch = null
                                message = "Looking for a watch…"
                                if (change != null) result = "Save unconfirmed. Check the watch."
                                change = null
                            }
                        }
                    }
                }
                PolyScreen(watch, message, result, change != null, onClose = { finish() }) {
                    result = ""
                    change = it
                }
            }
        }
    }

    private class LinkProblem(message: String) : Exception(message)

    private suspend fun exchange(edit: Change?): Watch {
        val nodes = Wearable.getCapabilityClient(this)
            .getCapability(Poly.CAPABILITY, CapabilityClient.FILTER_REACHABLE).await().nodes
        val node = if (edit != null) nodes.find { it.id == edit.watch.id }
            else nodes.sortedWith(compareByDescending<com.google.android.gms.wearable.Node> { it.isNearby }
                .thenBy { it.id }).firstOrNull()
        if (node == null) throw LinkProblem("No linked watch in reach")
        val request = edit?.let { Poly.change(it.watch.status.settings, it.desired) } ?: byteArrayOf()
        val bytes = Wearable.getMessageClient(this).sendRequest(node.id, Poly.PATH, request).await()
        if (bytes.isEmpty()) throw LinkProblem("Install or update rgb poly on the watch")
        return Watch(node.id, node.displayName, Poly.Status.decode(bytes))
    }
}
