package io.klob.wallpapers.poly;

import java.nio.ByteBuffer;
import java.util.Objects;

/** Wire format shared by the watch renderer, its local link and the phone. Enum order is part of v1. */
public final class Poly {
    private Poly() {}
    public static final String PATH = "/rgb-poly/v1";
    public static final String CAPABILITY = "rgb_poly_v1";
    public static final String AUTHORITY = "io.klob.wallpapers.watch.tesseract.poly";
    public static final String CATALOG = "io.klob.wallpapers.catalog";
    public static final String WATCH = "io.klob.wallpapers.watch.tesseract";

    public static byte[] digest(String hex) {
        byte[] out = new byte[32];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    public enum Mode { PURE, CLOCK, DIM }

    public enum Rate {
        BEAT(1, "1 beat"), TWO(2, "2 beats"), FOUR(4, "4 beats"), EIGHT(8, "8 beats"),
        DOUBLE(0.5, "2× / beat"), TRIPLE(1.0 / 3, "3× / beat"), QUAD(0.25, "4× / beat");

        public final double beats;
        public final String label;

        Rate(double beats, String label) {
            this.beats = beats;
            this.label = label;
        }
    }

    public enum Source { DEFAULT, HELD, LIVE }
    public enum Mic { IDLE, OFF, PERMISSION, STARTING, LISTENING, UNAVAILABLE }

    public static final class Settings {
        public final Mode mode;
        public final Rate rate;
        public final boolean listen, bass;

        public Settings(Mode mode, Rate rate, boolean listen, boolean bass) {
            this.mode = Objects.requireNonNull(mode);
            this.rate = Objects.requireNonNull(rate);
            this.listen = listen;
            this.bass = bass;
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Settings)) return false;
            Settings s = (Settings) other;
            return mode == s.mode && rate == s.rate && listen == s.listen && bass == s.bass;
        }

        @Override public int hashCode() { return Objects.hash(mode, rate, listen, bass); }

        private void put(ByteBuffer out) {
            out.put((byte) mode.ordinal()).put((byte) rate.ordinal())
                    .put((byte) ((listen ? 1 : 0) | (bass ? 2 : 0)));
        }

        private static Settings read(ByteBuffer in) {
            Mode mode = value(Mode.values(), in);
            Rate rate = value(Rate.values(), in);
            int flags = in.get();
            if (flags < 0 || flags > 3) throw new IllegalArgumentException("Unknown settings");
            return new Settings(mode, rate, (flags & 1) != 0, (flags & 2) != 0);
        }
    }

    /** Empty request reads. A write compares all saved choices before changing any of them. */
    public static byte[] change(Settings expected, Settings desired) {
        ByteBuffer out = ByteBuffer.allocate(6);
        expected.put(out);
        desired.put(out);
        return out.array();
    }

    public static Settings apply(byte[] request, Settings saved) {
        if (request.length == 0) return saved;
        if (request.length != 6) throw new IllegalArgumentException("Invalid request");
        ByteBuffer in = ByteBuffer.wrap(request);
        Settings expected = Settings.read(in);
        Settings desired = Settings.read(in);
        return expected.equals(saved) ? desired : saved;
    }

    public static final class Status {
        public final Settings settings;
        public final Source source;
        public final Mic mic;
        public final double bpm;
        /** -1 means no reading. */
        public final int confidence;

        public Status(Settings settings, Source source, Mic mic, double bpm, int confidence) {
            this.settings = settings;
            this.source = source;
            this.mic = mic;
            this.bpm = bpm;
            this.confidence = confidence;
        }

        public byte[] encode() {
            ByteBuffer out = ByteBuffer.allocate(8);
            settings.put(out);
            return out.put((byte) source.ordinal()).put((byte) mic.ordinal())
                    .putShort((short) Math.round(bpm * 10)).put((byte) confidence).array();
        }

        public static Status decode(byte[] bytes) {
            if (bytes.length != 8) throw new IllegalArgumentException("Invalid reply");
            ByteBuffer in = ByteBuffer.wrap(bytes);
            Status status = new Status(Settings.read(in), value(Source.values(), in),
                    value(Mic.values(), in), in.getShort() / 10.0, in.get());
            if (status.bpm < 60 || status.bpm > 210 || status.confidence < -1
                    || status.confidence > 100) throw new IllegalArgumentException("Invalid reading");
            return status;
        }
    }

    private static <E> E value(E[] values, ByteBuffer in) {
        int index = in.get();
        if (index < 0 || index >= values.length) throw new IllegalArgumentException("Unknown value");
        return values[index];
    }
}
