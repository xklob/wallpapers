package io.klob.wallpapers.watch.tesseract;

import io.klob.wallpapers.poly.Poly;
import io.klob.wallpapers.poly.Poly.*;
import java.util.Random;

public final class BeatClockTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    // 16 kHz PCM with a decaying kick, an offbeat hi-hat, crowd noise and one missing kick.
    private static void music(int tempo) {
        BassFilter filter = new BassFilter(16000);
        BassPulse pulse = new BassPulse(0);
        Random random = new Random(tempo);
        short[] block = new short[256];
        double period = 60.0 / tempo;
        for (int frame = 0; frame < 1000; frame++) {
            for (int i = 0; i < block.length; i++) {
                double t = (frame * block.length + i) / 16000.0;
                double age = t % period;
                double kick = (int) (t / period) == 12 ? 0
                        : .6 * Math.exp(-22 * age) * Math.sin(2 * Math.PI * 64 * age);
                double hat = age > .5 * period && age < .5 * period + .04 ? .16 : 0;
                block[i] = (short) (32767 * (kick + (random.nextDouble() - .5) * (.07 + hat)));
            }
            filter.analyze(block);
            pulse.analyzeLevels(filter.audible, filter.level, (frame + 1L) * 16);
        }
        BeatClock clock = pulse.clock;
        double bpm = 60_000 / clock.periodMs(16000);
        check(clock.source(16000) == Source.LIVE && Math.abs(bpm - tempo) < 1.5,
                "PCM tempo " + tempo + " got " + bpm);
        double beats = clock.beats(16000);
        double drift = beats - 16 / period;
        check(Math.abs(drift - Math.rint(drift)) < .10, "PCM phase " + drift);
    }

    private static void acquisitionAndHold() {
        // About 156 BPM with every third kick missing. All four confirmations
        // here are below the original lock threshold.
        BeatClock clock = new BeatClock(0);
        Evidence initial = clock.evidence(0);
        check(initial.target == Target.LOCK && initial.threshold == 55 && initial.required == 4
                && initial.hits == 0 && initial.lastBpm == 0 && initial.candidateBpm == 0, "initial meter");
        for (int n = 0; n <= 9; ++n) {
            if (n % 3 == 2) continue;
            long t = n * 384L;
            clock.onset(t);
            Evidence progress = clock.evidence(t);
            if (n < 9) check(clock.source(t) == Source.DEFAULT && progress.lastBpm == 0, "false lock");
            if (n == 4 || n == 6 || n == 7) {
                check(progress.hits == (n == 4 ? 1 : n - 4) && progress.required == 4
                        && progress.threshold == 55 && clock.confidence(t) >= progress.threshold
                        && clock.confidence(t) < 82 && progress.candidateBpm == 156.25, "initial progress");
            }
        }
        long t = 9 * 384L;
        Evidence live = clock.evidence(t);
        check(live.target == Target.KEEP && live.threshold == 48 && live.required == 0
                && live.lastBpm == 156.25 && clock.source(t + 768) == Source.LIVE, "keep through a miss");
        Evidence held = clock.evidence(t + 1000);
        check(clock.source(t + 1000) == Source.HELD && clock.confidence(t + 1000) == -1
                && held.holdSeconds == 29 && held.lastBpm == 156.25 && held.hits == 0
                && held.candidateBpm == 0, "held versus fresh");
        Evidence silent = clock.evidence(t + BeatClock.HOLD_MS);
        check(silent.holdSeconds == 0 && silent.lastBpm == 156.25 && silent.candidateBpm == 0
                && clock.periodMs(t + BeatClock.HOLD_MS) == 500, "remember last lock on fallback");
    }

    private static BeatClock steady(int hits) {
        BeatClock clock = new BeatClock(0);
        for (int i = 0; i < hits; ++i) clock.onset(i * 400L);
        return clock;
    }

    private static void tempoChanges() {
        BeatClock recent = steady(8), established = steady(48);
        for (int i = 1; i <= 10; i++) {
            recent.onset(7 * 400L + i * 390L);
            established.onset(47 * 400L + i * 390L);
        }
        check(recent.periodMs(6700) < established.periodMs(22700)
                && established.periodMs(22700) > 395, "long-held tempo carries more weight");

        BeatClock clock = steady(48);
        long start = 47 * 400L;
        boolean switching = false;
        for (int i = 1; i <= 24; ++i) {
            long now = start + i * 320L;
            clock.onset(now);
            Evidence e = clock.evidence(now);
            if (now - start <= 2000) {
                check(Math.abs(e.lastBpm - 150) < 1.5, "two-second buildup dislodged the lock");
            }
            if (e.target == Target.SWITCH && e.hits > 0) {
                check(e.threshold == 65 && e.required == 11 && e.hits < e.required
                        && Math.abs(e.lastBpm - 150) < 1.5 && Math.abs(e.candidateBpm - 187.5) < 4,
                        "incorrect switching progress");
                switching = true;
            }
        }
        check(switching && Math.abs(clock.periodMs(start + 24 * 320L) - 320) < 2, "sustained switch");

        // The original grid returns after a short fill. Even pending confirmations
        // must not leak into the next candidate or displace the stable tempo.
        clock = steady(48);
        for (int i = 1; i <= 6; i++) clock.onset(start + i * 320L);
        for (int i = 6; i <= 25; i++) {
            long t = start + i * 400L;
            clock.onset(t);
            check(Math.abs(clock.evidence(t).lastBpm - 150) < 1.5, "fill caused a delayed switch");
        }
        check(clock.source(start + 25 * 400L) == Source.LIVE, "return to original grid");
    }

    private static void detailedStatus() {
        Settings saved = new Settings(Mode.DIM, Rate.TRIPLE, true, true);
        check(Poly.wantsDetails(Poly.readDetails()) && !Poly.wantsDetails(new byte[0])
                && Poly.apply(Poly.readDetails(), saved).equals(saved), "read must not change settings");
        Settings zero = new Settings(Mode.PURE, Rate.BEAT, false, false);
        check(Poly.apply(Poly.readDetails(), zero).equals(zero), "zero settings must survive read");
        byte[] legacy = new Status(saved, Source.HELD, Mic.LISTENING, 155, 72).encode();
        check(legacy.length == 8 && Status.decode(legacy).evidence == null, "legacy reply");
        byte[] wire = new Status(saved, Source.HELD, Mic.LISTENING, 155, 72,
                new Evidence(Target.SWITCH, 65, 4, 11, 24, 168.3, 155)).encode();
        Status reply = Status.decode(wire);
        Evidence e = reply.evidence;
        check(wire.length == 17 && reply.settings.equals(saved) && reply.bpm == 155
                && e.target == Target.SWITCH && e.threshold == 65 && e.hits == 4 && e.required == 11
                && e.holdSeconds == 24 && e.candidateBpm == 168.3 && e.lastBpm == 155, "detailed reply");
        for (int index : new int[]{8, 9, 10, 11, 12, 13, 15}) {
            byte[] bad = wire.clone();
            bad[index] = -1;
            try {
                Status.decode(bad);
                throw new AssertionError("malformed reading accepted");
            } catch (IllegalArgumentException expected) { }
        }
    }

    public static void main(String[] args) {
        acquisitionAndHold();
        tempoChanges();
        detailedStatus();
        PhoneSpeakerTest.run();
        for (int tempo : new int[]{90, 120, 128, 135, 140, 160, 174}) music(tempo);
        for (int tempo : new int[]{80, 96, 110, 120, 128, 137, 150, 174, 185}) {
            BeatClock clock = new BeatClock(0);
            double step = 60_000.0 / tempo;
            double previous = 0;
            long last = 0;
            for (int n = 0; n < 48; n++) {
                long now = Math.round((241 + n * step) / 16) * 16;
                if (n != 12 && n != 19) clock.onset(now);
                double beat = clock.beats(now);
                if (n > 7) {
                    check(Math.abs(beat - previous - 1) < .10, tempo + " count " + n + ": " + beat);
                    check(Math.abs(beat - Math.rint(beat)) < .11, tempo + " phase " + n + ": " + beat);
                }
                previous = beat;
                last = now;
                if (n == 17 || n == 33) clock.onset(now + Math.round(step * .55));
            }
            check(clock.source(last) == Source.LIVE, "not live at " + tempo);
            check(clock.confidence(last) > 80, "low confidence");
            check(Math.abs(clock.periodMs(last) - step) < 4, "tempo " + tempo);
            check(clock.source(last + 1600) == Source.HELD, "hold");
            check(clock.confidence(last + 2000) == -1, "stale confidence");
            double before = clock.beats(last + BeatClock.HOLD_MS - 1);
            check(clock.source(last + BeatClock.HOLD_MS) == Source.DEFAULT, "expiry");
            check(clock.periodMs(last + BeatClock.HOLD_MS) == 500, "default");
            check(Math.abs(clock.beats(last + BeatClock.HOLD_MS) - before) < .004, "jump");
        }
        BeatClock clock = new BeatClock(0);
        check(clock.source(0) == Source.DEFAULT && clock.beats(500) == 1.0, "startup");
        for (int i = 0; i < 3; ++i) clock.onset(i * 480);
        check(clock.source(960) == Source.DEFAULT, "premature lock");
        for (int i = 3; i < 24; ++i) clock.onset(i * 480);
        for (int i = 1; i <= 20; ++i) clock.onset(11040 + i * 375);
        check(Math.abs(clock.periodMs(18540) - 375) < 2, "tempo switch");
        clock.stopListening();
        check(clock.source(18540) == Source.HELD && clock.confidence(18540) == -1, "pause");

        BassPulse pulse = new BassPulse(0);
        for (int t = 0; t < 10000; t += 16) {
            int age = t % 480;
            pulse.analyzeLevels(true, age < 80 ? 80f : 6f, t);
            if (t >= 3000 && age == 0) check(pulse.pulse(t) > .98, "pulse out of phase");
        }
        check(pulse.clock.source(9999) == Source.LIVE, "bass input lock");
        pulse.reset();
        check(pulse.pulse(10000) == 0, "phantom pulse");

        BeatClock random = new BeatClock(0);
        Random r = new Random(12);
        long t = 0;
        int locks = 0;
        for (int i = 0; i < 1000; ++i) {
            t += 166 + r.nextInt(680);
            random.onset(t);
            if (random.source(t) == Source.LIVE) locks++;
        }
        check(locks < 10, "random locks " + locks);

        PolyModel model = new PolyModel();
        PolyModel.FrameState frame = new PolyModel.FrameState();
        for (Rate rate : Rate.values()) {
            double ms = rate.beats * 500;
            model.sample(0, ms, frame);
            PolyModel.Mesh first = frame.mesh;
            for (int stage = 1; stage <= 6; ++stage) {
                model.sample(stage * rate.beats / rate.beats, ms, frame);
                check(frame.scale == 1f && (frame.mesh == first) == (stage == 6), "stage boundary");
            }
        }
        Settings saved = new Settings(Mode.PURE, Rate.BEAT, false, false);
        for (Mode mode : Mode.values()) for (Rate rate : Rate.values()) {
            Settings next = new Settings(mode, rate, true, true);
            byte[] edit = Poly.change(saved, next);
            check(Poly.apply(edit, saved).equals(next), "edit");
            Settings newer = new Settings(mode, rate, true, false);
            check(Poly.apply(edit, newer).equals(newer), "stale edit");
            Status status = Status.decode(new Status(next, Source.LIVE, Mic.LISTENING, 127.8, 86).encode());
            check(status.settings.equals(next) && status.source == Source.LIVE && status.bpm == 127.8
                    && status.mic == Mic.LISTENING && status.confidence == 86, "status");
        }
        for (byte[] bad : new byte[][]{{1}, {0,0,0,-1,0,0}, {0,0,0,0,0,4}}) {
            try {
                Poly.apply(bad, saved);
                throw new AssertionError("invalid command accepted");
            } catch (IllegalArgumentException expected) { }
        }
        System.out.println("Beat clock, pulse, morph and watch protocol checks passed");
    }
}
