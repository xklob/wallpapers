#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac --release 11 -d "$out" shared-poly/src/io/klob/wallpapers/poly/Poly.java \
    wear-tesseract/src/io/klob/wallpapers/watch/tesseract/{BeatClock,BassPulse,BassFilter,PolyModel}.java \
    wear-tesseract/tests/{BeatClockTest,PhoneSpeakerTest}.java
java -cp "$out" io.klob.wallpapers.watch.tesseract.BeatClockTest
