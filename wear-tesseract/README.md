# rgb poly // Wear OS

**rgb poly 1.2.0** animates six solids on the beat. It works on the watch alone. The optional [phone controls](../android-live/README.md#rgb-poly--wear-os) show the watch's readings and let you edit its settings.

| Pure | Interval feedback |
| --- | --- |
| ![rgb poly in Pure mode on a round Wear OS emulator](docs/poly.png) | ![Current interval and tempo source on a round Wear OS emulator](docs/interval.png) |

## Controls

| Gesture | Action |
| --- | --- |
| Tap | Cycle Pure, Clock and Dim. Clock adds time, heart rate and battery. Dim lowers brightness. |
| Double tap | Cycle 1, 2, 4 or 8 beats per morph, then 2×, 3× or 4× per beat. |
| Hold | Toggle bass pulse. Turning it on also enables listening. Turning it off leaves beat detection active. |
| Swipe down / up | Stop / resume the watch microphone. |
| Crown | Return to the watch face. |

Allow microphone access on the watch for live detection. The microphone runs only while rgb poly is open and listening is enabled. Audio stays in memory on the watch. Clock mode requests separate heart rate access. The phone receives neither heart rate nor audio.

## Timing

The watch analyzes 16 kHz microphone audio in 16 ms blocks. It looks for rising bass energy from 35 to 210 Hz and fits a beat grid from 70 to 190 BPM. Confidence reflects regular spacing, coverage and extra hits. It takes several consistent hits to lock. Half-time and double-time interpretations are possible.

- **Live** aligns the solid's arrival and the bass pulse peak with the same beat. Pulse adds scale, glow, hue and orbit changes without accelerating the morph timeline.
- **Held** keeps the last reliable tempo through a break, for up to 30 seconds after the last lock.
- **Default** runs at 120 BPM before a lock or after the hold expires. With the microphone off, the clock can still use a recent lock.

The default is one solid per beat. Eight beats span two measures in 4/4, counted from the app's beat grid. The detector does not identify a track's first downbeat. At 120 BPM, 4× produces a change every 125 ms. The order is Cube → Cuboctahedron → Octahedron → Icosahedron → Tetrahedron → Truncated tetrahedron → Cube. The old speed presets are retired. Updates keep the display mode and bass pulse preference.

## Install

Download the [apps release](https://github.com/xklob/wallpapers/releases/tag/apps-v1.15.0). With an already paired wireless debugging session, run the following against the **watch**. The link APK is optional for standalone use.

```sh
adb connect WATCH_IP:DEBUG_PORT
adb -s WATCH_IP:DEBUG_PORT install -r RGB-Poly-Pixel-Watch-3.apk
adb -s WATCH_IP:DEBUG_PORT install -r RGB-Poly-Link-Wear-OS.apk
```

Open **rgb poly** once on the watch to activate the link. The link has no launcher icon. Install **rgb geometry live 1.13.0** on the phone to use **Watch settings**. The existing rgb poly package ID and APK filename are unchanged.

## Build And Test

Use JDK 17, Android SDK Platform 36, Build Tools 36.0.0, Python 3 with Pillow, and zip. Set `ANDROID_SDK_ROOT` and run from the repository root.

```sh
bash wear-tesseract/build.sh android-live/res/font/space_grotesk.ttf
bash wear-tesseract/tests/run.sh
bash android-live/build.sh
```

The first command builds the standalone unsigned watch APK. The tests exercise synthetic PCM, onset jitter, missing hits, fallback, tempo changes, pulse phase, all intervals and the settings protocol. The last command builds the phone and link APKs.

The existing watch and phone apps have different package IDs and signing certificates. The [Wear Data Layer](https://developer.android.com/training/wearables/data/overview) requires matching identities. The link uses the phone identity and forwards requests to a local provider in rgb poly. Both sides check the package and public certificate digest. For a separate build, set the public certificate pins in `PolyProvider` and `PolyLinkService` for your own keys and sign the phone and link with the same key. Keep private keys outside the repository.

For the local IPC test, build `:wear-bridge:assembleProbe` with the Android Gradle wrapper. Sign the probe as the link and install it in place of the link on a disposable Wear emulator with rgb poly installed. Run `adb shell am instrument -w io.klob.wallpapers.catalog/io.klob.wallpapers.bridge.LinkTest` with the app open and again after exiting. The probe reads, changes and restores settings. Reinstall the release link afterward.
