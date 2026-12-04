package com.droidwebcam;

/**
 * Timing of the startup splash, free of Android types so that it runs in plain JVM tests
 * ({@code android/tests/splash.py}). Times are milliseconds of intro time at an animator duration scale of 1.
 */
final class SplashTimeline {
    private SplashTimeline() {}

    /** The phone and the monitor rise into place. */
    static final float BODY_START = 120;
    static final float BODY_VISIBLE = 420;
    /** The aperture blades turn open inside the lens. */
    static final float APERTURE_START = 240;
    static final float APERTURE_OPEN = 700;
    /** The monitor slides out from behind the phone. */
    static final float MONITOR_START = 300;
    static final float MONITOR_OPEN = 660;
    static final float MONITOR_VISIBLE = 160;
    static final float TITLE_START = 340;
    static final float TITLE_VISIBLE = 600;
    /** The focus scale draws out from the centre and its marker settles on the subject. */
    static final float SCALE_START = 420;
    static final float SCALE_DRAWN = 700;
    static final float FOCUS_START = 450;
    static final float FOCUS_LOCK = 780;
    static final float CAPTION_START = 500;
    static final float CAPTION_VISIBLE = 760;
    /** One light stripe sweeps across all the steel. */
    static final float GLINT_START = 380;
    static final float GLINT_END = 1080;
    /** A brighter glint crosses the glass of the open lens. */
    static final float LENS_GLINT_START = 560;
    static final float LENS_GLINT_END = 900;
    /** The Wi-Fi arcs leave the phone one after another. */
    static final float WAVES_START = 500;
    static final float WAVE_STAGGER = 60;
    static final float WAVE_OPEN = 320;
    static final float WAVE_VISIBLE = 140;
    /** The REC dot lights in the accent. */
    static final float REC_START = 640;
    static final float REC_FULL = 820;
    /** The monitor comes on like a picture tube: a bright line that widens, then opens to the live picture. */
    static final float POWER_START = 800;
    static final float POWER_WIDE = 860;
    static final float POWER_FULL = 950;
    static final float CHARGE_START = 800;
    static final float CHARGE_FULL = 910;
    static final float CHARGE_FADE = 990;
    static final float CHARGE_END = 1170;
    /** The charge travels from the lens through the arcs to the monitor. */
    static final float CHARGE_STAGGER = 35;
    static final float PULSE_START = 810;
    static final float PULSE_SECOND = 930;
    static final float PULSE_LENGTH = 420;
    /** The name, the scale and the caption fade before the mark leaves. */
    static final float TEXT_FADE_START = 1210;
    static final float TEXT_FADE_END = 1380;
    /** The mark flies past the viewer and fades between these times. */
    static final float EXIT_START = 1320;
    static final float EXIT_END = 1640;
    /** The iris opens from the lens onto the app between this time and the end. */
    static final float OPEN_START = 1380;
    static final float END = 1740;
    /** A tap, Enter or Escape runs the ending over this time. */
    static final float SKIP = 340;
    /** A point at which nearly every part is drawn, used to prepare the drawing before the intro shows. */
    static final float WARM = 960;

    /** How far the app stands back behind the backdrop until the iris opens, as a share of its size. */
    static final float CONTENT_DEPTH = .08f;

    /** How far {@code value} has moved from {@code begin} to {@code end}, clamped to 0..1. */
    static float span(float value, float begin, float end) {
        if (end <= begin) return value >= end ? 1f : 0f;
        return clamp((value - begin) / (end - begin));
    }

    /** {@link #span} through the standard Material curve. */
    static float ease(float value, float begin, float end) {
        return Easing.STANDARD.at(span(value, begin, end));
    }

    static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    static float lerp(float from, float to, float fraction) {
        return from + (to - from) * fraction;
    }

    /** How strongly the steel is charged with the accent; {@code delay} lets parts further out charge later. */
    static float charge(float t, float delay) {
        float local = t - delay;
        return ease(local, CHARGE_START, CHARGE_FULL) * (1f - ease(local, CHARGE_FADE, CHARGE_END));
    }

    /** How far the iris has opened onto the app, 0..1; {@code skipped} is the progress of a skip. */
    static float open(float t, float skipped) {
        return Easing.STANDARD.at(Math.max(span(t, OPEN_START, END), skipped));
    }

    /** How far the mark has left toward the viewer, 0..1. */
    static float leave(float t, float skipped) {
        return Math.max(span(t, EXIT_START, EXIT_END), skipped);
    }

    /** How far the name, the scale and the caption have faded, 0..1. */
    static float textLeave(float t, float skipped) {
        return Math.max(span(t, TEXT_FADE_START, TEXT_FADE_END), skipped);
    }

    /** The scale of the app under the splash: it stands back until the iris opens and steps forward into place. */
    static float contentScale(float t, float skipped) {
        float forward = Easing.DECELERATE.at(Math.max(span(t, OPEN_START, END), skipped));
        return 1f - CONTENT_DEPTH * (1f - forward);
    }

