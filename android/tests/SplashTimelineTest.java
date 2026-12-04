package com.droidwebcam;

/** Plain JVM checks of the startup splash timing; run by splash.py. */
public final class SplashTimelineTest {
    private static final long MS = 1_000_000L;
    private static final long FRAME = 16_666_667L;
    private static int failures;

    public static void main(String[] args) {
        appStaysHiddenUntilTheIrisOpens();
        introWaitsForSteadyFrames();
        aStallIsAShortPauseAndTheIntroEndsInTime();
        steadyFramesPlayTheIntroInRealTime();
        durationScaleStretchesTheIntro();
        skipRunsTheEndingFromThatMoment();
        skipBeforeTheIntroStartsStillEnds();
        focusMarkerOvershootsAndSettles();
        if (failures > 0) {
            System.err.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("Splash timeline checks passed");
    }

    private static void appStaysHiddenUntilTheIrisOpens() {
        for (float t = 0f; t < SplashTimeline.OPEN_START; t += 10f) {
            check(SplashTimeline.open(t, 0f) == 0f, "iris closed at " + t);
            check(SplashTimeline.contentScale(t, 0f) == 1f - SplashTimeline.CONTENT_DEPTH, "app stands back at " + t);
        }
        check(SplashTimeline.open(SplashTimeline.END, 0f) == 1f, "iris fully open at the end");
        check(SplashTimeline.contentScale(SplashTimeline.END, 0f) == 1f, "app in place at the end");
        float halfway = (SplashTimeline.OPEN_START + SplashTimeline.END) / 2f;
        check(SplashTimeline.open(halfway, 0f) > 0f && SplashTimeline.open(halfway, 0f) < 1f, "iris opens over time");
        check(SplashTimeline.EXIT_START < SplashTimeline.OPEN_START, "mark leaves before the iris opens");
        check(SplashTimeline.TEXT_FADE_START < SplashTimeline.EXIT_START, "text fades before the mark leaves");
    }

    /** A playback that has settled after steady frames; answers the time of its first intro frame. */
    private static long settle(SplashTimeline.Playback playback, long time) {
        while (!playback.onFrame(time)) time += FRAME;
        return time;
    }

    private static void introWaitsForSteadyFrames() {
        SplashTimeline.Playback playback = new SplashTimeline.Playback(FRAME, 1f);
        long time = 0L;
        for (int i = 0; i < SplashTimeline.Playback.STEADY_FRAMES; i++) {
            check(!playback.onFrame(time), "settling frame " + i);
            time += FRAME;
        }
        // A stall restarts the count.
        time += 10 * FRAME;
        check(!playback.onFrame(time), "stall restarts settling");
        long started = settle(playback, time + FRAME);
        check(started - time == SplashTimeline.Playback.STEADY_FRAMES * FRAME, "starts after steady frames");
        check(playback.millis() == 0f, "intro starts at zero");

        // A device that never settles starts after the limit anyway.
        SplashTimeline.Playback slow = new SplashTimeline.Playback(FRAME, 1f);
        long t = 0L;
        while (!slow.onFrame(t)) t += 4 * FRAME;
        check(t >= (long) SplashTimeline.Playback.SETTLE_LIMIT_MS * MS
                && t < (long) SplashTimeline.Playback.SETTLE_LIMIT_MS * MS + 4 * FRAME, "settle limit");
    }

    private static void aStallIsAShortPauseAndTheIntroEndsInTime() {
        SplashTimeline.Playback playback = new SplashTimeline.Playback(FRAME, 1f);
        long time = settle(playback, 0L);
        playback.onFrame(time += FRAME);
        check(near(playback.millis(), FRAME / 1e6f), "one frame on time");
        // Half a second without frames moves the intro on by two frames only: no stage is jumped over.
        playback.onFrame(time += 500 * MS);
        check(near(playback.millis(), 3 * FRAME / 1e6f), "stall is a short pause");
        // However slow the frames, the intro is never more than half the plan behind the wall clock.
        long started = time - FRAME - 500 * MS;
        while (!playback.done(time)) {
            time += 100 * MS;
            playback.onFrame(time);
        }
        float wall = (time - started) / 1e6f;
        check(wall <= SplashTimeline.END * 1.5f + 100f, "late frames end within 1.5x the plan: " + wall);
        check(playback.ending(), "ends through the iris");
        check(playback.limitMillis() >= (long) (SplashTimeline.END * 1.5f), "watchdog covers the slow pace");
    }

    private static void steadyFramesPlayTheIntroInRealTime() {
        SplashTimeline.Playback playback = new SplashTimeline.Playback(FRAME, 1f);
        long time = settle(playback, 0L);
        long started = time;
        while (!playback.done(time)) {
            time += FRAME;
            playback.onFrame(time);
        }
        float wall = (time - started) / 1e6f;
        check(Math.abs(wall - SplashTimeline.END) <= FRAME / 1e6f, "real time at steady frames: " + wall);
    }

    private static void durationScaleStretchesTheIntro() {
        SplashTimeline.Playback playback = new SplashTimeline.Playback(FRAME, 2f);
        long time = settle(playback, 0L);
        for (int i = 0; i < 60; i++) playback.onFrame(time += FRAME);
        check(near(playback.millis(), 60 * FRAME / 2e6f), "half speed at scale 2");
    }

    private static void skipRunsTheEndingFromThatMoment() {
        SplashTimeline.Playback playback = new SplashTimeline.Playback(FRAME, 1f);
        long time = settle(playback, 0L);
        for (int i = 0; i < 18; i++) playback.onFrame(time += FRAME);
        playback.skip(time);
        check(playback.skipping() && playback.ending(), "skip starts the ending");
        playback.onFrame(time + 170 * MS);
        float skipped = playback.skipped(time + 170 * MS);
        check(skipped > .4f && skipped < .6f, "skip halfway after half its time");
        float open = SplashTimeline.open(playback.millis(), skipped);
        check(open > 0f && open < 1f, "iris opening during a skip");
        long done = time + (long) SplashTimeline.SKIP * MS;
        check(!playback.done(done - MS), "skip still running");
        check(playback.done(done), "skip ends after its own length");
        check(SplashTimeline.open(playback.millis(), playback.skipped(done)) == 1f, "iris fully open after skip");
        check(SplashTimeline.contentScale(playback.millis(), playback.skipped(done)) == 1f, "app in place");
        playback.skip(done - 10 * MS);
        check(playback.done(done), "second skip keeps the first moment");
    }

    private static void skipBeforeTheIntroStartsStillEnds() {
        SplashTimeline.Playback playback = new SplashTimeline.Playback(FRAME, 1f);
        check(!playback.onFrame(0L) && !playback.started(), "settling");
        playback.skip(10 * MS);
        check(playback.started() && playback.onFrame(20 * MS), "skip starts the intro");
        check(playback.done(10 * MS + (long) SplashTimeline.SKIP * MS), "ends after the skip length");
    }

    private static void focusMarkerOvershootsAndSettles() {
        float peak = 0f;
        for (float x = 0f; x <= 1f; x += .01f) peak = Math.max(peak, SplashTimeline.Easing.BACK.at(x));
        check(peak > 1.05f, "marker overshoots the subject");
        check(SplashTimeline.Easing.BACK.at(1f) == 1f, "marker settles on the subject");
        check(SplashTimeline.Easing.STANDARD.at(0f) == 0f && SplashTimeline.Easing.STANDARD.at(1f) == 1f, "ends");
        float mid = SplashTimeline.Easing.STANDARD.at(.5f);
        check(mid > .5f && mid < 1f, "standard curve eases out");
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) < .01f;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            failures++;
            System.err.println("FAILED: " + what);
        }
    }
}
