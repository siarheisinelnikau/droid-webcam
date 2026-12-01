package com.droidwebcam;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class LaunchSplash {
    private static final String VISIBLE_LAUNCH = "show_on_launch";
    private final FrameLayout parent;
    private final LinearLayout cover;
    private final View screen;
    private boolean drewFirstFrame;
    private boolean camerasReady;

    static boolean enabled(Context context) {
        return preferences(context).getBoolean(VISIBLE_LAUNCH, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(VISIBLE_LAUNCH, enabled).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    LaunchSplash(Activity activity, FrameLayout parent, View screen) {
        this.parent = parent;
        this.screen = screen;
        float density = activity.getResources().getDisplayMetrics().density;
        cover = new LinearLayout(activity);
        cover.setTag("launch-splash");
        cover.setOrientation(LinearLayout.VERTICAL);
        cover.setGravity(Gravity.CENTER);
        cover.setBackgroundColor(activity.getColor(R.color.background));
        ImageView mark = new ImageView(activity);
        mark.setImageResource(R.drawable.brand_mark);
        mark.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.addView(mark, new LinearLayout.LayoutParams(
                Math.round(120 * density), Math.round(68 * density)));
        TextView title = new TextView(activity);
        title.setText(R.string.app_name);
        title.setTextSize(26);
        title.setTextColor(activity.getColor(R.color.text));
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        cover.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        screen.setVisibility(View.INVISIBLE);
        parent.addView(cover, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cover.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                cover.getViewTreeObserver().removeOnPreDrawListener(this);
                // Allow the real first frame to draw. No delay is added to camera setup.
                cover.post(() -> {
                    drewFirstFrame = true;
                    dismissWhenReady();
                });
                return true;
            }
        });
    }

    void cameraSetupFinished() {
        camerasReady = true;
        dismissWhenReady();
    }

    private void dismissWhenReady() {
        if (drewFirstFrame && camerasReady) {
            parent.removeView(cover);
            screen.setVisibility(View.VISIBLE);
            screen.requestFocus();
        }
    }
}
