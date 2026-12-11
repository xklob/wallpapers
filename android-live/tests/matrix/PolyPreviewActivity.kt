package io.klob.wallpapers.live

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.klob.design.KlobTheme
import io.klob.wallpapers.poly.Poly
import io.klob.wallpapers.poly.Poly.*
import io.klob.wallpapers.poly.Poly.Target

/** Emulator fixture in the matrix APK only. Uses the real editor and wire format. */
class PolyPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = Source.valueOf(intent.getStringExtra("source") ?: "LIVE")
        val silent = intent.getBooleanExtra("silent", false)
        val confidence = intent.getIntExtra("confidence", 58)
        val initial = Poly.Settings(Mode.PURE, Rate.BEAT, true, true)
        val font = FontFamily(Font(R.font.space_grotesk), Font(R.font.space_grotesk_semibold, FontWeight.SemiBold))
        setContent {
            KlobTheme(fontFamily = font) {
                var config by remember { mutableStateOf(initial) }
                var closed by remember { mutableStateOf(intent.getBooleanExtra("closed", false)) }
                var result by remember { mutableStateOf<WatchNotice?>(null) }
                val status = when {
                    closed -> Status(config, Source.DEFAULT, Mic.IDLE, 120.0, -1)
                    !config.listen -> Status(config, Source.HELD, Mic.OFF, 155.0, -1,
                        Evidence(Target.LOCK, 55, 0, 4, 24, 0.0, 155.0))
                    silent -> Status(config, Source.DEFAULT, Mic.LISTENING, 120.0, -1,
                        Evidence(Target.LOCK, 55, 0, 4, 0, 0.0, 155.0))
                    source == Source.LIVE -> Status(config, source, Mic.LISTENING, 155.0, 88,
                        Evidence(Target.KEEP, 48, 0, 0, 0, 155.2, 155.0))
                    source == Source.HELD -> Status(config, source, Mic.LISTENING, 155.0, 72,
                        Evidence(Target.SWITCH, 65, 4, 11, 24, 168.0, 155.0))
                    else -> Status(config, source, Mic.LISTENING, 120.0, confidence,
                        Evidence(Target.LOCK, 55, if (confidence >= 55) 2 else 0, 4, 0, 155.0, 0.0))
                }
                PolyScreen(Watch("fixture", "Wear OS emulator", Status.decode(status.encode())),
                    "", result, null, { finish() }) { change ->
                    config = Poly.apply(change.request(), config)
                    if (change.open && config == change.desired) closed = false
                    result = if (change.save) WatchNotice.SAVED else null
                }
            }
        }
    }
}
