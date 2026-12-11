#!/usr/bin/env bash
# Run after android-live/build.sh. Requires Python 3 with resvg-py.
# Set ANDROID_SERIAL to an API 34+ emulator or device and ANDROID_SDK_ROOT to its SDK.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
project=$(cd "$here/../.." && pwd)
appbuild=${BUILD_DIR:-"$project/build"}
out="$appbuild/matrix"
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Set ANDROID_SDK_ROOT}}
assets=${ART_ASSETS:-"$appbuild/catalog-assets"}
adb="$sdk/platform-tools/adb"
mkdir -p "$out"
zoom=$("$adb" -s "${ANDROID_SERIAL:?Select a test target}" shell cmd overlay lookup android android:dimen/config_wallpaperMaxScale | tr -d '\r')
"${PYTHON:-python3}" "$here/references.py" "$out/assets" "$zoom"
export ART_ASSETS MATRIX_ASSETS ANDROIDSVG_JAR
ART_ASSETS=$(realpath "$assets")
MATRIX_ASSETS=$(realpath "$out/assets")
ANDROIDSVG_JAR=$(realpath "${ANDROIDSVG_JAR:-"$appbuild/androidsvg-1.4.jar"}")
"$project/gradlew" -p "$project" :assembleMatrix "$@"
"$adb" -s "$ANDROID_SERIAL" install --no-incremental -r "$project/build/outputs/apk/matrix/rgb-geometry-live-matrix.apk"
"$adb" -s "$ANDROID_SERIAL" shell am instrument -w io.klob.wallpapers.catalog.matrix/io.klob.wallpapers.live.RenderMatrix | tee "$out/result.txt"
grep -Eq '[1-9][0-9]* compared frames, 0 failures' "$out/result.txt"
