#!/usr/bin/env bash
set -euo pipefail

project=$(cd -- "$(dirname -- "$0")" && pwd)
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
export ANDROID_HOME="${sdk:?Set ANDROID_SDK_ROOT or ANDROID_HOME}"
build=$(realpath -m -- "${BUILD_DIR:-"$project/build"}")
mkdir -p "$build"
# AndroidSVG renders only bundled artwork. Pin the dependency for repeatable builds.
svgjar="${ANDROIDSVG_JAR:-$build/androidsvg-1.4.jar}"
if [[ ! -f "$svgjar" && -z ${ANDROIDSVG_JAR:-} ]]; then
    curl --fail --silent --show-error --location --retry 3 \
        https://repo.maven.apache.org/maven2/com/caverock/androidsvg/1.4/androidsvg-1.4.jar \
        -o "$svgjar.tmp"
    mv "$svgjar.tmp" "$svgjar"
fi
printf '%s  %s\n' 729c67ef475f19f112d01e4fc8e55b1f23841912f8e5090db27992801a04f79d "$svgjar" | sha256sum --check --status
assets=${ART_ASSETS:-"$build/catalog-assets"}

if [[ -z ${ART_ASSETS:-} ]]; then
    staging=$(mktemp -d "$build/catalog-assets.XXXXXX")
    trap 'rm -rf -- "$staging"' EXIT
    python3 "$project/prepare_art.py" \
        "$project/../renders/svg" "$project/../config/camera_profiles_additions.json" "$staging"
    rm -rf -- "$assets"
    mv -- "$staging" "$assets"
fi

export ANDROIDSVG_JAR ART_ASSETS
ANDROIDSVG_JAR=$(realpath "$svgjar")
ART_ASSETS=$(realpath "$assets")
"$project/gradlew" -p "$project" :assembleRelease :wear-bridge:assembleRelease "$@"
cp "$project/build/outputs/apk/release/rgb-geometry-live-release-unsigned.apk" "$build/rgb-geometry-live-aligned.apk"
cp "$project/../wear-bridge/build/outputs/apk/release/wear-bridge-release-unsigned.apk" "$build/rgb-poly-link-aligned.apk"
echo "Built $build/rgb-geometry-live-aligned.apk and $build/rgb-poly-link-aligned.apk"
