package com.droidwebcam;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.TextView;

final class SplashScene extends FrameLayout {
    private final CameraTransfer artwork;
    private final TextView title;

    SplashScene(Context context) {
        super(context);
        setTag("launch-splash");
        setBackgroundColor(context.getColor(R.color.background));

        artwork = new CameraTransfer(context);
        addView(artwork, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        title = new TextView(context);
        title.setText(R.string.app_name);
        title.setTextColor(context.getColor(R.color.text));
        title.setTextSize(21);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int margin = Math.round(20 * getResources().getDisplayMetrics().density);
        LayoutParams titleLayout = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        titleLayout.setMargins(margin, margin, margin, margin);
        addView(title, titleLayout);
        setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = Build.VERSION.SDK_INT >= 30
                    ? insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())
                    : Insets.of(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
    }

    void setProgress(float progress) {
        artwork.progress = progress;
        artwork.invalidate();
        float handoff = ease(progress, 0.83f, 1f);
        setAlpha(1f - handoff);
        title.setTranslationY(-title.getHeight() * 0.3f * handoff);
    }

    private static float ease(float value, float start, float end) {
        float fraction = Math.max(0, Math.min(1, (value - start) / (end - start)));
        return fraction * fraction * (3 - 2 * fraction);
    }

    private static float lerp(float start, float end, float fraction) {
        return start + (end - start) * fraction;
    }

    private static final class CameraTransfer extends View {
        private static final float STAGE_WIDTH = 920;
        private static final float STAGE_HEIGHT = 480;
        private static final int GLASS = 0xff091522;
        private static final int SILVER = 0xff9fbedb;
        private static final int AMBER = 0xffffce9c;
        private static final RectF PHONE = new RectF(-83, -174, 83, 174);
        // The optical center in the cropped phone artwork, in the same units as PHONE.
        private static final float LENS_X = 37;
        private static final float LENS_Y = -102;
        private static final RectF BEZEL = new RectF(-208, -120, 208, 122);
        private static final RectF DISPLAY = new RectF(-199, -111, 199, 113);
        private static final float[] TRAIL = {0.24f, 0.14f, 0.07f};

        private final Bitmap phone;
        private final Bitmap photograph;
        private final Bitmap softPhotograph;
        private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint backdrop = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF aperture = new RectF();
        private final Shader metal = new LinearGradient(0, -120, 0, 166,
                new int[] {0xff536981, 0xff273b50, 0xff435970},
                new float[] {0f, 0.66f, 1f}, Shader.TileMode.CLAMP);
        private float progress;
        private float lensX;
        private float lensY;
        private float monitorX;
        private float monitorY;
        private float stageScale;
        private float stageLeft;
        private float stageTop;

        CameraTransfer(Context context) {
            super(context);
            phone = BitmapFactory.decodeResource(getResources(), R.drawable.startup_camera_phone);
            photograph = BitmapFactory.decodeResource(getResources(), R.drawable.startup_camera_frame);
            softPhotograph = Bitmap.createScaledBitmap(photograph, 28, 16, true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            stageScale = Math.min(width / STAGE_WIDTH, height / STAGE_HEIGHT);
            stageLeft = (width - STAGE_WIDTH * stageScale) / 2f;
            stageTop = (height - STAGE_HEIGHT * stageScale) / 2f;
            if (width > 0) {
                backdrop.setShader(new RadialGradient(width * 0.58f, height * 0.56f, width * 0.54f,
                        new int[] {getContext().getColor(R.color.splash_glow),
                                getContext().getColor(R.color.splash_midtone),
                                getContext().getColor(R.color.background)},
                        new float[] {0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawRect(0, 0, getWidth(), getHeight(), backdrop);
            int saved = canvas.save();
            canvas.translate(stageLeft, stageTop);
            canvas.scale(stageScale, stageScale);

            float lift = ease(progress, 0f, 0.26f);
            float recoil = ease(progress, 0.27f, 0.65f);
            float handoff = ease(progress, 0.83f, 1f);
            float arrive = ease(progress, 0.27f, 0.65f);
            monitorX = 686 - 55 * arrive - 64 * handoff;
            monitorY = 228 - 12 * arrive + 12 * handoff;
            float monitorScale = 0.79f + 0.24f * arrive + 0.22f * handoff;
            drawMonitor(canvas, monitorScale);

            float phoneX = 174 + 91 * lift - 65 * recoil - 27 * handoff;
            float phoneY = 261 + 14 * lift + 17 * recoil + 20 * handoff;
            float phoneScale = 0.85f + 0.30f * lift - 0.37f * recoil;
            float turn = -17 + 22 * lift - 18 * recoil;
            drawPhone(canvas, phoneX, phoneY, phoneScale, turn);
            drawTransfer(canvas);
            canvas.restoreToCount(saved);
        }

        private void drawPhone(Canvas canvas, float x, float y, float scale, float turn) {
            double radians = Math.toRadians(turn);
            lensX = x + scale * (float) (LENS_X * Math.cos(radians) - LENS_Y * Math.sin(radians));
            lensY = y + scale * (float) (LENS_X * Math.sin(radians) + LENS_Y * Math.cos(radians));
            int saved = canvas.save();
            canvas.translate(x, y);
            canvas.rotate(turn);
            canvas.scale(scale, scale);
            canvas.drawBitmap(phone, null, PHONE, image);
            float iris = ease(progress, 0.025f, 0.22f) * (1f - ease(progress, 0.25f, 0.43f));
            if (iris > 0f) {
                float radius = 4 + 19 * iris;
                clip.rewind();
                clip.addCircle(LENS_X, LENS_Y, radius, Path.Direction.CW);
                int lens = canvas.save();
                canvas.clipPath(clip);
                aperture.set(LENS_X - radius * 1.78f, LENS_Y - radius,
                        LENS_X + radius * 1.78f, LENS_Y + radius);
                image.setAlpha(Math.round(230 * iris));
                canvas.drawBitmap(photograph, null, aperture, image);
                image.setAlpha(255);
                canvas.restoreToCount(lens);
                stroke(AMBER, 2, iris);
                canvas.drawCircle(LENS_X, LENS_Y, radius, ink);
            }
            canvas.restoreToCount(saved);
        }

        private void drawMonitor(Canvas canvas, float scale) {
            int saved = canvas.save();
            canvas.translate(monitorX, monitorY);
            canvas.scale(scale, scale);

            ink.setStyle(Paint.Style.FILL);
            ink.setColor(SILVER);
            ink.setShader(metal);
            canvas.drawRoundRect(-23, 110, 23, 166, 6, 6, ink);
            canvas.drawRoundRect(-81, 164, 81, 172, 4, 4, ink);
            canvas.drawRoundRect(BEZEL, 14, 14, ink);
            ink.setShader(null);
            stroke(SILVER, 1.4f, 0.52f);
            canvas.drawRoundRect(BEZEL, 14, 14, ink);
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(GLASS);
            canvas.drawRoundRect(DISPLAY, 8, 8, ink);

            float reveal = ease(progress, 0.58f, 0.76f);
            float focus = ease(progress, 0.64f, 0.81f);
            if (reveal > 0f) {
                clip.rewind();
                clip.addRoundRect(DISPLAY, 8, 8, Path.Direction.CW);
                int screen = canvas.save();
                canvas.clipPath(clip);
                canvas.clipRect(DISPLAY.left * reveal, DISPLAY.top * reveal,
                        DISPLAY.right * reveal, DISPLAY.bottom * reveal);
                if (focus < 1f) canvas.drawBitmap(softPhotograph, null, DISPLAY, image);
                image.setAlpha(Math.round(255 * focus));
                canvas.drawBitmap(photograph, null, DISPLAY, image);
                image.setAlpha(255);
                canvas.restoreToCount(screen);
            }

            float searching = ease(progress, 0.39f, 0.50f);
            float marks = searching * (1f - ease(progress, 0.85f, 0.97f));
            if (marks > 0f) {
                float halfWidth = lerp(103, 71, focus);
                float halfHeight = lerp(60, 39, focus);
                stroke(SILVER, 4f, marks * (1 - focus));
                drawCorners(canvas, halfWidth, halfHeight);
                stroke(AMBER, 3f, marks * focus);
                drawCorners(canvas, halfWidth, halfHeight);
            }
            canvas.restoreToCount(saved);
        }

        private void drawTransfer(Canvas canvas) {
            if (progress < 0.23f || progress >= 0.68f) return;
            float flight = ease(progress, 0.23f, 0.66f);
            float opacity = ease(progress, 0.23f, 0.29f) * (1 - ease(progress, 0.60f, 0.68f));
            for (float delay : TRAIL) {
                float position = Math.max(0f, flight - delay);
                placeFrame(canvas, position, opacity * 0.42f, false);
            }
            placeFrame(canvas, flight, opacity, true);
        }

        private void placeFrame(Canvas canvas, float position, float opacity, boolean filled) {
            float x = lerp(lensX, monitorX, position);
            float arc = (float) Math.sin(position * Math.PI);
            float y = lerp(lensY, monitorY, position) - 74 * arc;
            float halfWidth = lerp(25, 115, position);
            float halfHeight = halfWidth * 0.5625f;

            int saved = canvas.save();
            canvas.translate(x, y);
            canvas.rotate(-16 * (1 - position) + 10 * arc);
            aperture.set(-halfWidth, -halfHeight, halfWidth, halfHeight);
            if (filled) {
                clip.rewind();
                clip.addRoundRect(aperture, 7, 7, Path.Direction.CW);
                int frame = canvas.save();
                canvas.clipPath(clip);
                image.setAlpha(Math.round(255 * opacity));
                canvas.drawBitmap(photograph, null, aperture, image);
                image.setAlpha(255);
                canvas.restoreToCount(frame);
            }
            stroke(filled ? AMBER : SILVER, filled ? 3f : 2f, opacity);
            canvas.drawRoundRect(aperture, 7, 7, ink);
            canvas.restoreToCount(saved);
        }

        private void drawCorners(Canvas canvas, float x, float y) {
            clip.rewind();
            corner(-x, -y, 19, 13);
            corner(x, -y, -19, 13);
            corner(-x, y, 19, -13);
            corner(x, y, -19, -13);
            canvas.drawPath(clip, ink);
        }

        private void corner(float x, float y, float horizontal, float vertical) {
            clip.moveTo(x, y + vertical);
            clip.lineTo(x, y);
            clip.lineTo(x + horizontal, y);
        }

        private void stroke(int color, float width, float opacity) {
            ink.setColor(color);
            ink.setAlpha(Math.round(255 * opacity));
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(width);
        }
    }
}
