package io.klob.wallpapers.watch.tesseract;

/** Streaming 35–210 Hz band energy and DC-rejected full-band gate. No sample history. */
final class BassFilter {
    private final float bassCeiling;
    private final float bassFloor;
    private float low, upperBass;
    boolean audible;
    float level;

    BassFilter(int sampleRate) {
        bassCeiling = coefficient(210f, sampleRate);
        bassFloor = coefficient(35f, sampleRate);
    }

    void analyze(short[] samples) {
        float bassPower = 0f, totalPower = 0f;
        for (short pcm : samples) {
            float sample = pcm / 32768f;
            upperBass += bassCeiling * (sample - upperBass);
            low += bassFloor * (sample - low);
            float band = upperBass - low;
            bassPower += band * band;
            float ac = sample - low;
            totalPower += ac * ac;
        }
        level = (float) Math.sqrt(bassPower / samples.length) * 1000f;
        audible = totalPower / samples.length >= 0.005f * 0.005f;
    }

    private static float coefficient(float hertz, int sampleRate) {
        return 1f - (float) Math.exp(-2.0 * Math.PI * hertz / sampleRate);
    }
}
