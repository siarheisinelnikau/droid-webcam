package com.droidwebcam;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

final class LaunchSplash {
    private static final long DURATION_NS = 1_960_000_000L;
    private static final String VISIBLE_LAUNCH = "show_on_launch";
    private final FrameLayout parent;
    private final SplashScene cover;
    private final View screen;
    private final int screenAccessibility;
    private final Runnable onDismiss;
    private final ViewTreeObserver.OnPreDrawListener firstFrame = this::firstFrame;
    private final Runnable frameCommitted = this::frameCommitted;
    private final Choreographer choreographer = Choreographer.getInstance();
    private final Choreographer.FrameCallback nextFrame = this::animate;
    private long startedAt;
    private float duration;
    private boolean dismissed;

    static boolean enabled(Context context) {
        return AppAppearance.preferences(context).getBoolean(VISIBLE_LAUNCH, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        AppAppearance.preferences(context).edit().putBoolean(VISIBLE_LAUNCH, enabled).apply();
    }

    LaunchSplash(Activity activity, FrameLayout parent, View screen, Runnable onDismiss) {
        this.parent = parent;
        this.screen = screen;
        this.onDismiss = onDismiss;
        screenAccessibility = screen.getImportantForAccessibility();
        screen.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        cover = new SplashScene(activity);
        cover.setContentDescription(activity.getString(R.string.skip_startup_animation));
        cover.setOnClickListener(view -> dismiss());
        cover.setFocusableInTouchMode(true);
        parent.addView(cover, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cover.getViewTreeObserver().addOnPreDrawListener(firstFrame);
        if (Build.VERSION.SDK_INT >= 31) {
            activity.getSplashScreen().setOnExitAnimationListener(systemSplash -> {
                systemSplash.remove();
                if (!dismissed) {
                    cancelFrameCallbacks();
                    cover.setProgress(0f);
                    cover.getViewTreeObserver().addOnPreDrawListener(firstFrame);
                    cover.invalidate();
                }
            });
        }
        cover.requestFocus();
    }

    private boolean firstFrame() {
        if (cover.getWidth() == 0 || cover.getHeight() == 0 || !cover.isShown()) return true;
        ViewTreeObserver observer = cover.getViewTreeObserver();
        observer.removeOnPreDrawListener(firstFrame);
        if (cover.isHardwareAccelerated()) {
            observer.registerFrameCommitCallback(frameCommitted);
        } else {
            // A software window has no frame-commit callback. Post past this draw traversal.
            cover.post(frameCommitted);
        }
        return true;
    }

    private void frameCommitted() {
        if (dismissed) return;
        float scale = Build.VERSION.SDK_INT >= 33 ? ValueAnimator.getDurationScale() : 1f;
        if (scale <= 0f || !ValueAnimator.areAnimatorsEnabled()) {
            dismiss();
            return;
        }
        duration = DURATION_NS * scale;
        startedAt = System.nanoTime();
        choreographer.removeFrameCallback(nextFrame);
        choreographer.postFrameCallback(nextFrame);
    }

    private void animate(long frameTimeNanos) {
        if (dismissed) return;
        float progress = Math.max(0f, (frameTimeNanos - startedAt) / duration);
        if (progress >= 1f || !ValueAnimator.areAnimatorsEnabled()
                || !cover.isShown() || cover.getWindowVisibility() != View.VISIBLE) {
            dismiss();
            return;
        }
        cover.setProgress(progress);
        choreographer.postFrameCallback(nextFrame);
    }

    void dismiss() {
        if (dismissed) return;
        dismissed = true;
        cancelFrameCallbacks();
        parent.removeView(cover);
        screen.setImportantForAccessibility(screenAccessibility);
        screen.requestFocus();
        onDismiss.run();
    }

    private void cancelFrameCallbacks() {
        ViewTreeObserver observer = cover.getViewTreeObserver();
        observer.removeOnPreDrawListener(firstFrame);
        observer.unregisterFrameCommitCallback(frameCommitted);
        cover.removeCallbacks(frameCommitted);
        choreographer.removeFrameCallback(nextFrame);
    }
}
