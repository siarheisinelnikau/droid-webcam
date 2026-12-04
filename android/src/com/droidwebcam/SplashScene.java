package com.droidwebcam;

import static com.droidwebcam.SplashTimeline.Easing;
import static com.droidwebcam.SplashTimeline.charge;
import static com.droidwebcam.SplashTimeline.clamp;
import static com.droidwebcam.SplashTimeline.ease;
import static com.droidwebcam.SplashTimeline.lerp;
import static com.droidwebcam.SplashTimeline.span;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowInsets;
import java.util.function.Consumer;

/**
 * The startup splash: a steel phone camera that opens its aperture and goes live.
 *
 * <p>The phone rises with its lens closed. Inside the steel lens ring seven aperture blades turn open, a glint
 * crosses the glass and the REC dot lights in the accent. Wi-Fi arcs leave the phone one after another toward a
 * small steel monitor that has slid out from behind it, and the monitor comes on like a picture tube with the live
 * picture. The steel charges from the lens outward and two rings leave the lens. Under the name a focus scale draws
 * out from the centre and its marker settles on the subject. The mark then flies past the viewer as the iris opens
 * from the lens onto the app.
 */
final class SplashScene extends View {
    /** The corner lights of the family; the accent is kept for the moment the camera goes live. */
    private static final int COOL_LIGHT = 0xFFB5CFFF;
    private static final int WARM_LIGHT = 0xFFE1C992;
    private static final float CHARGE_DEPTH = .82f;
    /** How much the mark grows as it flies past the viewer. */
    private static final float FLIGHT = .32f;
    /** The share of the iris that is solid; the rest is a soft edge. */
    private static final float IRIS_CLEAR = .68f;
    /** How bright the monitor stays once it is on; the charge lights it fully for a moment. */
    private static final float SCREEN_ON = .74f;

    // The mark in its own units: 168 wide and 100 tall, the phone on the left and the monitor on the right.
    private static final float WIDTH = 168f;
    private static final float HEIGHT = 100f;
    private static final RectF PHONE = new RectF(6f, 2f, 54f, 98f);
    private static final float PHONE_RADIUS = 9.5f;
    private static final float FRAME = 2.3f;
    private static final float LENS_X = 30f;
    private static final float LENS_Y = 30f;
    private static final float RING_OUTER = 17f;
    private static final float RING_INNER = 14.4f;
    private static final float BARREL = 13.3f;
    private static final float GLASS = 12.1f;
    private static final float REC_X = 30f;
    private static final float REC_Y = 58f;
    private static final float REC_RADIUS = 2.3f;
    private static final int BLADES = 7;
    private static final float APERTURE_CLOSED = .45f;
    private static final float APERTURE_WIDE = 9.4f;
    /** How far the blades turn while they open, in degrees. */
    private static final float BLADE_TURN = 52f;
    private static final float WAVE_X = 63.5f;
    private static final float WAVE_Y = 50f;
    private static final float DOT_RADIUS = 2.1f;
    private static final float[] WAVE_RADII = {7.6f, 13.6f, 19.6f};
    private static final float[] WAVE_WIDTHS = {2.6f, 2.4f, 2.2f};
    private static final float[] WAVE_OPACITY = {1f, .9f, .78f};
    private static final float WAVE_HALF_SWEEP = 42f;
    private static final RectF BEZEL = new RectF(90f, 26f, 162f, 74f);
    private static final float BEZEL_RADIUS = 5f;
    private static final RectF SCREEN = new RectF(93f, 29f, 159f, 71f);
    private static final float SCREEN_RADIUS = 2.4f;
    private static final RectF NECK = new RectF(122.4f, 73f, 129.6f, 92.5f);
    private static final RectF FOOT = new RectF(109f, 91.6f, 143f, 96.4f);
    private static final float MONITOR_X = 126f;
    private static final float MONITOR_SLIDE = 40f;
    /** Focus distances in metres for the ticks of the focus scale; the last one stands for infinity. */
    private static final float[] DISTANCES = {
        .3f, .325f, .35f, .375f, .4f, .45f, .5f, .55f, .6f, .7f, .8f, .9f, 1f, 1.2f, 1.5f, 2f, 3f, 5f, 10f, 0f};
    private static final float NEAREST = .3f;
    /** Where the marker starts and where it settles on the scale, as shares of its length. */
    private static final float FOCUS_FROM = .08f;
    private static final float FOCUS_AT = .5f;
    /** Room around each raster for antialiased edges and shadows, in mark units. */
    private static final float LAYER_MARGIN = 2f;
    /** Rasters are drawn finer than the mark, which grows as it flies past the viewer. */
    private static final float LAYER_DETAIL = 1.3f;

    private final float density;
    private final boolean lightTheme;
    private final String title;
    private final String caption;
    private final int backdrop;
    private final int accent;
    private final int text;
    private final int muted;
    private final int shade;
    private final int body;
    private final int light;
    private final int signal;
    private final int glowCore;
    private final int glowEdge;
    private final int chargeTint;
    private final ColorFilter charged;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint plain = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint captionPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();
    private final Matrix irisMatrix = new Matrix();
    private final Path path = new Path();
    private final Path blade = new Path();
    private final Path glassCircle = new Path();
    private final Path phoneBody = new Path();
    private final Path monitorBody = new Path();
    private final Path screen = new Path();
    private final Path person = new Path();
    private final Path infinity = new Path();
    private final float[] apertureX = new float[BLADES];
    private final float[] apertureY = new float[BLADES];
    private float bladeDx;
    private float bladeDy;
    private float bladeNx;
    private float bladeNy;
    private final Shader[] waveShaders = new Shader[WAVE_RADII.length];
    private final Shader glintShader;
    private final Shader lensGlintShader;
    private final Shader bladeDepth;
    private final Shader ballShader;
    private final Shader screenLight;
    private final Shader iris;

    private Bitmap phoneLayer;
    private Bitmap glassLayer;
    private Bitmap apertureLayer;
    private Canvas apertureCanvas;
    private float apertureDrawn = -1f;
    private float layerScale;
    private Bitmap monitorLayer;
    private Shader coolLight;
    private Shader warmShade;
    private Shader ambient;
    private Shader chargeGlow;
    private Shader monitorGlow;
    private Shader recGlow;
    private Shader shadow;
    private Shader rule;
    private Shader markerGlow;

    private int left;
    private int top;
    private int right;
    private int bottom;
    private float markHeight;
    private float markScale;
    private float markLeft;
    private float markTop;
    private float centerX;
    private float lensX;
    private float lensY;
    private float titleTop;
    private float baselineY;
    private float captionTop;
    private float ruleWidth;
    private float glowRadius;
    private float irisReach;
    private float titleAscent;
    private float captionAscent;
    private String shownTitle = "";
    private String shownCaption = "";
    private float titleWidth;
    private float captionWidth;

    private boolean playing;
    private float time;
    private float skipped;

