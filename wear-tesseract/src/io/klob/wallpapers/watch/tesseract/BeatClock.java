package io.klob.wallpapers.watch.tesseract;

import io.klob.wallpapers.poly.Poly.Evidence;
import io.klob.wallpapers.poly.Poly.Source;
import io.klob.wallpapers.poly.Poly.Target;

/**
 * Fits a short grid to bass onsets. All timestamps are in monotonic milliseconds.
 * The visual beat count is continuous even when the chosen tempo or its source changes.
 */
final class BeatClock {
    static final double DEFAULT_MS = 500.0;
    static final long HOLD_MS = 30_000;
    private static final double MIN_MS = 60_000.0 / 190;
    private static final double MAX_MS = 60_000.0 / 70;
    // Compare the same integer percentages that the watch sends to the phone.
    private static final int ACQUIRE = 55, MAINTAIN = 48, SWITCH = 65;
    private static final double NEAR = .045;
    private static final int HISTORY = 8;
    private final long[] hits = new long[32];
    private int count;
    private long lastLock = -1;
    private long origin;
    private double position;
    private double period = DEFAULT_MS;
    private double correction;
    private boolean tracking;
    private int stableHits;
    private double lastReliable;
    private int confidence = -1;
    private long scoredAt = -1;
    private double candidate;
    private int confirmations;
    private long confirmedAt = -1;
    private double confirmedPeriod;
    private Target target = Target.LOCK;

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
        stableHits = 0;
        stopListening();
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
        return tracking && now - lastLock <= Math.min(1500, 2.15 * period) ? Source.LIVE : Source.HELD;
    }

    private static int threshold(Target target) {
        if (target == Target.KEEP) return MAINTAIN;
        return target == Target.SWITCH ? SWITCH : ACQUIRE;
    }

    private int required(Target target) {
        if (target == Target.KEEP) return 0;
        // Even at 190 BPM eight distinct on-grid hits span more than two seconds.
        return target == Target.SWITCH ? 8 + Math.min(3, stableHits / 8) : 4;
    }

    synchronized int confidence(long now) {
        if (scoredAt < 0 || now - scoredAt > 2.4 * candidate) return -1;
        if (target == Target.KEEP && source(now) != Source.LIVE) return -1;
        return confidence;
    }

    synchronized Evidence evidence(long now) {
        Source source = source(now);
        boolean fresh = confidence(now) >= 0;
        Target goal = fresh ? target : source == Source.LIVE ? Target.KEEP : Target.LOCK;
        int hold = source == Source.HELD ? (int) ((lastLock + HOLD_MS - now + 999) / 1000) : 0;
        // One interval by itself can score at most 25%. Wait for more evidence
        // before naming a candidate and show the running estimate during confirmation.
        double proposed = confirmations > 0 ? confirmedPeriod : candidate;
        return new Evidence(goal, threshold(goal), fresh ? confirmations : 0, required(goal), hold,
                fresh && confidence > 25 ? 60_000 / proposed : 0, lastReliable);
    }

    synchronized void stopListening() {
        tracking = false;
        count = 0;
        confidence = -1;
        scoredAt = -1;
        confirmations = 0;
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < b * NEAR;
    }

    synchronized void onset(long now) {
        expire(now);
        if (count > 0 && now - hits[0] > 3 * MAX_MS) stopListening();
        if (count > 0 && now - hits[0] < 130) return;
        count = Math.min(count + 1, hits.length);
        System.arraycopy(hits, 0, hits, 1, count - 1);
        hits[0] = now;

        // Each pair proposes periods including missed beats. Score accuracy, coverage and
        // extra off-grid hits separately so a stray snare cannot immediately double the BPM.
        if (confirmations > 0 && now - confirmedAt > 2.4 * confirmedPeriod) confirmations = 0;
        double best = 0, proposal = period, rank = -1;
        for (int i = 1; i < count && now - hits[i] <= HISTORY * MAX_MS; i++) {
            long span = now - hits[i];
            for (int n = 1; n <= HISTORY; n++) {
                double p = span / (double) n;
                if (p < MIN_MS || p > MAX_MS) continue;
                double score = score(p);
                // Missing an occasional kick can make the half-time grid look cleaner.
                // Prefer the faster grid only when the intervening kicks support it.
                double preference = p >= 2 * MIN_MS && score(p / 2) >= .69 ? -.16 : 0;
                if (lastLock >= 0 && near(p, period)) preference += .08;
                if (confirmations > 0 && near(p, confirmedPeriod)) preference += .05;
                if (score + preference > rank) {
                    rank = score + preference;
                    best = score;
                    proposal = p;
                }
            }
        }
        if (rank < 0) return;
        boolean familiar = lastLock >= 0 && near(proposal, period);
        double beat = projected(now);
        double error = Math.rint(beat) - beat;
        boolean locked = source(now) == Source.LIVE;
        // Ignore offbeat alternatives while the current grid is still live. Otherwise
        // a syncopated accent can flip the meter from Keep to Switch on every beat.
        if (locked && (!familiar || Math.abs(error) > .24)) return;

        Target goal = Target.LOCK;
        if (lastLock >= 0 && !familiar) goal = Target.SWITCH;
        else if (locked) goal = Target.KEEP;
        int quality = (int) Math.round(100 * best);
        if (confirmations > 0) {
            long gap = now - confirmedAt;
            double intervals = Math.rint(gap / confirmedPeriod);
            // Allow a missed kick and up to two capture blocks of jitter. A hi-hat
            // between kicks is neither a confirmation nor a vote to reset.
            if (intervals < 1 || Math.abs(gap - intervals * confirmedPeriod)
                    > Math.min(32, .09 * confirmedPeriod)) return;
            if (Math.abs(proposal - confirmedPeriod) > .025 * confirmedPeriod || goal != target) confirmations = 0;
        }
        candidate = proposal;
        scoredAt = now;
        target = goal;
        confidence = quality;
        if (quality < threshold(goal)) {
            confirmations = 0;
            return;
        }
        if (goal != Target.KEEP) {
            confirmedPeriod = (confirmedPeriod * confirmations + proposal) / (confirmations + 1);
            confirmedAt = now;
            if (++confirmations < required(goal)) return;
            proposal = confirmedPeriod;
            confirmations = 0;
        }

        // A long run can carry up to twenty hits of weight. Phase can correct quickly
        // without pulling the tempo around. A sustained new grid starts its own history.
        double weight = familiar ? Math.min(20, 3 + stableHits) : 0;
        period = (weight * period + proposal) / (weight + 1);
        stableHits = familiar ? Math.min(24, stableHits + 1) : 1;
        position = beat;
        origin = now;
        correction = error * (familiar && locked ? .50 : 1.0);
        lastLock = now;
        lastReliable = 60_000 / period;
        tracking = true;
        target = Target.KEEP;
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
            weight += 1 - .60 * residual / tolerance;
        }
        if (matches == 0) return 0;
        double coverage = weight / intervals;
        double precision = matches / (double) seen;
        return Math.min(1, matches / 4.0) * (.72 * coverage + .28 * precision);
    }
}
