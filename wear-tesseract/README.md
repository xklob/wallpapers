# rgb poly // Wear OS

**rgb poly 1.2.2** animates six solids on the beat. It works on the watch alone. The optional [phone controls](../android-live/README.md#rgb-poly--wear-os) can open rgb poly, change its settings and show live beat readings.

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

The watch analyzes 16 kHz microphone audio in 16 ms blocks. It listens for kicks in the 35 to 210 Hz bass band and gives some weight to harmonics up to 450 Hz to pick up smaller speakers. The detector fits a beat grid from 70 to 190 BPM. Confidence measures timing, missing beats and extra hits. Half-time and double-time interpretations are possible.

| Meter | Minimum confidence | Timing requirement |
| --- | --- | --- |
| Lock | 55% | Four matching hits after the watch finds a candidate. |
| Keep | 48% | A hit fits the current tempo and phase. One missed kick is fine at dance tempos. |
| Switch | 65% | A different tempo needs 8 to 11 matching hits. Longer runs require more evidence. |

The watch smooths small changes by giving an established beat period up to 20 times the weight of a new measurement. It corrects phase separately, so the animation can stay aligned while the tempo remains steady. A two-second fill cannot supply enough hits to replace the tempo.

The [phone meter](../android-live/README.md#rgb-poly--wear-os) shows which BPM drives the shapes, the candidate tempo, the current threshold and the number of matching hits. The last reliable BPM stays visible for the session after fallback.

- **Live** aligns the solid's arrival and the bass pulse peak with the same beat. Pulse adds scale, glow, hue and orbit changes without accelerating the morph timeline.
- **Held** keeps the last reliable tempo through a break, for up to 30 seconds after the last lock.
- **Default** runs at 120 BPM before a lock or after the hold expires. With the microphone off, the clock can still use a recent lock.

The default is one solid per beat. Eight beats span two measures in 4/4, counted from the app's beat grid. The detector does not identify a track's first downbeat. At 120 BPM, 4× produces a change every 125 ms. The order is Cube → Cuboctahedron → Octahedron → Icosahedron → Tetrahedron → Truncated tetrahedron → Cube. The old speed presets are retired. Updates keep the display mode and bass pulse preference.

## Install

Download the [apps release](https://github.com/xklob/wallpapers/releases/tag/apps-v1.15.2). With an already paired wireless debugging session, run the following against the **watch**. The link APK is optional for standalone use.

```sh
adb connect WATCH_IP:DEBUG_PORT
adb -s WATCH_IP:DEBUG_PORT install -r RGB-Poly-Pixel-Watch-3.apk
adb -s WATCH_IP:DEBUG_PORT install -r RGB-Poly-Link-Wear-OS.apk
```

Open **rgb poly** once on the watch to activate the link. The link has no launcher icon. Install **rgb geometry live 1.13.2** on the phone to use **Watch settings**. Use **Open on watch** to launch rgb poly with its saved settings or **Apply & open** to save changes first. The phone checks the settings on the paired watch before opening the app. The launch link carries no settings or audio. The existing rgb poly package ID and APK filename are unchanged.

## Build And Test

Use JDK 17, Android SDK Platform 36, Build Tools 36.0.0, Python 3 with Pillow, and zip. Set `ANDROID_SDK_ROOT` and run from the repository root.

```sh
bash wear-tesseract/build.sh android-live/res/font/space_grotesk.ttf
bash wear-tesseract/tests/run.sh
bash android-live/build.sh
```

The first command builds the standalone unsigned watch APK. Tests cover synthetic phone-speaker audio from 142 to 180 BPM, quiet and missing kicks, offbeats, noise, two-second fills, sustained changes, fallback, pulse phase, every interval and both versions of the status reply. The last command builds the phone and link APKs.

The existing watch and phone apps have different package IDs and signing certificates. The [Wear Data Layer](https://developer.android.com/training/wearables/data/overview) requires matching identities. The link uses the phone identity and forwards requests to a local provider in rgb poly. Both sides check the package and public certificate digest. For a separate build, set the public certificate pins in `PolyProvider` and `PolyLinkService` for your own keys and sign the phone and link with the same key. Keep private keys outside the repository.

For the local IPC test, build `:wear-bridge:assembleProbe` with the Android Gradle wrapper. Sign the probe as the link and install it in place of the link on a disposable Wear emulator with rgb poly installed. Run `adb shell am instrument -w io.klob.wallpapers.catalog/io.klob.wallpapers.bridge.LinkTest` with the app open and again after exiting. The probe reads, changes and restores settings. Reinstall the release link afterward.
