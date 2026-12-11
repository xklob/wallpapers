# klob // wallpapers

Browse [wallpapers.klob.io](https://wallpapers.klob.io/) and download the [PNG or SVG packs](https://github.com/xklob/wallpapers/releases/tag/v1.3.0).

![wallpapers.klob.io with the pattern previews and the wallpaper picker](docs/screenshots/site.png)

Screenshot of the site on 2026-12-05. App screenshots are in the [Android](android-live/README.md) and Wear OS ([watch face](wear-watch/README.md), [live clock](wear-live/README.md), [rgb poly](wear-tesseract/README.md)) READMEs.

RGB Geometry includes a connected Bright Honeycomb, Spaced Hexagons, and Wireframe Cubes. The site previews each pattern in an expandable gallery and filters available sizes by device type, manufacturer, and model.

The flagship index covers 370 named phone and foldable models from 2020 through November 2026. Each named panel has a manufacturer source for its native pixel dimensions. Models can share artwork when their dimensions and frame treatment match. [Device support and display specifications](docs/flagship-support.md)

- `assets/` contains artwork and frame references.
- `config/` contains resolution, cutout, and launcher profiles.
- `renders/` contains the native PNG and SVG wallpapers.
- `site/` contains the static site and catalog.
- `src/` contains generation and packaging scripts.

- `android-live/` contains the Android 13+ app for live and regular wallpapers. Its offline picker includes all 603 catalog screen profiles and Mandelbrot Zoom, with adjustable zoom speed and frame-rate caps. Mandelbrot Zoom also has three texture quality modes. All four patterns support 0°–360° artwork rotation, 0.25×–4× framing zoom, and brightness, contrast, and saturation controls for live and still wallpapers.
- `wear-watch/` contains the Wear OS watch face.
- `wear-live/` contains the always-on 30 FPS Wear OS live clock companion app.
- `wear-tesseract/` contains the standalone Wear OS rave app (`rgb poly`), with beat-synchronized morphs and optional bass pulse.
- `wear-bridge/` links the watch to the phone's **Watch settings** screen. The apps share their settings protocol through `shared-poly/`.

![rgb poly on a round Wear OS emulator with interval and tempo feedback](wear-tesseract/docs/interval.png)

Download [rgb geometry live 1.13.2, rgb poly 1.2.2 and the Wear OS apps](https://github.com/xklob/wallpapers/releases/tag/apps-v1.15.2), or view build instructions for [Android Live](android-live/README.md), [Wear OS Watch Face](wear-watch/README.md), [Wear OS Always-On Live](wear-live/README.md), and [rgb poly](wear-tesseract/README.md).

## Build the site locally

```sh
python src/package_release.py
python src/build_site.py
python -m http.server --directory build/site 8000
```

Open `http://localhost:8000` to preview the site. The release workflow generates RGB PNGs from the checked-in native SVGs using Sharp, validates image dimensions, and publishes both archives.
