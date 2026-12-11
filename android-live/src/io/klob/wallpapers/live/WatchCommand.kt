package io.klob.wallpapers.live

import io.klob.wallpapers.poly.Poly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

internal data class Watch(val id: String, val name: String, val status: Poly.Status)
internal data class WatchResult(val watch: Watch, val notice: WatchNotice?)

internal enum class WatchNotice(val text: String) {
    SAVED("Saved on watch"),
    CONFLICT("Watch settings changed. Review them and try again."),
    SAVE_FAILED("Save unconfirmed. Check the watch."),
    UNREACHABLE("Watch not reachable."),
    OPEN_FAILED("Couldn’t confirm launch. Update or open rgb poly on your watch."),
    SAVED_CLOSED("Settings saved. Couldn’t confirm launch. Open rgb poly on your watch.")
}

/** Snapshot the selected watch, the draft and the button's intent together at tap time. */
internal data class WatchCommand(val watch: Watch, val desired: Poly.Settings) {
    val save = desired != watch.status.settings
    val open = watch.status.mic == Poly.Mic.IDLE
    val enabled = open || save
    val label = when {
        open && save -> "APPLY & OPEN"
        open -> "OPEN ON WATCH"
        else -> "APPLY TO WATCH"
    }
    val unconfirmed = if (save) WatchNotice.SAVE_FAILED else WatchNotice.UNREACHABLE

    fun request() = if (save) Poly.change(watch.status.settings, desired) else Poly.readDetails()

    suspend fun execute(
        exchange: suspend (WatchCommand?, Watch) -> Watch,
        launch: suspend (String) -> Unit
    ): WatchResult {
        // Refresh even for open-only. Never write an old draft or launch after a rejected edit.
        val reply = withTimeout(4_000) { exchange(this@WatchCommand, watch) }
        if (reply.id != watch.id || reply.status.settings != desired) {
            return WatchResult(reply, WatchNotice.CONFLICT)
        }
        if (!open || reply.status.mic != Poly.Mic.IDLE) {
            return WatchResult(reply, if (save) WatchNotice.SAVED else null)
        }
        // RemoteActivityHelper confirms dispatch. Only the renderer can confirm foreground state.
        try {
            val active = withTimeout(9_000) {
                launch(reply.id)
                var current = reply
                while (current.status.mic == Poly.Mic.IDLE) {
                    delay(350)
                    current = exchange(null, reply)
                }
                current
            }
            return WatchResult(active, if (save) WatchNotice.SAVED else null)
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            return WatchResult(reply, if (save) WatchNotice.SAVED_CLOSED else WatchNotice.OPEN_FAILED)
        }
    }
}