    /**
     * Turns frame times into intro time, as the YouTube Web and Open Voyah Controls intros do. A cold start lays out
     * the whole app under the splash, so the intro waits until frames arrive steadily (or {@link #SETTLE_LIMIT_MS}
     * has passed) and shows only the backdrop until then. A late frame moves the intro on by at most two frames,
     * so a stall shows as a short pause instead of a jump over a stage, and intro time never falls more than half
     * the plan behind the wall clock, so a slow device still finishes within one and a half times the plan. A skip
     * runs the ending on the wall clock from the moment it was asked for.
     */
    static final class Playback {
        static final int STEADY_FRAMES = 6;
        static final float SETTLE_LIMIT_MS = 450f;

        private final long frameNanos;
        private final float durationScale;
        private final long plannedNanos;
        private final long allowedGap;
        private long firstFrame = -1L;
        private long lastSettle = -1L;
        private int steady;
        private long start = -1L;
        private long last = -1L;
        private long introNanos;
        private long skipNanos = -1L;

        Playback(long frameNanos, float durationScale) {
            this.frameNanos = frameNanos;
            this.durationScale = Math.max(durationScale, .01f);
            plannedNanos = (long) (END * this.durationScale * 1_000_000L);
            // One missed vsync is not visible in the intro; two in a row are.
            allowedGap = 2 * frameNanos + frameNanos / 4;
        }

        /** Feeds one frame time; answers whether the intro plays (it has settled or been skipped). */
        boolean onFrame(long now) {
            if (start < 0L) {
                if (firstFrame < 0L) firstFrame = now;
                if (lastSettle >= 0L) steady = now - lastSettle <= allowedGap ? steady + 1 : 0;
                lastSettle = now;
                if (steady >= STEADY_FRAMES || now - firstFrame >= SETTLE_LIMIT_MS * 1_000_000L * durationScale) {
                    start = now;
                    last = now;
                }
                return start >= 0L;
            }
            long gap = Math.max(0L, now - last);
            last = now;
            introNanos = Math.max(introNanos + Math.min(gap, 2 * frameNanos), now - start - plannedNanos / 2);
            return true;
        }

        boolean started() {
            return start >= 0L;
        }

        /** Runs the ending from {@code now}; an intro that has not started starts now. */
        void skip(long now) {
            if (start < 0L) {
                start = now;
                last = now;
            }
            if (skipNanos < 0L) skipNanos = now;
        }

        boolean skipping() {
            return skipNanos >= 0L;
        }

        /** Intro time in milliseconds at the last frame. */
        float millis() {
            return introNanos / 1_000_000f / durationScale;
        }

        /** How far a skip has run the ending at {@code now}, 0..1. */
        float skipped(long now) {
            if (skipNanos < 0L) return 0f;
            return clamp(Math.max(0L, now - skipNanos) / 1_000_000f / durationScale / SKIP);
        }

        /** Whether the app is being revealed: the iris is opening on its own or after a skip. */
        boolean ending() {
            return skipping() || millis() >= OPEN_START;
        }

        boolean done(long now) {
            return started() && (millis() >= END || skipped(now) >= 1f);
        }

        /** The longest the splash can stay in wall-clock milliseconds: settling, a slow pace and a skip. */
        long limitMillis() {
            return (long) ((SETTLE_LIMIT_MS + END * 1.5f + SKIP) * durationScale);
        }
    }

    /** A cubic Bezier timing curve from (0, 0) to (1, 1), as in CSS and Android's PathInterpolator. */
    static final class Easing {
        /** Fast out, slow in. */
        static final Easing STANDARD = new Easing(.4f, 0f, .2f, 1f);
        /** Starts at full speed and settles slowly. */
        static final Easing DECELERATE = new Easing(0f, 0f, .2f, 1f);
        /** Starts slowly and leaves at full speed, for a mark that flies past the viewer. */
        static final Easing ACCELERATE = new Easing(.4f, 0f, 1f, 1f);
        /** Overshoots by about one percent and settles back. */
        static final Easing SPRING = new Easing(.22f, 1.18f, .36f, 1f);
        /** Overshoots by about a tenth and settles back. */
        static final Easing BACK = new Easing(.34f, 1.56f, .64f, 1f);

        private final float x1;
        private final float y1;
        private final float x2;
        private final float y2;

        Easing(float x1, float y1, float x2, float y2) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }

        float at(float fraction) {
            if (fraction <= 0f) return 0f;
            if (fraction >= 1f) return 1f;
            float t = fraction;
            for (int step = 0; step < 8; step++) {
                float error = curve(t, x1, x2) - fraction;
                if (Math.abs(error) < 1e-5f) return curve(t, y1, y2);
                float slope = slope(t, x1, x2);
                if (Math.abs(slope) < 1e-6f) break;
                t = clamp(t - error / slope);
            }
            float low = 0f;
            float high = 1f;
            t = fraction;
            for (int step = 0; step < 32; step++) {
                float x = curve(t, x1, x2);
                if (Math.abs(x - fraction) < 1e-5f) break;
                if (x < fraction) low = t;
                else high = t;
                t = (low + high) / 2f;
            }
            return curve(t, y1, y2);
        }

        private static float curve(float t, float p1, float p2) {
            float u = 1f - t;
            return 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t;
        }

        private static float slope(float t, float p1, float p2) {
            float u = 1f - t;
            return 3f * u * u * p1 + 6f * u * t * (p2 - p1) + 3f * t * t * (1f - p2);
        }
    }
}
