package com.droidwebcam;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

/** Plays the startup splash over the pairing screen and reveals that screen through the iris. */
final class LaunchSplash {
    /** The extra that holds a debuggable build's splash at one point of its timeline, for screenshots. */
    static final String DEBUG_PHASE = "intro_millis";
    private static final String VISIBLE_LAUNCH = "show_on_launch";
    /** Beyond the planned length the splash removes itself, so it can never stay over the app. */
    private static final long WATCHDOG_SLACK_MS = 1_500L;
    private final FrameLayout parent;
    private final SplashScene scene;
    private final View screen;
    private final int screenAccessibility;
    private final Runnable onDismiss;
    private final float heldMillis;
    private final ViewTreeObserver.OnPreDrawListener firstFrame = this::firstFrame;
    private final Runnable frameCommitted = this::frameCommitted;
    private final Runnable watchdog = this::dismiss;
    private final Choreographer choreographer = Choreographer.getInstance();
    private final Choreographer.FrameCallback nextFrame = this::animate;
    private SplashTimeline.Playback playback;
    private boolean released;
    private boolean dismissed;

    static boolean enabled(Context context) {
        return AppAppearance.preferences(context).getBoolean(VISIBLE_LAUNCH, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        AppAppearance.preferences(context).edit().putBoolean(VISIBLE_LAUNCH, enabled).apply();
    }

    /** Whether this launch plays the splash: it is enabled and system animations run, or a debug build holds it. */
    static boolean shouldShow(Activity activity) {
        return heldMillis(activity) >= 0f || enabled(activity) && durationScale(activity) > 0f;
    }

    private static float durationScale(Context context) {
        if (!ValueAnimator.areAnimatorsEnabled()) return 0f;
        if (Build.VERSION.SDK_INT >= 33) return ValueAnimator.getDurationScale();
        return Settings.Global.getFloat(context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
    }

    private static float heldMillis(Activity activity) {
        boolean debuggable = (activity.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        Intent intent = activity.getIntent();
        return debuggable && intent != null ? intent.getFloatExtra(DEBUG_PHASE, -1f) : -1f;
    }

    LaunchSplash(Activity activity, FrameLayout parent, View screen, Runnable onDismiss) {
        this.parent = parent;
        this.screen = screen;
        this.onDismiss = onDismiss;
        heldMillis = heldMillis(activity);
        screenAccessibility = screen.getImportantForAccessibility();
        screen.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        scene = new SplashScene(activity);
        scene.setContentDescription(activity.getString(R.string.skip_startup_animation));
        scene.setOnClickListener(view -> skip());
        scene.setFocusableInTouchMode(true);
        // The pairing screen stands back behind the backdrop until the iris opens.
        scene.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (playback == null) placeContent(Math.max(heldMillis, 0f), 0f);
        });
        parent.addView(scene, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (heldMillis >= 0f) {
            scene.show(heldMillis, 0f);
        } else {
            scene.getViewTreeObserver().addOnPreDrawListener(firstFrame);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            activity.getSplashScreen().setOnExitAnimationListener(systemSplash -> {
                systemSplash.remove();
                if (!dismissed && heldMillis < 0f && (playback == null || !playback.started())) {
                    // Settle again once the app's own first frame is on screen instead of the system splash.
                    cancelFrameCallbacks();
                    playback = null;
                    scene.hold();
                    scene.getViewTreeObserver().addOnPreDrawListener(firstFrame);
                }
            });
        }
        scene.requestFocus();
    }

    private boolean firstFrame() {
        if (scene.getWidth() == 0 || scene.getHeight() == 0 || !scene.isShown()) return true;
        ViewTreeObserver observer = scene.getViewTreeObserver();
        observer.removeOnPreDrawListener(firstFrame);
        if (scene.isHardwareAccelerated()) {
            observer.registerFrameCommitCallback(frameCommitted);
        } else {
            // A software window has no frame-commit callback. Post past this draw traversal.
            scene.post(frameCommitted);
        }
        return true;
    }

    /** The backdrop is on screen: frames are counted from now and the intro starts once they are steady. */
    private void frameCommitted() {
        if (dismissed) return;
        float scale = durationScale(scene.getContext());
        if (scale <= 0f) {
            dismiss();
            return;
        }
        playback = new SplashTimeline.Playback(frameNanos(), scale);
        run();
    }

    private long frameNanos() {
        Display display = scene.getDisplay();
        float refresh = display == null ? 60f : display.getRefreshRate();
        return (long) (1_000_000_000L / (refresh >= 20f ? refresh : 60f));
    }

    private void run() {
        scene.removeCallbacks(watchdog);
        scene.postDelayed(watchdog, playback.limitMillis() + WATCHDOG_SLACK_MS);
        choreographer.removeFrameCallback(nextFrame);
        choreographer.postFrameCallback(nextFrame);
    }

    private void animate(long frameTimeNanos) {
        if (dismissed) return;
        if (!ValueAnimator.areAnimatorsEnabled() || !scene.isShown()
                || scene.getWindowVisibility() != View.VISIBLE) {
            dismiss();
            return;
        }
        if (playback.onFrame(frameTimeNanos)) {
            if (playback.done(frameTimeNanos)) {
                dismiss();
                return;
            }
            float t = playback.millis();
            float skipped = playback.skipped(frameTimeNanos);
            if (playback.ending()) release();
            scene.show(t, skipped);
            placeContent(t, skipped);
        } else {
            // Still settling: the backdrop covers the app, and the scene keeps its drawing warm under it.
            scene.invalidate();
        }
        choreographer.postFrameCallback(nextFrame);
    }

    /**
     * Runs the ending at once, as a tap, Enter or Escape asks. Answers whether the input was used for that; while
     * the ending already runs the splash goes away at once and the input belongs to the app.
     */
    boolean skip() {
        if (dismissed) return false;
        long now = System.nanoTime();
        if (heldMillis >= 0f || playback != null && playback.started() && playback.ending()) {
            dismiss();
            return false;
        }
        float scale = durationScale(scene.getContext());
        if (scale <= 0f) {
            dismiss();
            return true;
        }
        cancelFrameCallbacks();
        if (playback == null) playback = new SplashTimeline.Playback(frameNanos(), scale);
        playback.skip(now);
        release();
        run();
        return true;
    }

    /** Hands focus and accessibility back to the pairing screen as soon as it starts to show. */
    private void release() {
        if (released) return;
        released = true;
        scene.setFocusable(false);
        scene.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        screen.setImportantForAccessibility(screenAccessibility);
        screen.requestFocus();
    }

    /** Removes the splash at once. */
    void dismiss() {
        if (dismissed) return;
        dismissed = true;
        cancelFrameCallbacks();
        scene.removeCallbacks(watchdog);
        resetContent();
        parent.removeView(scene);
        release();
        onDismiss.run();
    }

    /** Scales the pairing screen around the lens, where the iris opens. */
    private void placeContent(float t, float skipped) {
        if (dismissed || scene.getWidth() == 0) return;
        float scale = SplashTimeline.contentScale(t, skipped);
        screen.setPivotX(scene.getLeft() + scene.focusX() - screen.getLeft());
        screen.setPivotY(scene.getTop() + scene.focusY() - screen.getTop());
        screen.setScaleX(scale);
        screen.setScaleY(scale);
    }

    private void resetContent() {
        screen.setScaleX(1f);
        screen.setScaleY(1f);
        screen.resetPivot();
    }

    private void cancelFrameCallbacks() {
        ViewTreeObserver observer = scene.getViewTreeObserver();
        observer.removeOnPreDrawListener(firstFrame);
        observer.unregisterFrameCommitCallback(frameCommitted);
        scene.removeCallbacks(frameCommitted);
        choreographer.removeFrameCallback(nextFrame);
    }
}
