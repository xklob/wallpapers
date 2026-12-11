package io.klob.wallpapers.watch.tesseract;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.ActivityNotFoundException;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import io.klob.wallpapers.poly.Poly;
import io.klob.wallpapers.poly.Poly.*;

public final class TesseractActivity extends Activity implements SensorEventListener, TesseractView.Listener {
    private static final String PREFS = "wear_tesseract";
    private static final String KEY_MODE = "mode";
    private static final String KEY_RATE = "morph_rate";
    private static final String KEY_LISTEN = "beat_tracking";
    private static final String KEY_BASS = "bass_pulse";
    private static final String PERM_READ_HEART_RATE = "android.permission.health.READ_HEART_RATE";
    private static final int REQ_HEART_RATE = 201;
    private static final int REQ_AUDIO = 202;

    // The provider and gestures run on the main thread. A stopped app can save settings
    // without launching the activity or opening the microphone.
    private static TesseractActivity foreground;
    private final BassPulse bassPulse = new BassPulse(SystemClock.uptimeMillis());
    private MicrophoneBeatTracker micTracker;
    private TesseractView tesseractView;
    private SensorManager sensorManager;
    private Sensor heartRateSensor;
    private Settings settings;
    private boolean requesting;
    private boolean promptAudio;
    private boolean resumed;
    private boolean batteryRegistered;
    private boolean sensorRegistered;
    private boolean askedHeartRate;

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateBattery(intent);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setShowWhenLocked(true);
        setTurnScreenOn(true);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        settings = read(prefs);
        promptAudio = settings.listen && !hasAudioPermission();
        micTracker = new MicrophoneBeatTracker(this, bassPulse);
        tesseractView = new TesseractView(this, settings, bassPulse, this);
        setContentView(tesseractView);
        applyBrightness(settings.mode);
        tesseractView.showStatus();

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            heartRateSensor = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE);
        }

        hideSystemBars();
        activateNewLink(prefs);
    }

    // Sideloaded helpers initially have FLAG_STOPPED, so they may not receive Wear requests.
    // Activate only once per install. Leave a subsequent deliberate force-stop alone.
    private void activateNewLink(SharedPreferences prefs) {
        try {
            PackageManager pm = getPackageManager();
            PackageInfo link = pm.getPackageInfo(Poly.CATALOG, PackageManager.PackageInfoFlags.of(0));
            if (prefs.getLong("link_install", -1) == link.firstInstallTime) return;
            if (!pm.hasSigningCertificate(Poly.CATALOG, Poly.digest(PolyProvider.LINK_CERT),
                    PackageManager.CERT_INPUT_SHA256)) return;
            if ((link.applicationInfo.flags & ApplicationInfo.FLAG_STOPPED) != 0) {
                startActivity(new Intent().setClassName(Poly.CATALOG,
                        "io.klob.wallpapers.bridge.ActivateActivity").addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
            }
            prefs.edit().putLong("link_install", link.firstInstallTime).apply();
        } catch (PackageManager.NameNotFoundException | ActivityNotFoundException | SecurityException ignored) {
            // Standalone use needs no link.
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        foreground = this;
        hideSystemBars();
        tesseractView.setRunning(true);

        Intent sticky = registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        batteryRegistered = true;
        if (sticky != null) {
            updateBattery(sticky);
        }
        apply(read(getSharedPreferences(PREFS, MODE_PRIVATE)), promptAudio);
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (foreground == this) foreground = null;
        tesseractView.setRunning(false);
        micTracker.stop();
        if (batteryRegistered) {
            unregisterReceiver(batteryReceiver);
            batteryRegistered = false;
        }
        if (sensorRegistered && sensorManager != null) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
        }
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        requesting = false;
        if (requestCode == REQ_AUDIO && !hasAudioPermission()) {
            onStateChanged(new Settings(settings.mode, settings.rate, false, settings.bass));
            tesseractView.showHud("Mic off // Swipe up to retry");
        } else if (resumed) {
            apply(settings, false);
        }
    }

    private static Settings read(SharedPreferences prefs) {
        Mode mode = parseEnum(Mode.class, prefs.getString(KEY_MODE, null), Mode.PURE);
        Rate rate = parseEnum(Rate.class, prefs.getString(KEY_RATE, null), Rate.BEAT);
        return new Settings(mode, rate, prefs.getBoolean(KEY_LISTEN, true), prefs.getBoolean(KEY_BASS, false));
    }

    private static void save(SharedPreferences prefs, Settings next) {
        prefs.edit().putString(KEY_MODE, next.mode.name()).putString(KEY_RATE, next.rate.name())
                .putBoolean(KEY_BASS, next.bass).putBoolean(KEY_LISTEN, next.listen).remove("speed").apply();
    }

    static Status exchange(Context context, byte[] request) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, MODE_PRIVATE);
        Settings saved = read(prefs);
        Settings next = Poly.apply(request, saved);
        TesseractActivity active = foreground;
        if (!next.equals(saved)) {
            save(prefs, next);
            if (active != null) active.apply(next, next.listen && !saved.listen);
        }
        if (active == null) return new Status(next, Source.DEFAULT, Mic.IDLE, 120, -1);
        long now = SystemClock.uptimeMillis();
        BeatClock clock = active.bassPulse.clock;
        Mic mic = !next.listen ? Mic.OFF : !active.hasAudioPermission() ? Mic.PERMISSION
                : active.micTracker.failed() ? Mic.UNAVAILABLE
                : active.micTracker.recording() ? Mic.LISTENING : Mic.STARTING;
        synchronized (clock) {
            return new Status(next, clock.source(now), mic, 60_000 / clock.periodMs(now), clock.confidence(now),
                    Poly.wantsDetails(request) ? clock.evidence(now) : null);
        }
    }

    @Override public void onStateChanged(Settings next) {
        save(getSharedPreferences(PREFS, MODE_PRIVATE), next);
        apply(next, next.listen);
    }

    private void apply(Settings next, boolean allowPrompt) {
        settings = next;
        tesseractView.setSettings(next);
        applyBrightness(next.mode);
        if (!resumed) return;
        if (!next.listen) {
            micTracker.stop();
        } else if (hasAudioPermission()) {
            micTracker.start();
        } else if (allowPrompt && !requesting) {
            requesting = true;
            promptAudio = false;
            requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, REQ_AUDIO);
            return;
        }
        if (next.mode == Mode.CLOCK && !requesting) {
            ensureHeartRatePermission();
            startHeartRateSensor();
        } else if (sensorRegistered) {
            sensorManager.unregisterListener(this);
            sensorRegistered = false;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_HEART_RATE && event.values.length > 0) {
            int bpm = Math.round(event.values[0]);
            if (bpm > 0) {
                tesseractView.setHeartRate(bpm);
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void applyBrightness(Mode mode) {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.screenBrightness = (mode == Mode.DIM)
                ? 0.18f
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(params);
    }

    private void hideSystemBars() {
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            controller.hide(WindowInsets.Type.systemBars());
            controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    private String heartRatePermission() {
        return Build.VERSION.SDK_INT >= 36 ? PERM_READ_HEART_RATE : Manifest.permission.BODY_SENSORS;
    }

    private boolean hasHeartRatePermission() {
        return checkSelfPermission(PERM_READ_HEART_RATE) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.BODY_SENSORS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasAudioPermission() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void ensureHeartRatePermission() {
        if (!hasHeartRatePermission() && !askedHeartRate) {
            askedHeartRate = true;
            requesting = true;
            requestPermissions(new String[] { heartRatePermission() }, REQ_HEART_RATE);
        }
    }

    private void startHeartRateSensor() {
        if (sensorManager == null || heartRateSensor == null || sensorRegistered) return;
        if (!hasHeartRatePermission()) return;
        sensorRegistered = sensorManager.registerListener(this, heartRateSensor, SensorManager.SENSOR_DELAY_NORMAL);
    }

    private void updateBattery(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level >= 0 && scale > 0) {
            tesseractView.setBatteryPercent(Math.round(level * 100f / scale));
        }
    }

    private static <T extends Enum<T>> T parseEnum(Class<T> type, String value, T fallback) {
        if (value == null) return fallback;
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
