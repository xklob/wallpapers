package io.klob.wallpapers.watch.tesseract;

import io.klob.wallpapers.poly.Poly.Source;
import io.klob.wallpapers.poly.Poly.Target;
import java.util.Random;

/** Synthetic 16 kHz microphone input with no deep kick fundamental. */
final class PhoneSpeakerTest {
    private enum Mix { CLEAN, MISSING, QUIET, OFFBEAT }

    static void run() {
        for (int bpm : new int[]{142, 150, 155, 162, 170, 180}) {
            for (Mix mix : Mix.values()) music(bpm, mix);
        }
        noise();
    }

    private static void music(int bpm, Mix mix) {
        BassFilter filter = new BassFilter(16000);
        BassPulse pulse = new BassPulse(0);
        Random random = new Random(9L * bpm + 3);
        short[] block = new short[256];
        double period = 60.0 / bpm;
        double gain = mix == Mix.QUIET ? .009 : mix == Mix.OFFBEAT ? .045 : .11;
        int correct = 0, wrong = 0;
        for (int frame = 0; frame < 1125; frame++) {
            for (int i = 0; i < block.length; i++) {
                double t = (frame * block.length + i) / 16000.0;
                double age = t % period;
                double half = age % (period / 2);
                double attack = 200 * age + 2 * (1 - Math.exp(-60 * age));
                double kick = Math.exp(-21 * age) * (.55 * Math.sin(2 * Math.PI * attack)
                        + .45 * Math.sin(2 * Math.PI * 320 * age));
                if (mix != Mix.CLEAN && (int) (t / period) % 6 == 3) kick *= .05;
                double bass = .30 * Math.sin(2 * Math.PI * 147 * t) + .12 * Math.sin(2 * Math.PI * 190 * t);
                double hat = Math.exp(-65 * half) * (random.nextDouble() - .5);
                double bed = (random.nextDouble() - .5) * .6 + .20 * Math.sin(2 * Math.PI * 850 * t);
                double off = age > period / 2 ? Math.exp(-28 * half) * Math.sin(2 * Math.PI * 270 * age) : 0;
                double signal = kick + (mix == Mix.OFFBEAT ? .9 : .22) * off
                        + bass * (mix == Mix.CLEAN ? .3 : .80) + .60 * hat + .50 * bed;
                block[i] = (short) Math.round(Math.tanh(signal * 1.8) * gain * 32767);
            }
            filter.analyze(block);
            long now = (frame + 1) * 16L + (mix == Mix.CLEAN ? 0 : random.nextInt(7));
            pulse.analyzeLevels(filter.audible, filter.level, now);
            // Measure all frames after 4.8 seconds, including dropouts and reacquisition.
            if (frame < 300 || pulse.clock.source(now) != Source.LIVE) continue;
            if (pulse.clock.evidence(now).target != Target.KEEP) {
                throw new AssertionError("Offbeat changed the active meter at " + bpm + " BPM");
            }
            if (Math.abs(60_000 / pulse.clock.periodMs(now) - bpm) < 3) correct++;
            else wrong++;
        }
        if (correct < .80 * 825 || wrong > 0) {
            throw new AssertionError(mix + " " + bpm + " BPM. Correct " + correct + "/825, wrong " + wrong);
        }
    }

    private static void noise() {
        BassFilter filter = new BassFilter(16000);
        BassPulse pulse = new BassPulse(0);
        Random random = new Random(1234);
        short[] block = new short[256];
        for (int frame = 0; frame < 2000; ++frame) {
            for (int i = 0; i < block.length; ++i) block[i] = (short) (random.nextInt(4096) - 2048);
            filter.analyze(block);
            pulse.analyzeLevels(filter.audible, filter.level, frame * 16L);
        }
        if (pulse.clock.evidence(32000).lastBpm != 0) throw new AssertionError("Noise caused a lock");
    }
}