    SplashScene(Context context) {
        super(context);
        setTag("launch-splash");
        density = getResources().getDisplayMetrics().density;
        lightTheme = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_NO;
        title = context.getString(R.string.app_name);
        caption = context.getString(R.string.splash_caption);

        backdrop = context.getColor(R.color.background);
        accent = context.getColor(R.color.accent);
        text = context.getColor(R.color.text);
        muted = context.getColor(R.color.text_muted);
        int steel = mix(muted, context.getColor(R.color.outline), .30f);
        if (lightTheme) {
            // On the light surface the steel is darker and carries a little of the accent.
            shade = mix(mix(steel, text, .62f), accent, .14f);
            body = mix(mix(steel, backdrop, .30f), accent, .06f);
            light = mix(steel, Color.WHITE, .90f);
            signal = mix(accent, 0xFF3F8EF0, .55f);
            glowCore = mix(backdrop, Color.WHITE, .85f);
            glowEdge = alpha(mix(backdrop, Color.WHITE, .45f), .64f);
            chargeTint = mix(accent, Color.WHITE, .38f);
        } else {
            shade = mix(mix(steel, backdrop, .78f), accent, .12f);
            body = mix(steel, backdrop, .32f);
            light = mix(steel, Color.WHITE, .86f);
            signal = accent;
            glowCore = mix(backdrop, accent, .30f);
            glowEdge = alpha(mix(backdrop, accent, .13f), .64f);
            chargeTint = accent;
        }
        // Multiplying by the accent keeps the bevels and shadows of the steel while it takes the accent color.
        charged = new LightingColorFilter(chargeTint & 0xFFFFFF, 0);

        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        titlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titlePaint.setTextSize(sp(24));
        titlePaint.setLetterSpacing(.067f);
        captionPaint.setTextSize(sp(14));
        captionPaint.setLetterSpacing(.043f);

        phoneBody.addRoundRect(PHONE, PHONE_RADIUS, PHONE_RADIUS, Path.Direction.CW);
        glassCircle.addCircle(LENS_X, LENS_Y, GLASS, Path.Direction.CW);
        monitorBody.addRoundRect(BEZEL, BEZEL_RADIUS, BEZEL_RADIUS, Path.Direction.CW);
        monitorBody.addRoundRect(NECK, 1.2f, 1.2f, Path.Direction.CW);
        monitorBody.addRoundRect(FOOT, 2.4f, 2.4f, Path.Direction.CW);
        screen.addRoundRect(SCREEN, SCREEN_RADIUS, SCREEN_RADIUS, Path.Direction.CW);
        buildPerson();

        for (int i = 0; i < WAVE_RADII.length; i++) {
            float reach = WAVE_RADII[i] * .7f;
            waveShaders[i] = new LinearGradient(0f, WAVE_Y - reach, 0f, WAVE_Y + reach,
                    new int[] {tone(.97f), tone(.70f), tone(.38f), tone(.66f), tone(.92f)},
                    new float[] {0f, .30f, .50f, .70f, 1f}, Shader.TileMode.CLAMP);
        }
        glintShader = new LinearGradient(0f, 0f, 30f, -17f,
                new int[] {Color.TRANSPARENT, mix(Color.WHITE, accent, .10f), Color.TRANSPARENT}, null,
                Shader.TileMode.CLAMP);
        lensGlintShader = new LinearGradient(-4f, 4f, 4f, -4f,
                new int[] {Color.TRANSPARENT, alpha(Color.WHITE, .20f), alpha(Color.WHITE, .85f),
                        alpha(Color.WHITE, .20f), Color.TRANSPARENT},
                new float[] {0f, .35f, .5f, .65f, 1f}, Shader.TileMode.CLAMP);
        // The blades sink into the barrel: darker toward the rim of the glass.
        bladeDepth = new RadialGradient(LENS_X, LENS_Y, GLASS,
                new int[] {alpha(Color.BLACK, 0f), alpha(Color.BLACK, 0f), alpha(Color.BLACK, .42f)},
                new float[] {0f, .55f, 1f}, Shader.TileMode.CLAMP);
        ballShader = new RadialGradient(WAVE_X - .8f, WAVE_Y - .9f, DOT_RADIUS * 1.5f,
                new int[] {tone(1f), tone(.66f), tone(.16f)}, new float[] {0f, .55f, 1f}, Shader.TileMode.CLAMP);
        int lit = lightTheme ? mix(accent, Color.WHITE, .25f) : accent;
        screenLight = new RadialGradient(MONITOR_X, SCREEN.centerY() - 4f, SCREEN.width() * .62f,
                new int[] {mix(lit, Color.WHITE, .30f), lit, mix(lit, Color.BLACK, .45f)},
                new float[] {0f, .45f, 1f}, Shader.TileMode.CLAMP);
        iris = new RadialGradient(0f, 0f, 1f, new int[] {alpha(backdrop, 0f), alpha(backdrop, 0f), backdrop},
                new float[] {0f, IRIS_CLEAR, 1f}, Shader.TileMode.CLAMP);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    /** A head and shoulders on the monitor: the picture a webcam sends. */
    private void buildPerson() {
        float x = MONITOR_X;
        person.addCircle(x, 45.5f, 7.2f, Path.Direction.CW);
        person.moveTo(x - 19f, SCREEN.bottom + 1f);
        person.cubicTo(x - 18.5f, 60f, x - 12f, 56.2f, x, 56.2f);
        person.cubicTo(x + 12f, 56.2f, x + 18.5f, 60f, x + 19f, SCREEN.bottom + 1f);
        person.close();
        person.setFillType(Path.FillType.WINDING);
    }

    /** Shows the intro at {@code millis} of its timeline with a skip that has run {@code skipped} of the ending. */
    void show(float millis, float skipped) {
        playing = true;
        time = millis;
        this.skipped = skipped;
        invalidate();
    }

    /** Covers the window with the backdrop until the first frame is on screen. */
    void hold() {
        playing = false;
        invalidate();
    }

    /** The lens centre, where the rings leave and the iris opens, in this view's coordinates. */
    float focusX() {
        return lensX;
    }

    float focusY() {
        return lensY;
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        Insets safe = Build.VERSION.SDK_INT >= 30
                ? insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout())
                : Insets.of(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
        if (safe.left != left || safe.top != top || safe.right != right || safe.bottom != bottom) {
            left = safe.left;
            top = safe.top;
            right = safe.right;
            bottom = safe.bottom;
            arrange(getWidth(), getHeight());
            invalidate();
        }
        return insets;
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        arrange(width, height);
    }

    private void arrange(int width, int height) {
        if (width <= 0 || height <= 0) return;
        float roomWidth = Math.max(1f, width - left - right);
        float roomHeight = Math.max(1f, height - top - bottom);
        float maxText = Math.max(0f, roomWidth - dp(32));
        shownTitle = TextUtils.ellipsize(title, titlePaint, maxText, TextUtils.TruncateAt.END).toString();
        shownCaption = TextUtils.ellipsize(caption, captionPaint, maxText, TextUtils.TruncateAt.END).toString();
        titleWidth = titlePaint.measureText(shownTitle);
        captionWidth = captionPaint.measureText(shownCaption);
        Paint.FontMetrics titleMetrics = titlePaint.getFontMetrics();
        Paint.FontMetrics captionMetrics = captionPaint.getFontMetrics();
        titleAscent = titleMetrics.ascent;
        captionAscent = captionMetrics.ascent;
        float titleHeight = titleMetrics.descent - titleMetrics.ascent;
        float captionHeight = captionMetrics.descent - captionMetrics.ascent;

        markHeight = Math.min(dp(150), Math.min(roomHeight * .40f, roomWidth * .80f * HEIGHT / WIDTH));
        markScale = markHeight / HEIGHT;
        float block = markHeight + dp(18) + titleHeight + dp(20) + dp(12) + captionHeight;
        centerX = left + roomWidth / 2f;
        markTop = top + Math.max(0f, (roomHeight - block) / 2f);
        markLeft = centerX - WIDTH * markScale / 2f;
        titleTop = markTop + markHeight + dp(18);
        baselineY = titleTop + titleHeight + dp(20);
        captionTop = baselineY + dp(12);
        ruleWidth = Math.min(Math.max(Math.max(titleWidth, captionWidth) * 1.1f, dp(220)), maxText);
        lensX = markLeft + LENS_X * markScale;
        lensY = markTop + LENS_Y * markScale;
        glowRadius = Math.max(1f, markHeight * 1.25f);
        irisReach = (float) Math.max(Math.max(Math.hypot(lensX, lensY), Math.hypot(width - lensX, lensY)),
                Math.max(Math.hypot(lensX, height - lensY), Math.hypot(width - lensX, height - lensY)));
        // Insets change while the window turns and its bars settle; the rasters only depend on the size of the mark.
        float detail = Math.min(markScale * LAYER_DETAIL, 8f);
        if (detail > 0f && Math.abs(detail - layerScale) > layerScale * .02f) {
            layerScale = detail;
            buildLayers(detail);
        }

        float shortEdge = Math.max(1f, Math.min(width, height));
        coolLight = new RadialGradient(width * .94f, height * .06f, shortEdge * 1.1f,
                new int[] {alpha(COOL_LIGHT, .09f), alpha(COOL_LIGHT, .025f), alpha(COOL_LIGHT, 0f)}, null,
                Shader.TileMode.CLAMP);
        warmShade = new RadialGradient(width * .03f, height * .98f, shortEdge * .85f,
                new int[] {alpha(WARM_LIGHT, .035f), alpha(WARM_LIGHT, 0f)}, null, Shader.TileMode.CLAMP);
        ambient = new RadialGradient(0f, 0f, 1f, new int[] {glowCore, glowEdge, Color.TRANSPARENT}, null,
                Shader.TileMode.CLAMP);
        chargeGlow = new RadialGradient(lensX, lensY, glowRadius * .9f,
                new int[] {alpha(signal, .42f), alpha(signal, .12f), alpha(signal, 0f)}, new float[] {0f, .45f, 1f},
                Shader.TileMode.CLAMP);
        monitorGlow = new RadialGradient(markLeft + MONITOR_X * markScale, markTop + SCREEN.centerY() * markScale,
                glowRadius * .75f, new int[] {alpha(signal, .30f), alpha(signal, .08f), alpha(signal, 0f)},
                new float[] {0f, .45f, 1f}, Shader.TileMode.CLAMP);
        recGlow = new RadialGradient(REC_X, REC_Y, 8f,
                new int[] {alpha(signal, .65f), alpha(signal, .18f), alpha(signal, 0f)}, new float[] {0f, .35f, 1f},
                Shader.TileMode.CLAMP);
        shadow = new RadialGradient(0f, 0f, 1f,
                new int[] {alpha(Color.BLACK, lightTheme ? .28f : .62f), Color.TRANSPARENT}, null,
                Shader.TileMode.CLAMP);
        rule = new LinearGradient(centerX - ruleWidth / 2f, 0f, centerX + ruleWidth / 2f, 0f,
                new int[] {alpha(signal, 0f), signal, alpha(signal, 0f)}, null, Shader.TileMode.CLAMP);
        markerGlow = new RadialGradient(0f, 0f, dp(16),
                new int[] {alpha(signal, .45f), alpha(signal, 0f)}, null, Shader.TileMode.CLAMP);
        buildInfinity();
    }

    /** The infinity mark at the far end of the focus scale. */
    private void buildInfinity() {
        infinity.rewind();
        float w = dp(3.4f);
        float h = dp(2.2f);
        infinity.moveTo(0f, 0f);
        infinity.cubicTo(w * .55f, -h, w, -h, w, 0f);
        infinity.cubicTo(w, h, w * .55f, h, 0f, 0f);
        infinity.cubicTo(-w * .55f, -h, -w, -h, -w, 0f);
        infinity.cubicTo(-w, h, -w * .55f, h, 0f, 0f);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (markScale <= 0f) {
            canvas.drawColor(backdrop);
            return;
        }
        if (!playing) {
            // Drawn once under the opaque backdrop while the first frame is prepared, so that the first visible
            // frames do not pay for shaders, paths and text.
            drawIntro(canvas, SplashTimeline.WARM, 0f, 0f, 1f);
            canvas.drawColor(backdrop);
            return;
        }
        float t = time;
        float open = SplashTimeline.open(t, skipped);
        drawBackdrop(canvas, open);
        drawIntro(canvas, t, SplashTimeline.leave(t, skipped), SplashTimeline.textLeave(t, skipped), 1f - open);
    }

    /** The backdrop around a soft round opening at the lens: {@code hole} 0 covers the app, 1 shows it all. */
    private void drawBackdrop(Canvas canvas, float hole) {
        if (hole >= 1f) return;
        plain.setShader(null);
        plain.setColor(backdrop);
        if (hole > 0f) {
            float radius = Math.max(1f, irisReach * hole / IRIS_CLEAR);
            irisMatrix.setScale(radius, radius);
            irisMatrix.postTranslate(lensX, lensY);
            iris.setLocalMatrix(irisMatrix);
            plain.setShader(iris);
        }
        canvas.drawRect(0, 0, getWidth(), getHeight(), plain);
        plain.setShader(null);
    }

    /**
     * The mark, the name and the corner lights at intro time {@code t}. {@code leave} runs the exit of the mark,
     * {@code textLeave} the fade of the text, and {@code lights} dims the corner lights while the app shows.
     */
    private void drawIntro(Canvas canvas, float t, float leave, float textLeave, float lights) {
        if (t <= SplashTimeline.BODY_START) return;
        float out = 1f - Easing.STANDARD.at(leave);
        if (out <= 0f) return;
        float reveal = ease(t, SplashTimeline.BODY_START, SplashTimeline.BODY_VISIBLE);
        float lensCharge = charge(t, 0f);
        float power = ease(t, SplashTimeline.POWER_START, SplashTimeline.POWER_FULL);

        fill.setColorFilter(null);
        fill.setShader(coolLight);
        fill.setAlpha(alpha255(reveal * out * lights));
        canvas.drawRect(0, 0, getWidth(), getHeight(), fill);
        fill.setShader(warmShade);
        canvas.drawRect(0, 0, getWidth(), getHeight(), fill);

        canvas.save();
        // The mark leaves by flying past the viewer from the lens, faster as it goes, while it fades.
        float flight = 1f + FLIGHT * Easing.ACCELERATE.at(leave);
        canvas.scale(flight, flight, lensX, lensY);

        float haloX = markLeft + WIDTH / 2f * markScale;
        float haloY = markTop + HEIGHT / 2f * markScale;
        canvas.save();
        canvas.translate(haloX, haloY);
        canvas.scale(glowRadius * 1.45f, glowRadius);
        fill.setShader(ambient);
        fill.setAlpha(alpha255(reveal * out));
        canvas.drawCircle(0f, 0f, 1f, fill);
        canvas.restore();
        float monitorCharge = charge(t, 4f * SplashTimeline.CHARGE_STAGGER);
        float screenGlow = Math.max(monitorCharge, power * .5f);
        if (screenGlow > 0f) {
            fill.setShader(monitorGlow);
            fill.setAlpha(alpha255(screenGlow * out));
            canvas.drawCircle(markLeft + MONITOR_X * markScale, markTop + SCREEN.centerY() * markScale,
                    glowRadius * .75f, fill);
        }
        if (lensCharge > 0f) {
            fill.setShader(chargeGlow);
            fill.setAlpha(alpha255(lensCharge * out));
            canvas.drawCircle(lensX, lensY, glowRadius * .9f, fill);
        }
        drawPulse(canvas, span(t, SplashTimeline.PULSE_START,
                SplashTimeline.PULSE_START + SplashTimeline.PULSE_LENGTH), out);
        drawPulse(canvas, span(t, SplashTimeline.PULSE_SECOND,
                SplashTimeline.PULSE_SECOND + SplashTimeline.PULSE_LENGTH), out * .7f);

        canvas.save();
        canvas.translate(markLeft, markTop + dp(6) * (1f - reveal));
        canvas.scale(markScale, markScale);
        float glint = t >= SplashTimeline.GLINT_START && t <= SplashTimeline.GLINT_END
                ? -60f + (WIDTH + 100f) * span(t, SplashTimeline.GLINT_START, SplashTimeline.GLINT_END) : Float.NaN;
        drawMonitor(canvas, t, out, power, glint);
        drawWaves(canvas, t, out, glint);
        if (reveal > 0f) drawPhone(canvas, t, reveal * out, lensCharge, glint);
        canvas.restore();
        canvas.restore();

        float words = out * (1f - Easing.STANDARD.at(textLeave));
        if (words <= 0f) return;
        float titleAlpha = ease(t, SplashTimeline.TITLE_START, SplashTimeline.TITLE_VISIBLE);
        if (titleAlpha > 0f) {
            titlePaint.setColor(mix(text, signal, lensCharge * .85f));
            titlePaint.setAlpha(alpha255(titleAlpha * words));
            canvas.drawText(shownTitle, centerX - titleWidth / 2f,
                    titleTop + dp(6) * (1f - titleAlpha) - titleAscent, titlePaint);
        }
        drawFocusScale(canvas, t, lensCharge, words);
        float captionAlpha = ease(t, SplashTimeline.CAPTION_START, SplashTimeline.CAPTION_VISIBLE);
        if (captionAlpha > 0f) {
            captionPaint.setColor(muted);
            captionPaint.setAlpha(alpha255(captionAlpha * words));
            canvas.drawText(shownCaption, centerX - captionWidth / 2f,
                    captionTop + dp(6) * (1f - captionAlpha) - captionAscent, captionPaint);
        }
    }

    /** A ring that leaves the lens and fades. */
    private void drawPulse(Canvas canvas, float pulse, float out) {
        if (pulse <= 0f || pulse >= 1f) return;
        float fade = (1f - pulse) * (1f - pulse);
        stroke.setShader(null);
        stroke.setColorFilter(null);
        stroke.setStrokeWidth(dp(1.5f));
        stroke.setColor(alpha(signal, .5f * fade * out));
        canvas.drawCircle(lensX, lensY,
                RING_OUTER * markScale + markHeight * (.04f + 1.05f * Easing.STANDARD.at(pulse)), stroke);
    }

    /** The phone: its steel body, the lens with the aperture, the glint on the glass and the REC dot. */
    private void drawPhone(Canvas canvas, float t, float opacity, float charge, float glint) {
        if (phoneLayer == null) return;
        canvas.save();
        float rise = .9f + .1f * ease(t, SplashTimeline.BODY_START, SplashTimeline.BODY_VISIBLE);
        canvas.scale(rise, rise, PHONE.centerX(), PHONE.bottom);
        shadowUnder(canvas, PHONE.centerX(), PHONE.bottom + .6f, 27f, 2.4f, opacity);
        layerBounds(PHONE, rect);
        paintLayer(canvas, phoneLayer, rect, opacity, null);
        // Stop short of a full tint so the bevels of the steel stay readable under the accent.
        if (charge > 0f) paintLayer(canvas, phoneLayer, rect, opacity * charge * CHARGE_DEPTH, charged);
        if (!Float.isNaN(glint)) {
            fill.setColorFilter(null);
            fill.setShader(glint(glint));
            fill.setAlpha(alpha255((.62f - .30f * charge) * opacity));
            canvas.drawPath(phoneBody, fill);
            fill.setShader(null);
        }

        rect.set(LENS_X - GLASS - LAYER_MARGIN, LENS_Y - GLASS - LAYER_MARGIN,
                LENS_X + GLASS + LAYER_MARGIN, LENS_Y + GLASS + LAYER_MARGIN);
        paintLayer(canvas, glassLayer, rect, opacity, null);
        drawAperture(canvas, t, opacity, charge);
        float crossing = span(t, SplashTimeline.LENS_GLINT_START, SplashTimeline.LENS_GLINT_END);
        if (crossing > 0f && crossing < 1f) {
            float travel = lerp(-GLASS * 1.5f, GLASS * 1.5f, Easing.STANDARD.at(crossing));
            matrix.setTranslate(LENS_X + travel * .7071f, LENS_Y + travel * .7071f);
            lensGlintShader.setLocalMatrix(matrix);
            fill.setColorFilter(null);
            fill.setShader(lensGlintShader);
            fill.setAlpha(alpha255(opacity * (float) Math.sin(Math.PI * crossing)));
            canvas.drawCircle(LENS_X, LENS_Y, GLASS, fill);
            fill.setShader(null);
        }
        drawRec(canvas, t, opacity, charge);
        canvas.restore();
    }

    /**
     * Seven blades that turn open from a pinhole to a wide aperture. Each blade covers everything beyond one side of
     * the opening, from its corner onward, and lies over the blade before it with a shadow and a curved edge.
     */
    private void drawAperture(Canvas canvas, float t, float opacity, float charge) {
        if (apertureLayer == null) return;
        float open = Easing.SPRING.at(span(t, SplashTimeline.APERTURE_START, SplashTimeline.APERTURE_OPEN));
        // The blades are drawn into a small raster only while they move, so a frame does not rasterize new paths.
        if (open != apertureDrawn) {
            apertureLayer.eraseColor(Color.TRANSPARENT);
            paintAperture(apertureCanvas, open);
            apertureDrawn = open;
        }
        rect.set(LENS_X - GLASS - LAYER_MARGIN, LENS_Y - GLASS - LAYER_MARGIN,
                LENS_X + GLASS + LAYER_MARGIN, LENS_Y + GLASS + LAYER_MARGIN);
        paintLayer(canvas, apertureLayer, rect, opacity, null);
        if (charge > 0f) paintLayer(canvas, apertureLayer, rect, opacity * charge * CHARGE_DEPTH, charged);
    }

    private void paintAperture(Canvas canvas, float open) {
        float radius = lerp(APERTURE_CLOSED, APERTURE_WIDE, open);
        double turn = Math.toRadians(-90f - BLADE_TURN * open);
        for (int i = 0; i < BLADES; i++) {
            double angle = turn + 2 * Math.PI * i / BLADES;
            apertureX[i] = LENS_X + radius * (float) Math.cos(angle);
            apertureY[i] = LENS_Y + radius * (float) Math.sin(angle);
        }
        fill.setShader(null);
        stroke.setShader(null);
        fill.setColorFilter(null);
        stroke.setColorFilter(null);
        for (int i = 0; i < BLADES; i++) {
            shapeBlade(i, turn);
            paintBlade(canvas);
        }
        // As in a real iris the first blade also lies over the last one: its leading edge goes on top again.
        shapeBlade(0, turn);
        float reach = GLASS * 2.6f;
        float ax = apertureX[0];
        float ay = apertureY[0];
        path.rewind();
        path.moveTo(ax, ay);
        path.lineTo(ax + bladeNx * reach, ay + bladeNy * reach);
        path.lineTo(ax + (bladeNx - bladeDx) * reach, ay + (bladeNy - bladeDy) * reach);
        path.lineTo(ax - bladeDx * reach, ay - bladeDy * reach);
        path.close();
        blade.op(path, Path.Op.INTERSECT);
        paintBlade(canvas);

        // Depth toward the barrel, then a bright line where the blades meet the opening.
        fill.setShader(bladeDepth);
        fill.setAlpha(255);
        canvas.drawCircle(LENS_X, LENS_Y, GLASS, fill);
        fill.setShader(null);
        if (radius > 1f) {
            stroke.setStrokeWidth(.38f);
            stroke.setColor(tone(1f, .55f * clamp(radius - 1f)));
            path.rewind();
            path.moveTo(apertureX[0], apertureY[0]);
            for (int i = 1; i < BLADES; i++) path.lineTo(apertureX[i], apertureY[i]);
            path.close();
            canvas.drawPath(path, stroke);
        }
    }

    /** Shapes blade {@code i} into {@link #blade}, clipped to the glass, and keeps the direction of its side. */
    private void shapeBlade(int i, double turn) {
        int next = (i + 1) % BLADES;
        float ax = apertureX[i];
        float ay = apertureY[i];
        float dx = apertureX[next] - ax;
        float dy = apertureY[next] - ay;
        float length = (float) Math.hypot(dx, dy);
        if (length < 1e-4f) {
            // Fully closed: the opening has no sides, so each blade starts along the tangent at its corner.
            double from = turn + 2 * Math.PI * i / BLADES;
            dx = (float) -Math.sin(from);
            dy = (float) Math.cos(from);
        } else {
            dx /= length;
            dy /= length;
        }
        // The outward normal of this side of the opening.
        float nx = dy;
        float ny = -dx;
        float reach = GLASS * 2.6f;
        blade.rewind();
        blade.moveTo(ax, ay);
        blade.lineTo(ax + dx * reach, ay + dy * reach);
        blade.lineTo(ax + (dx + nx) * reach, ay + (dy + ny) * reach);
        blade.lineTo(ax + nx * reach, ay + ny * reach);
        // The leading edge curves back over the blade before it.
        blade.quadTo(ax + nx * reach * .45f - dx * reach * .28f, ay + ny * reach * .45f - dy * reach * .28f, ax, ay);
        blade.close();
        blade.op(glassCircle, Path.Op.INTERSECT);
        bladeDx = dx;
        bladeDy = dy;
        bladeNx = nx;
        bladeNy = ny;
    }

    /** Paints {@link #blade}: a soft shadow on the blade below, the steel lit from the upper left and a dark edge. */
    private void paintBlade(Canvas canvas) {
        canvas.save();
        canvas.translate(-bladeDx * .7f, -bladeDy * .7f);
        fill.setColor(alpha(Color.BLACK, .38f));
        canvas.drawPath(blade, fill);
        canvas.restore();
        float facing = -.55f * bladeNx - .83f * bladeNy;
        fill.setColor(tone(.36f + .16f * facing));
        canvas.drawPath(blade, fill);
        stroke.setStrokeWidth(.32f);
        stroke.setColor(tone(.04f, .75f));
        canvas.drawPath(blade, stroke);
    }

    /** The REC dot under the lens: dark glass that lights in the accent with a soft glow. */
    private void drawRec(Canvas canvas, float t, float opacity, float charge) {
        float on = ease(t, SplashTimeline.REC_START, SplashTimeline.REC_START + 120f);
        if (on <= 0f) return;
        float pop = Easing.BACK.at(span(t, SplashTimeline.REC_START, SplashTimeline.REC_FULL));
        float glow = (.55f + .45f * charge) * on * opacity;
        canvas.save();
        canvas.scale(.6f + .4f * pop, .6f + .4f * pop, REC_X, REC_Y);
        fill.setColorFilter(null);
        fill.setShader(recGlow);
        fill.setAlpha(alpha255(glow));
        canvas.drawCircle(REC_X, REC_Y, 8f, fill);
        fill.setShader(null);
        fill.setColor(alpha(signal, on * opacity));
        canvas.drawCircle(REC_X, REC_Y, REC_RADIUS, fill);
        fill.setColor(alpha(mix(signal, Color.WHITE, .75f), on * opacity * .9f));
        canvas.drawCircle(REC_X - .6f, REC_Y - .6f, REC_RADIUS * .42f, fill);
        canvas.restore();
    }

    /** Three arcs that spring open from the side of the phone toward the monitor and charge outward. */
    private void drawWaves(Canvas canvas, float t, float out, float glint) {
        float dotStart = SplashTimeline.WAVES_START - 60f;
        float dot = ease(t, dotStart, dotStart + 140f) * out;
        if (dot > 0f) {
            float pop = Easing.BACK.at(span(t, dotStart, dotStart + 260f));
            float dotCharge = charge(t, SplashTimeline.CHARGE_STAGGER * .5f);
            fill.setColorFilter(null);
            fill.setShader(ballShader);
            fill.setAlpha(alpha255(dot));
            canvas.drawCircle(WAVE_X, WAVE_Y, DOT_RADIUS * pop, fill);
            if (dotCharge > 0f) {
                fill.setColorFilter(charged);
                fill.setAlpha(alpha255(dot * dotCharge * CHARGE_DEPTH));
                canvas.drawCircle(WAVE_X, WAVE_Y, DOT_RADIUS * pop, fill);
                fill.setColorFilter(null);
            }
            fill.setShader(null);
        }
        for (int i = 0; i < WAVE_RADII.length; i++) {
            float start = SplashTimeline.WAVES_START + i * SplashTimeline.WAVE_STAGGER;
            float opacity = ease(t, start, start + SplashTimeline.WAVE_VISIBLE) * out * WAVE_OPACITY[i];
            if (opacity <= 0f) continue;
            float open = Easing.SPRING.at(span(t, start, start + SplashTimeline.WAVE_OPEN));
            float radius = WAVE_RADII[i] * (.55f + .45f * open);
            float half = WAVE_HALF_SWEEP * (.12f + .88f * open);
            rect.set(WAVE_X - radius, WAVE_Y - radius, WAVE_X + radius, WAVE_Y + radius);
            stroke.setStrokeWidth(WAVE_WIDTHS[i]);
            stroke.setShader(waveShaders[i]);
            stroke.setColorFilter(null);
            stroke.setAlpha(alpha255(opacity));
            canvas.drawArc(rect, -half, 2f * half, false, stroke);
            float waveCharge = charge(t, (i + 1) * SplashTimeline.CHARGE_STAGGER);
            if (waveCharge > 0f) {
                stroke.setColorFilter(charged);
                stroke.setAlpha(alpha255(opacity * waveCharge * CHARGE_DEPTH));
                canvas.drawArc(rect, -half, 2f * half, false, stroke);
                stroke.setColorFilter(null);
            }
            stroke.setShader(null);
            stroke.setStrokeWidth(.45f);
            stroke.setColor(tone(.98f, .55f * opacity));
            canvas.drawArc(rect, -half, 2f * half, false, stroke);
            if (!Float.isNaN(glint)) {
                stroke.setStrokeWidth(WAVE_WIDTHS[i]);
                stroke.setShader(glint(glint));
                stroke.setAlpha(alpha255((.62f - .30f * waveCharge) * opacity));
                canvas.drawArc(rect, -half, 2f * half, false, stroke);
                stroke.setShader(null);
            }
        }
    }

    /** The monitor: it slides out from behind the phone, then its screen comes on with the live picture. */
    private void drawMonitor(Canvas canvas, float t, float out, float power, float glint) {
        float opacity = ease(t, SplashTimeline.MONITOR_START,
                SplashTimeline.MONITOR_START + SplashTimeline.MONITOR_VISIBLE) * out;
        if (opacity <= 0f || monitorLayer == null) return;
        float slide = Easing.SPRING.at(span(t, SplashTimeline.MONITOR_START, SplashTimeline.MONITOR_OPEN));
        float charge = charge(t, 4f * SplashTimeline.CHARGE_STAGGER);
        canvas.save();
        canvas.translate(-MONITOR_SLIDE * (1f - slide), 0f);
        shadowUnder(canvas, MONITOR_X, FOOT.bottom + .5f, 24f, 2f, opacity);
        rect.set(BEZEL.left - LAYER_MARGIN, BEZEL.top - LAYER_MARGIN, BEZEL.right + LAYER_MARGIN,
                FOOT.bottom + LAYER_MARGIN);
        paintLayer(canvas, monitorLayer, rect, opacity, null);
        if (charge > 0f) paintLayer(canvas, monitorLayer, rect, opacity * charge * CHARGE_DEPTH, charged);
        float picture = drawPicture(canvas, t, opacity, charge);
        if (!Float.isNaN(glint)) {
            fill.setColorFilter(null);
            fill.setShader(glint(glint));
            fill.setAlpha(alpha255((.62f - .30f * charge) * opacity));
            canvas.save();
            canvas.clipOutPath(screen);
            canvas.drawPath(monitorBody, fill);
            canvas.restore();
            fill.setAlpha(alpha255(.22f * (1f - picture) * opacity));
            canvas.drawPath(screen, fill);
            fill.setShader(null);
        }
        canvas.restore();
    }

    /**
     * The live picture coming on like a tube: a bright line across the middle widens, then opens to the whole glass
     * and stays lit. Answers how far the picture is on, 0..1.
     */
    private float drawPicture(Canvas canvas, float t, float opacity, float charge) {
        float wide = Easing.DECELERATE.at(span(t, SplashTimeline.POWER_START, SplashTimeline.POWER_WIDE));
        if (wide <= 0f) return 0f;
        float tall = Easing.DECELERATE.at(span(t, SplashTimeline.POWER_WIDE - 30f, SplashTimeline.POWER_FULL));
        float halfWidth = SCREEN.width() / 2f * (.08f + .92f * wide);
        float halfHeight = Math.max(.6f, SCREEN.height() / 2f * tall);
        float middle = SCREEN.centerY();
        canvas.save();
        canvas.clipPath(screen);
        rect.set(MONITOR_X - halfWidth, middle - halfHeight, MONITOR_X + halfWidth, middle + halfHeight);
        canvas.clipRect(rect);
        fill.setColorFilter(null);
        fill.setShader(screenLight);
        fill.setAlpha(alpha255((SCREEN_ON + (1f - SCREEN_ON) * charge) * wide * opacity));
        canvas.drawRect(SCREEN, fill);
        fill.setShader(null);
        // The person on camera, a little behind the picture so it reads as one image.
        int lit = lightTheme ? mix(accent, Color.WHITE, .25f) : accent;
        fill.setColor(alpha(mix(lit, Color.BLACK, lightTheme ? .55f : .62f), .92f * tall * opacity));
        canvas.drawPath(person, fill);
        // A soft sheen across the upper left of the glass.
        fill.setColor(alpha(Color.WHITE, .07f * tall * opacity));
        canvas.drawCircle(SCREEN.left + 6f, SCREEN.top - 18f, 34f, fill);
        canvas.restore();
        float line = wide * (1f - tall);
        if (line > 0f) {
            fill.setColor(alpha(mix(signal, Color.WHITE, .75f), line * opacity));
            rect.set(MONITOR_X - halfWidth, middle - .55f, MONITOR_X + halfWidth, middle + .55f);
            canvas.drawRoundRect(rect, .55f, .55f, fill);
        }
        return wide * tall;
    }

    private void shadowUnder(Canvas canvas, float x, float y, float halfWidth, float halfHeight, float opacity) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(halfWidth, halfHeight);
        fill.setColorFilter(null);
        fill.setShader(shadow);
        fill.setAlpha(alpha255(opacity));
        canvas.drawCircle(0f, 0f, 1f, fill);
        fill.setShader(null);
        canvas.restore();
    }

