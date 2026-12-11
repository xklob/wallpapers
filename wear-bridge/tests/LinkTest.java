package io.klob.wallpapers.bridge;

import android.app.Instrumentation;
import android.os.Bundle;

import io.klob.wallpapers.poly.Poly;
import io.klob.wallpapers.poly.Poly.*;

/** Run on a disposable Wear emulator with the production-signed APK pair. */
public final class LinkTest extends Instrumentation {
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    private Status send(byte[] message) {
        return Status.decode(PolyLinkService.exchange(getTargetContext(), message));
    }

    @Override public void onStart() {
        Bundle out = new Bundle();
        Status before = send(new byte[0]);
        Settings saved = before.settings;
        Settings test = new Settings(saved.mode == Mode.DIM ? Mode.PURE : Mode.DIM,
                Rate.QUAD, false, !saved.bass);
        try {
            Status response = send(Poly.change(saved, test));
            if (!test.equals(response.settings) || !test.equals(send(new byte[0]).settings)) {
                throw new AssertionError("Write or readback failed");
            }
            if (response.mic != Mic.OFF && response.mic != Mic.IDLE) throw new AssertionError("Mic stayed on");
            if (!test.equals(send(Poly.change(saved, saved)).settings)) throw new AssertionError("Stale write");
        } finally {
            if (!saved.equals(send(Poly.change(test, saved)).settings)) throw new AssertionError("Restore");
        }
        out.putString("result", "Link round trip and restore passed, initial mic " + before.mic);
        finish(0, out);
    }
}
