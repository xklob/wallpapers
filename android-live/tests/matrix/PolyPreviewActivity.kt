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

/** Emulator fixture in the matrix APK only. Uses the real editor and wire format. */
class PolyPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = Source.valueOf(intent.getStringExtra("source") ?: "LIVE")
        val initial = Poly.Settings(Mode.PURE, Rate.BEAT, true, true)
        val font = FontFamily(Font(R.font.space_grotesk), Font(R.font.space_grotesk_semibold, FontWeight.SemiBold))
        setContent {
            KlobTheme(fontFamily = font) {
                var config by remember { mutableStateOf(initial) }
                var result by remember { mutableStateOf("") }
                val live = config.listen && source == Source.LIVE
                val status = Status(config, if (live) source else Source.HELD,
                    if (config.listen) Mic.LISTENING else Mic.OFF, 128.0, if (live) 93 else -1)
                PolyScreen(Watch("fixture", "Wear OS emulator", Status.decode(status.encode())),
                    "", result, false, { finish() }) { change ->
                    config = Poly.apply(Poly.change(change.watch.status.settings, change.desired), config)
                    result = "Saved on watch"
                }
            }
        }
    }
}