    /**
     * The focus scale under the name: a rule that draws out from the centre with ticks spaced like the distance
     * scale of a lens, from near to infinity, and an index marker that travels from near focus and settles on the
     * subject with a small overshoot. The depth-of-field brackets around the marker close in as the aperture opens.
     */
    private void drawFocusScale(Canvas canvas, float t, float charge, float out) {
        float drawn = ease(t, SplashTimeline.SCALE_START, SplashTimeline.SCALE_DRAWN);
        if (drawn <= 0f) return;
        float half = ruleWidth / 2f;
        float leftEnd = centerX - half;
        float width = ruleWidth * drawn;
        fill.setColorFilter(null);
        fill.setShader(rule);
        fill.setAlpha(alpha255((.55f + .45f * charge) * out));
        canvas.drawRect(centerX - width / 2f, baselineY, centerX + width / 2f, baselineY + dp(1.5f), fill);
        fill.setShader(null);

        stroke.setShader(null);
        stroke.setColorFilter(null);
        int tickColor = mix(muted, signal, .55f);
        for (int k = 0; k < DISTANCES.length; k++) {
            float share = DISTANCES[k] > 0f ? 1f - NEAREST / DISTANCES[k] : 1f;
            float x = leftEnd + ruleWidth * (.04f + .92f * share);
            float distance = Math.abs(x - centerX) / half;
            float appear = clamp((drawn - distance) * 6f);
            if (appear <= 0f) continue;
            float fade = (1f - .55f * distance * distance) * appear * out;
            if (DISTANCES[k] <= 0f) {
                stroke.setStrokeWidth(dp(1.1f));
                stroke.setColor(alpha(tickColor, .75f * fade));
                canvas.save();
                canvas.translate(x, baselineY - dp(5f));
                canvas.drawPath(infinity, stroke);
                canvas.restore();
                continue;
            }
            float d = DISTANCES[k];
            boolean major = d == .3f || d == .5f || d == 1f || d == 2f || d == 5f;
            stroke.setStrokeWidth(dp(major ? 1.3f : 1f));
            stroke.setColor(alpha(tickColor, (major ? .62f : .36f) * fade));
            canvas.drawLine(x, baselineY - dp(major ? 8f : 4.5f), x, baselineY - dp(1.5f), stroke);
        }

        float visible = ease(t, SplashTimeline.FOCUS_START, SplashTimeline.FOCUS_START + 200f) * out;
        if (visible <= 0f) return;
        float travel = Easing.BACK.at(span(t, SplashTimeline.FOCUS_START, SplashTimeline.FOCUS_LOCK));
        float x = leftEnd + ruleWidth * lerp(FOCUS_FROM, FOCUS_AT, travel);
        float locked = ease(t, SplashTimeline.FOCUS_LOCK - 80f, SplashTimeline.FOCUS_LOCK + 80f);
        canvas.save();
        canvas.translate(x, baselineY - dp(3));
        fill.setShader(markerGlow);
        fill.setAlpha(alpha255((.30f + .25f * locked + .45f * charge) * visible));
        canvas.drawCircle(0f, 0f, dp(16), fill);
        fill.setShader(null);
        canvas.restore();

        // Depth of field: wide while the aperture is closed, shallow once it is open.
        float aperture = Easing.SPRING.at(span(t, SplashTimeline.APERTURE_START, SplashTimeline.APERTURE_OPEN));
        float field = dp(lerp(34f, 11f, aperture));
        int markerColor = mix(light, signal, .55f + .45f * charge);
        stroke.setStrokeWidth(dp(1.1f));
        stroke.setColor(alpha(markerColor, .55f * visible));
        for (int side = -1; side <= 1; side += 2) {
            float edge = x + side * field;
            canvas.drawLine(edge, baselineY - dp(6.5f), edge, baselineY - dp(2.5f), stroke);
            canvas.drawLine(edge, baselineY - dp(6.5f), edge - side * dp(2.5f), baselineY - dp(6.5f), stroke);
        }
        fill.setColor(alpha(markerColor, visible));
        rect.set(x - dp(.9f), baselineY - dp(9f), x + dp(.9f), baselineY + dp(4.5f));
        canvas.drawRoundRect(rect, dp(.9f), dp(.9f), fill);
        path.rewind();
        path.moveTo(x - dp(4.2f), baselineY - dp(15f));
        path.lineTo(x + dp(4.2f), baselineY - dp(15f));
        path.lineTo(x, baselineY - dp(9.6f));
        path.close();
        canvas.drawPath(path, fill);
    }

