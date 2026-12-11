package io.klob.wallpapers.bridge;

import android.app.Activity;
import android.os.Bundle;

/** Let opening rgb poly activate a just-installed, launcherless link for Play services. */
public final class ActivateActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        finish();
    }
}
