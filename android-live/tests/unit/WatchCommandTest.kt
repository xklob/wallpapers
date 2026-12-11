package io.klob.wallpapers.live

import io.klob.wallpapers.poly.Poly
import io.klob.wallpapers.poly.Poly.*
import io.klob.wallpapers.poly.Poly.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WatchCommandTest {
    private val original = Settings(Mode.PURE, Rate.BEAT, true, true)
    private val edited = Settings(Mode.PURE, Rate.TWO, true, true)
    private fun watch(settings: Settings = original, mic: Mic = Mic.IDLE) =
        Watch("selected", "Watch", Status(settings, Source.DEFAULT, mic, 120.0, -1))

    @Test fun openOnlyReadsTheSelectedWatch() = runBlocking {
        val action = WatchCommand(watch(), original)
        assertTrue(action.enabled)
        assertEquals("OPEN ON WATCH", action.label)
        assertTrue(Poly.wantsDetails(action.request()))
        val events = mutableListOf<String>()
        val outcome = action.execute({ edit, node ->
            assertEquals("selected", node.id)
            if (edit == null) {
                events.add("confirm")
                watch(mic = Mic.OFF)
            } else {
                events.add("read")
                watch()
            }
        }, { events.add("open $it") })
        assertEquals(listOf("read", "open selected", "confirm"), events)
        assertEquals(Mic.OFF, outcome.watch.status.mic)
        assertNull(outcome.notice)
    }

    @Test fun appliesBeforeOpeningAndWaitsForForeground() = runBlocking {
        val action = WatchCommand(watch(), edited)
        assertEquals("APPLY & OPEN", action.label)
        var saved = original
        var polls = 0
        var launches = 0
        val outcome = action.execute({ edit, _ ->
            if (edit != null) saved = Poly.apply(edit.request(), saved) else polls++
            watch(saved, if (polls == 2) Mic.LISTENING else Mic.IDLE)
        }, {
            assertEquals(edited, saved)
            launches++
        })
        assertEquals(1, launches)
        assertEquals(Mic.LISTENING, outcome.watch.status.mic)
        assertEquals(WatchNotice.SAVED, outcome.notice)
    }

    @Test fun changesOnTheWatchPreventLaunch() = runBlocking {
        val changed = Settings(Mode.DIM, Rate.BEAT, true, true)
        for (desired in listOf(original, edited)) {
            val action = WatchCommand(watch(), desired)
            val outcome = action.execute({ _, _ -> watch(Poly.apply(action.request(), changed)) },
                { fail("Conflicting edit launched the watch") })
            assertEquals(changed, outcome.watch.status.settings)
            assertEquals(WatchNotice.CONFLICT, outcome.notice)
        }
    }

    @Test fun activeAppOnlySavesAndNeverRelaunches() = runBlocking {
        val live = watch(mic = Mic.LISTENING)
        assertFalse(WatchCommand(live, original).enabled)
        for (initial in listOf(live, watch())) {
            val action = WatchCommand(initial, edited)
            if (initial == live) assertEquals("APPLY TO WATCH", action.label)
            val outcome = action.execute({ _, _ -> watch(edited, Mic.LISTENING) },
                { fail("Already active") })
            assertEquals(WatchNotice.SAVED, outcome.notice)
        }
    }

    @Test fun failedOpenPreservesTheAcknowledgedSettings() = runBlocking {
        val outcome = WatchCommand(watch(), edited).execute({ _, _ -> watch(edited) },
            { throw IllegalStateException("No handler") })
        assertEquals(WatchNotice.SAVED_CLOSED, outcome.notice)
        assertEquals("OPEN ON WATCH", WatchCommand(outcome.watch, edited).label)
    }

    @Test(expected = CancellationException::class)
    fun leavingTheScreenCancelsTheLaunch() {
        runBlocking {
            WatchCommand(watch(), original).execute({ _, _ -> watch() }, { throw CancellationException() })
        }
    }
}
