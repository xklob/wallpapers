package io.klob.wallpapers.watch.tesseract;

/** Bass plus lower kick harmonics for small speakers. Only filter state survives each block. */
final class BassFilter {
    private final float bassCeiling;
    private final float bassFloor;
    private final float harmonicCeiling;
    private float low, upperBass, mid;
    boolean audible;
    float level;

    BassFilter(int sampleRate) {
        bassCeiling = coefficient(210f, sampleRate);
        bassFloor = coefficient(35f, sampleRate);
        harmonicCeiling = coefficient(450f, sampleRate);
    }

    void analyze(short[] samples) {
        float bassPower = 0f, totalPower = 0f;
        for (short pcm : samples) {
            float sample = pcm / 32768f;
            upperBass += bassCeiling * (sample - upperBass);
            low += bassFloor * (sample - low);
            float band = upperBass - low;
            // A phone can reproduce a kick's punch while rolling off its fundamental.
            mid += harmonicCeiling * (sample - mid);
            float harmonics = mid - upperBass;
            bassPower += band * band + .45f * harmonics * harmonics;
            float ac = sample - low;
            totalPower += ac * ac;
        }
        level = (float) Math.sqrt(bassPower / samples.length) * 1000f;
        audible = totalPower / samples.length >= 0.002f * 0.002f;
    }

    private static float coefficient(float hertz, int sampleRate) {
        return 1f - (float) Math.exp(-2.0 * Math.PI * hertz / sampleRate);
    }
}