    private void layerBounds(RectF part, RectF out) {
        out.set(part.left - LAYER_MARGIN, part.top - LAYER_MARGIN, part.right + LAYER_MARGIN + 1.5f,
                part.bottom + LAYER_MARGIN);
    }

    private void paintLayer(Canvas canvas, Bitmap layer, RectF bounds, float opacity, ColorFilter filter) {
        if (layer == null) return;
        image.setColorFilter(filter);
        image.setAlpha(alpha255(opacity));
        canvas.drawBitmap(layer, null, bounds, image);
    }

    /**
     * Rasterizes the steel and the glass once at the rendering scale, so a frame only moves, scales and tints
     * finished images instead of drawing every gradient and edge again.
     */
    private void buildLayers(float scale) {
        layerBounds(PHONE, rect);
        phoneLayer = layer(new RectF(rect), scale, this::paintPhone);
        RectF lens = new RectF(LENS_X - GLASS - LAYER_MARGIN, LENS_Y - GLASS - LAYER_MARGIN,
                LENS_X + GLASS + LAYER_MARGIN, LENS_Y + GLASS + LAYER_MARGIN);
        glassLayer = layer(lens, scale, this::paintGlass);
        apertureLayer = layer(lens, scale, canvas -> apertureCanvas = canvas);
        apertureDrawn = -1f;
        monitorLayer = layer(new RectF(BEZEL.left - LAYER_MARGIN, BEZEL.top - LAYER_MARGIN,
                BEZEL.right + LAYER_MARGIN, FOOT.bottom + LAYER_MARGIN), scale, this::paintMonitor);
    }

