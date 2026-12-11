package io.klob.wallpapers.watch.tesseract;

import io.klob.wallpapers.poly.Poly.Source;

/**
 * Fits a short grid to bass onsets. All timestamps are in monotonic milliseconds.
 * The visual beat count is continuous even when the chosen tempo or its source changes.
 */
final class BeatClock {
    static final double DEFAULT_MS = 500.0;
    static final long HOLD_MS = 30_000;
    private static final double MIN_MS = 60_000.0 / 190;
    private static final double MAX_MS = 60_000.0 / 70;
    // Require cleaner evidence to acquire a grid than to maintain an existing one.
    private static final double ACQUIRE = .82, MAINTAIN = .74;
    private static final int HISTORY = 8;
    private final long[] hits = new long[32];
    private int count;
    private long lastLock = -1;
    private long origin;
    private double position;
    private double period = DEFAULT_MS;
    private double correction;
    private double confidence;
    private boolean tracking;

    BeatClock(long start) { origin = start; }

    // Slew to the kick over the next beat instead of jumping backwards through a shape.
    private double projected(long now) {
        double beats = (now - origin) / period;
        return position + beats + correction * Math.max(0, Math.min(1, beats));
    }

    private void expire(long now) {
        if (lastLock < 0 || now - lastLock < HOLD_MS) return;
        long boundary = lastLock + HOLD_MS;
        position = projected(boundary);
        origin = boundary;
        period = DEFAULT_MS;
        correction = 0;
        lastLock = -1;
        tracking = false;
    }

    synchronized double beats(long now) {
        expire(now);
        return projected(now);
    }

    synchronized double periodMs(long now) {
        expire(now);
        return period;
    }

    synchronized Source source(long now) {
        expire(now);
        if (lastLock < 0) return Source.DEFAULT;
        return tracking && now - lastLock <= 1.65 * period ? Source.LIVE : Source.HELD;
    }

    synchronized int confidence(long now) {
        if (count < 2 || now - hits[0] > 2 * period) return -1;
        double age = (now - hits[0]) / period;
        return (int) Math.round(100 * confidence * Math.min(1, Math.max(0, 2 - age)));
    }

    synchronized void stopListening() {
        tracking = false;
        count = 0;
        confidence = 0;
    }

    synchronized void onset(long now) {
        expire(now);
        if (count > 0 && now - hits[0] > 3 * MAX_MS) stopListening();
        if (count > 0 && now - hits[0] < 150) return;
        count = Math.min(count + 1, hits.length);
        System.arraycopy(hits, 0, hits, 1, count - 1);
        hits[0] = now;

        // Each pair proposes periods including missed beats. Score accuracy, coverage and
        // extra off-grid hits separately so a stray snare cannot immediately double the BPM.
        double best = 0, candidate = period, rank = -1;
        for (int i = 1; i < count && now - hits[i] <= HISTORY * MAX_MS; i++) {
            long span = now - hits[i];
            for (int n = 1; n <= HISTORY; n++) {
                double p = span / (double) n;
                if (p < MIN_MS || p > MAX_MS) continue;
                double score = score(p);
                double preference = Math.abs(p - period) < period * .05 ? .045 : 0;
                if (score + preference > rank) {
                    rank = score + preference;
                    best = score;
                    candidate = p;
                }
            }
        }
        boolean sameTempo = source(now) == Source.LIVE && Math.abs(candidate - period) < period * .08;
        double beat = projected(now);
        // An offbeat accent can fit a second, parallel grid. Keep the established phase.
        double error = Math.rint(beat) - beat;
        if (sameTempo && Math.abs(error) > .24) return;
        confidence = best;
        if (best < (sameTempo ? MAINTAIN : ACQUIRE)) return;
        position = beat;
        origin = now;
        correction = error * (sameTempo ? .50 : 1.0);
        period = sameTempo ? period * .76 + candidate * .24 : candidate;
        lastLock = now;
        tracking = true;
    }

    private double score(double p) {
        int intervals = Math.min(HISTORY, (int) Math.floor((hits[0] - hits[count - 1]) / p + .13));
        if (intervals < 1) return 0;
        int matches = 0, seen = 0;
        double weight = 0;
        double tolerance = Math.min(65, p * .13);
        for (int i = 1; i < count; i++) {
            long age = hits[0] - hits[i];
            if (age > intervals * p + tolerance) break;
            seen++;
            double residual = Math.abs(age - Math.rint(age / p) * p);
            if (residual > tolerance) continue;
            matches++;
            weight += 1 - .35 * residual / tolerance;
        }
        if (matches == 0) return 0;
        double coverage = weight / intervals;
        double precision = matches / (double) seen;
        return Math.min(1, matches / 4.0) * (.72 * coverage + .28 * precision);
    }
}
