package com.droidwebcam;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

final class LaunchSplash {
    private static final long DURATION_MS = 1320;
    private static final String VISIBLE_LAUNCH = "show_on_launch";
    private final FrameLayout parent;
    private final SplashScene cover;
    private final View screen;
    private final int screenAccessibility;
    private final Runnable onDismiss;
    private final ViewTreeObserver.OnPreDrawListener firstFrame = this::firstFrame;
    private final Choreographer choreographer = Choreographer.getInstance();
    private final Choreographer.FrameCallback nextFrame = this::animate;
    private long startedAt;
    private float duration;
    private boolean dismissed;

    static boolean enabled(Context context) {
        return preferences(context).getBoolean(VISIBLE_LAUNCH, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(VISIBLE_LAUNCH, enabled).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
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
        cover.requestFocus();
    }

    private boolean firstFrame() {
        if (cover.getWidth() == 0 || cover.getHeight() == 0) return true;
        cover.getViewTreeObserver().removeOnPreDrawListener(firstFrame);
        float scale = Build.VERSION.SDK_INT >= 33 ? ValueAnimator.getDurationScale() : 1f;
        if (scale <= 0f || !ValueAnimator.areAnimatorsEnabled()) {
            cover.post(this::dismiss);
            return true;
        }
        duration = DURATION_MS * scale;
        startedAt = SystemClock.uptimeMillis();
        choreographer.postFrameCallback(nextFrame);
        return true;
    }

    private void animate(long frameTimeNanos) {
        if (dismissed) return;
        float progress = (SystemClock.uptimeMillis() - startedAt) / duration;
        if (progress >= 1f || !cover.isShown() || cover.getWindowVisibility() != View.VISIBLE) {
            dismiss();
            return;
        }
        cover.setProgress(progress);
        choreographer.postFrameCallback(nextFrame);
    }

    void dismiss() {
        if (dismissed) return;
        dismissed = true;
        cover.getViewTreeObserver().removeOnPreDrawListener(firstFrame);
        choreographer.removeFrameCallback(nextFrame);
        parent.removeView(cover);
        screen.setImportantForAccessibility(screenAccessibility);
        screen.requestFocus();
        onDismiss.run();
    }
}
