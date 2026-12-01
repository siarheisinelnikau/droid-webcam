package com.droidwebcam;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class SplashScene extends FrameLayout {
    private final Artwork artwork;
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wipe = new Path();
    private final float density;
    private float exit;

    SplashScene(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setTag("launch-splash");
        setBackgroundColor(context.getColor(R.color.background));
        edge.setColor(context.getColor(R.color.accent));
        edge.setStrokeWidth(1.5f * density);

        LinearLayout composition = new LinearLayout(context);
        boolean sideBySide = getResources().getConfiguration().screenWidthDp >= 600
                || getResources().getConfiguration().screenHeightDp < 350;
        composition.setOrientation(sideBySide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        composition.setGravity(Gravity.CENTER_VERTICAL);
        addView(composition, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int margin = dp(sideBySide ? 24 : 20);
        composition.setPadding(margin, margin, margin, margin);
        setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                composition.setPadding(margin + safe.left, margin + safe.top,
                        margin + safe.right, margin + safe.bottom);
            } else {
                composition.setPadding(margin + insets.getSystemWindowInsetLeft(),
                        margin + insets.getSystemWindowInsetTop(),
                        margin + insets.getSystemWindowInsetRight(),
                        margin + insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        LinearLayout brand = new LinearLayout(context);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(context);
        mark.setImageResource(R.drawable.brand_mark);
        mark.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable markBackground = new GradientDrawable();
        markBackground.setColor(context.getColor(R.color.icon_background));
        markBackground.setCornerRadius(dp(14));
        mark.setBackground(markBackground);
        brand.addView(mark, new LinearLayout.LayoutParams(dp(54), dp(54)));

        TextView title = new TextView(context);
        title.setText(R.string.app_name);
        title.setTextSize(sideBySide ? 34 : 28);
        title.setTextColor(context.getColor(R.color.text));
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setLineSpacing(0, 0.96f);
        LinearLayout.LayoutParams titleSize = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleSize.topMargin = dp(13);
        brand.addView(title, titleSize);

        TextView tagline = new TextView(context);
        tagline.setText(R.string.splash_phone_to_computer);
        tagline.setTextSize(15);
        tagline.setTextColor(context.getColor(R.color.text_muted));
        LinearLayout.LayoutParams taglineSize = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        taglineSize.topMargin = dp(6);
        brand.addView(tagline, taglineSize);
        artwork = new Artwork(context, density);
        if (sideBySide) {
            composition.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 3));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 7);
            size.setMarginStart(dp(14));
            composition.addView(artwork, size);
        } else {
            composition.addView(brand, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            composition.addView(artwork, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        }
    }

    void setProgress(float progress) {
        boolean artworkChanged = artwork.progress < 0.84f;
        artwork.progress = progress;
        if (artworkChanged) artwork.invalidate();
        if (progress >= 0.75f) {
            exit = smooth(phase(progress, 0.75f, 1f));
            invalidate();
        }
    }

    @Override public void draw(Canvas canvas) {
        if (exit <= 0f) {
            super.draw(canvas);
            return;
        }
        float slant = dp(54);
        float top = (getWidth() + slant * 2f) * exit - slant;
        float bottom = top - slant;
        wipe.rewind();
        wipe.moveTo(top, 0);
        wipe.lineTo(getWidth(), 0);
        wipe.lineTo(getWidth(), getHeight());
        wipe.lineTo(bottom, getHeight());
        wipe.close();
        int saved = canvas.save();
        canvas.clipPath(wipe);
        super.draw(canvas);
        canvas.restoreToCount(saved);
        edge.setAlpha(Math.round(180 * (1f - exit)));
        canvas.drawLine(top, 0, bottom, getHeight(), edge);
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    private static float phase(float value, float start, float end) {
        return Math.max(0, Math.min(1, (value - start) / (end - start)));
    }

    private static float smooth(float fraction) {
        return fraction * fraction * (3 - 2 * fraction);
    }

    private static final class Artwork extends View {
        // These points are the optical centres in the packaged artwork, as fractions of its size.
        private static final float PHONE_X = 0.195f;
        private static final float PHONE_Y = 0.34f;
        private static final float MONITOR_X = 0.724f;
        private static final float MONITOR_Y = 0.44f;
        private final Bitmap image;
        private final RectF bounds = new RectF();
        private final Path frame = new Path();
        private final Paint bitmap = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private final int outline;
        private final int accent;
        private float progress;

        Artwork(Context context, float density) {
            super(context);
            this.density = density;
            image = BitmapFactory.decodeResource(getResources(), R.drawable.startup_camera_link);
            outline = context.getColor(R.color.outline);
            accent = context.getColor(R.color.accent);
            light.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            float radius = 14 * density;
            float aspect = image != null ? (float) image.getWidth() / image.getHeight() : 2f;
            float fitWidth = Math.max(0, Math.min(width - 2f, (height - 2f) * aspect));
            float fitHeight = fitWidth / aspect;
            float left = (width - fitWidth) / 2;
            float top = (height - fitHeight) / 2;
            bounds.set(left, top, left + fitWidth, top + fitHeight);
            frame.rewind();
            frame.addRoundRect(bounds, radius, radius, Path.Direction.CW);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (bounds.isEmpty()) return;
            int saved = canvas.save();
            canvas.clipPath(frame);
            int optics = canvas.save();
            float zoom = 1.025f - 0.025f * smooth(phase(progress, 0, 0.52f));
            canvas.scale(zoom, zoom, bounds.centerX(), bounds.centerY());
            if (image != null) canvas.drawBitmap(image, null, bounds, bitmap);
            drawLink(canvas);
            canvas.restoreToCount(optics);
            canvas.restoreToCount(saved);
            light.setColor(outline);
            light.setStrokeWidth(density);
            light.setStyle(Paint.Style.STROKE);
            canvas.drawPath(frame, light);
        }

        private void drawLink(Canvas canvas) {
            float lensX = bounds.left + PHONE_X * bounds.width();
            float lensY = bounds.top + PHONE_Y * bounds.height();
            float screenX = bounds.left + MONITOR_X * bounds.width();
            float screenY = bounds.top + MONITOR_Y * bounds.height();
            light.setColor(accent);
            light.setStyle(Paint.Style.STROKE);
            light.setStrokeWidth(2 * density);
            float pulse = phase(progress, 0, 0.42f);
            light.setAlpha(Math.round(190 * (1f - pulse)));
            canvas.drawCircle(lensX, lensY, bounds.height() * (0.105f + 0.065f * pulse), light);

            float travelling = phase(progress, 0.13f, 0.73f);
            if (travelling > 0) {
                float across = smooth(travelling);
                float tipX = lensX + (screenX - lensX) * across;
                float tipY = lensY + (screenY - lensY) * across;
                float tailX = Math.max(lensX, tipX - bounds.width() * 0.14f);
                float tailY = lensY + (screenY - lensY) * (tailX - lensX) / (screenX - lensX);
                light.setAlpha(Math.round(230 * (1 - phase(progress, 0.71f, 0.82f))));
                light.setStrokeWidth(2.4f * density);
                canvas.drawLine(tailX, tailY, tipX, tipY, light);
                light.setStyle(Paint.Style.FILL);
                canvas.drawCircle(tipX, tipY, 3.2f * density, light);
                light.setStyle(Paint.Style.STROKE);
            }

            float lock = smooth(phase(progress, 0.44f, 0.72f));
            if (lock > 0) {
                light.setAlpha(Math.round(lock * 245));
                light.setStrokeWidth(2.1f * density);
                float halfSize = bounds.height() * (0.20f - 0.047f * lock);
                float corner = Math.min(17 * density, halfSize / 2);
                focusCorner(canvas, screenX - halfSize, screenY - halfSize, corner, corner);
                focusCorner(canvas, screenX + halfSize, screenY - halfSize, -corner, corner);
                focusCorner(canvas, screenX - halfSize, screenY + halfSize, corner, -corner);
                focusCorner(canvas, screenX + halfSize, screenY + halfSize, -corner, -corner);
            }
        }

        private void focusCorner(Canvas canvas, float x, float y, float horizontal, float vertical) {
            canvas.drawLine(x, y, x + horizontal, y, light);
            canvas.drawLine(x, y, x, y + vertical, light);
        }
    }
}