    private static Bitmap layer(RectF bounds, float scale, Consumer<Canvas> paint) {
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int) Math.ceil(bounds.width() * scale)),
                Math.max(1, (int) Math.ceil(bounds.height() * scale)), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(bitmap.getWidth() / bounds.width(), bitmap.getHeight() / bounds.height());
        canvas.translate(-bounds.left, -bounds.top);
        paint.accept(canvas);
        return bitmap;
    }

    /** The steel phone seen from the back: bevelled frame, brushed back plate, side keys, lens ring and REC bezel. */
    private void paintPhone(Canvas canvas) {
        fill.setColorFilter(null);
        stroke.setColorFilter(null);
        // Side keys peek out of the right edge.
        fill.setShader(new LinearGradient(0f, 20f, 0f, 42f, new int[] {tone(.95f), tone(.5f), tone(.3f)}, null,
                Shader.TileMode.CLAMP));
        fill.setAlpha(255);
        canvas.drawRoundRect(PHONE.right - 1.6f, 20f, PHONE.right + 1.1f, 30.5f, .9f, .9f, fill);
        canvas.drawRoundRect(PHONE.right - 1.6f, 33.5f, PHONE.right + 1.1f, 39.5f, .9f, .9f, fill);

        fill.setShader(new LinearGradient(PHONE.left, PHONE.top, PHONE.right, PHONE.bottom,
                new int[] {tone(1f), tone(.78f), tone(.30f), tone(.68f)}, new float[] {0f, .28f, .66f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(phoneBody, fill);
        rect.set(PHONE.left + FRAME, PHONE.top + FRAME, PHONE.right - FRAME, PHONE.bottom - FRAME);
        float faceRadius = PHONE_RADIUS - FRAME;
        fill.setShader(new LinearGradient(rect.left, rect.top, rect.right * .6f, rect.bottom,
                new int[] {tone(.56f), tone(.38f), tone(.27f), tone(.34f)}, new float[] {0f, .35f, .75f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, faceRadius, faceRadius, fill);
        // A broad soft reflection across the back plate.
        canvas.save();
        path.rewind();
        path.addRoundRect(rect, faceRadius, faceRadius, Path.Direction.CW);
        canvas.clipPath(path);
        fill.setShader(new LinearGradient(PHONE.left, PHONE.top + 40f, PHONE.right, PHONE.top + 62f,
                new int[] {alpha(light, 0f), alpha(light, .16f), alpha(light, 0f)}, new float[] {0f, .5f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(rect, fill);
        canvas.restore();
        fill.setShader(null);
        stroke.setShader(null);
        stroke.setStrokeWidth(.45f);
        stroke.setColor(tone(.06f, .85f));
        canvas.drawRoundRect(rect, faceRadius, faceRadius, stroke);
        stroke.setStrokeWidth(.4f);
        stroke.setColor(tone(1f, .55f));
        rect.set(PHONE.left + .2f, PHONE.top + .2f, PHONE.right - .2f, PHONE.bottom - .2f);
        canvas.drawRoundRect(rect, PHONE_RADIUS - .2f, PHONE_RADIUS - .2f, stroke);

        // The lens ring stands proud of the back plate and casts a soft shadow on it.
        fill.setShader(new RadialGradient(LENS_X + .6f, LENS_Y + 1.1f, RING_OUTER + 2.2f,
                new int[] {alpha(Color.BLACK, .55f), alpha(Color.BLACK, .55f), alpha(Color.BLACK, 0f)},
                new float[] {0f, RING_OUTER / (RING_OUTER + 2.2f), 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(LENS_X + .6f, LENS_Y + 1.1f, RING_OUTER + 2.2f, fill);
        fill.setShader(new LinearGradient(LENS_X - RING_OUTER, LENS_Y - RING_OUTER, LENS_X + RING_OUTER,
                LENS_Y + RING_OUTER, new int[] {tone(1f), tone(.74f), tone(.24f), tone(.62f)},
                new float[] {0f, .30f, .70f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(LENS_X, LENS_Y, RING_OUTER, fill);
        // Fine knurling around the ring.
        stroke.setStrokeWidth(.28f);
        stroke.setColor(tone(.08f, .30f));
        for (int k = 0; k < 72; k++) {
            double a = 2 * Math.PI * k / 72;
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            canvas.drawLine(LENS_X + c * (RING_INNER + .9f), LENS_Y + s * (RING_INNER + .9f),
                    LENS_X + c * (RING_OUTER - .7f), LENS_Y + s * (RING_OUTER - .7f), stroke);
        }
        // The inner chamfer faces the other way, so it is dark where the ring is bright.
        fill.setShader(new LinearGradient(LENS_X - RING_INNER, LENS_Y - RING_INNER, LENS_X + RING_INNER,
                LENS_Y + RING_INNER, new int[] {tone(.18f), tone(.42f), tone(.92f)}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(LENS_X, LENS_Y, RING_INNER, fill);
        fill.setShader(null);
        fill.setColor(mix(shade, Color.BLACK, .55f));
        canvas.drawCircle(LENS_X, LENS_Y, BARREL, fill);
        stroke.setStrokeWidth(.4f);
        stroke.setColor(tone(1f, .6f));
        canvas.drawCircle(LENS_X, LENS_Y, RING_OUTER - .2f, stroke);
        stroke.setColor(tone(.04f, .7f));
        canvas.drawCircle(LENS_X, LENS_Y, RING_INNER, stroke);
        stroke.setStrokeWidth(.5f);
        stroke.setColor(tone(.8f, .55f));
        canvas.drawCircle(LENS_X, LENS_Y, GLASS + .45f, stroke);

        // The REC dot sits in a small steel bezel; until it lights it is dark glass.
        fill.setShader(new LinearGradient(REC_X - 3.6f, REC_Y - 3.6f, REC_X + 3.6f, REC_Y + 3.6f,
                new int[] {tone(.95f), tone(.55f), tone(.25f)}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(REC_X, REC_Y, REC_RADIUS + 1.2f, fill);
        fill.setShader(new RadialGradient(REC_X - .7f, REC_Y - .7f, REC_RADIUS * 1.4f,
                new int[] {mix(shade, Color.WHITE, .12f), mix(shade, Color.BLACK, .6f)}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(REC_X, REC_Y, REC_RADIUS, fill);
        fill.setShader(null);
    }

    /** Deep glass with the coloured reflections of a coated lens and the rings of the elements behind it. */
    private void paintGlass(Canvas canvas) {
        fill.setColorFilter(null);
        fill.setShader(new RadialGradient(LENS_X - 1.5f, LENS_Y - 2f, GLASS * 1.2f,
                new int[] {mix(0xFF0B1220, accent, .30f), mix(0xFF0B1220, accent, .10f), 0xFF04070C},
                new float[] {0f, .5f, 1f}, Shader.TileMode.CLAMP));
        fill.setAlpha(255);
        canvas.drawCircle(LENS_X, LENS_Y, GLASS, fill);
        fill.setShader(null);
        stroke.setShader(null);
        stroke.setColorFilter(null);
        stroke.setStrokeWidth(.35f);
        stroke.setColor(alpha(mix(accent, Color.WHITE, .4f), .16f));
        canvas.drawCircle(LENS_X, LENS_Y, 8.6f, stroke);
        stroke.setColor(alpha(mix(accent, Color.WHITE, .4f), .12f));
        canvas.drawCircle(LENS_X, LENS_Y, 5.2f, stroke);
        // Coating reflections: a cool crescent at the upper left and a warm one at the lower right.
        stroke.setStrokeWidth(1.6f);
        stroke.setColor(alpha(mix(accent, 0xFFB79CFF, .35f), .38f));
        rect.set(LENS_X - 9.4f, LENS_Y - 9.4f, LENS_X + 9.4f, LENS_Y + 9.4f);
        canvas.drawArc(rect, 196f, 62f, false, stroke);
        stroke.setStrokeWidth(1.1f);
        stroke.setColor(alpha(WARM_LIGHT, .26f));
        rect.set(LENS_X - 6.6f, LENS_Y - 6.6f, LENS_X + 6.6f, LENS_Y + 6.6f);
        canvas.drawArc(rect, 18f, 48f, false, stroke);
        fill.setShader(new RadialGradient(LENS_X - 3.6f, LENS_Y - 4f, 2.6f,
                new int[] {alpha(Color.WHITE, .85f), alpha(Color.WHITE, .18f), alpha(Color.WHITE, 0f)},
                new float[] {0f, .3f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(LENS_X - 3.6f, LENS_Y - 4f, 2.6f, fill);
        fill.setShader(null);
    }

    /** The monitor in steel: a bevelled bezel round dark glass, a neck and a foot. */
    private void paintMonitor(Canvas canvas) {
        fill.setColorFilter(null);
        stroke.setColorFilter(null);
        fill.setAlpha(255);
        fill.setShader(new LinearGradient(NECK.left, 0f, NECK.right, 0f,
                new int[] {tone(.45f), tone(.95f), tone(.35f)}, new float[] {0f, .4f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(NECK, 1.2f, 1.2f, fill);
        fill.setShader(new LinearGradient(0f, FOOT.top, 0f, FOOT.bottom,
                new int[] {tone(1f), tone(.55f), tone(.28f)}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(FOOT, 2.4f, 2.4f, fill);
        fill.setShader(new LinearGradient(BEZEL.left, BEZEL.top, BEZEL.right, BEZEL.bottom,
                new int[] {tone(1f), tone(.76f), tone(.30f), tone(.64f)}, new float[] {0f, .30f, .68f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(BEZEL, BEZEL_RADIUS, BEZEL_RADIUS, fill);
        fill.setShader(new RadialGradient(MONITOR_X, SCREEN.top + 8f, SCREEN.width() * .7f,
                new int[] {mix(backdrop, body, .20f), mix(backdrop, Color.BLACK, .30f),
                        mix(backdrop, Color.BLACK, .55f)},
                new float[] {0f, .5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(screen, fill);
        fill.setShader(new LinearGradient(SCREEN.left, SCREEN.top, SCREEN.left + 30f, SCREEN.top + 24f,
                new int[] {alpha(light, .10f), alpha(light, .03f), alpha(light, 0f)}, new float[] {0f, .55f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawPath(screen, fill);
        fill.setShader(null);
        stroke.setShader(null);
        stroke.setStrokeWidth(.5f);
        stroke.setColor(tone(.06f, .85f));
        canvas.drawPath(screen, stroke);
        stroke.setStrokeWidth(.4f);
        stroke.setColor(tone(1f, .55f));
        rect.set(BEZEL.left + .2f, BEZEL.top + .2f, BEZEL.right - .2f, BEZEL.bottom - .2f);
        canvas.drawRoundRect(rect, BEZEL_RADIUS - .2f, BEZEL_RADIUS - .2f, stroke);
    }

    private Shader glint(float x) {
        matrix.setTranslate(x, 0f);
        glintShader.setLocalMatrix(matrix);
        return glintShader;
    }

    /** A three-point steel ramp: level 0 is the deepest shadow and 1 the brightest edge. */
    private int tone(float level) {
        level = clamp(level);
        return level < .5f ? mix(shade, body, level * 2f) : mix(body, light, (level - .5f) * 2f);
    }

    private int tone(float level, float opacity) {
        return alpha(tone(level), opacity);
    }

    private float dp(float value) {
        return value * density;
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }

    private static int alpha255(float opacity) {
        return Math.round(clamp(opacity) * 255f);
    }

    private static int alpha(int color, float opacity) {
        return (color & 0xFFFFFF) | (Math.round(clamp(opacity) * Color.alpha(color)) << 24);
    }

    static int mix(int from, int to, float fraction) {
        float f = clamp(fraction);
        return Color.argb(
                Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * f),
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * f),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * f),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f));
    }
}
