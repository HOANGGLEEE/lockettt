// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketZoomDial.java
// Java / Android API 26+ / Round zoom scale that turns under the finger, as in the OPPO camera app

package app.zaxor.extension.locket;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;

/**
 * Shape and arithmetic of the dial. The current zoom always stands at the top of a circle whose centre lies
 * below the screen part that is used, and equal turns multiply the zoom by equal factors.
 */
final class LocketZoomDial {

    /** The highest point of the dial, above the lower edge of the viewfinder. */
    static final float TOP_ABOVE_EDGE_DP = 14f;
    static final float RADIUS_DP = 205f;
    /** Ends just above the shutter button. */
    static final float BAND_DP = 62f;
    /** Further out the dial would cover the buttons beside the shutter. */
    private static final float HALF_ANGLE = 42f;
    private static final float FADE_ANGLE = 9f;
    /** Turn for a zoom factor of e, measured on the stock camera's dial. */
    private static final float DEGREES_PER_E = 27.5f;
    private static final double SNAP = 0.022d;

    private static final int COLOR_BAND = 0xC8141216;
    private static final int COLOR_RIM = 0x40FFFFFF;
    private static final int COLOR_CURRENT = 0xFFFF8F45;

    /** Zoom and 35 mm equivalent focal length of each rear lens of the Find X8 Ultra. */
    private static final double[][] LENSES = {{0.6, 15}, {1, 23}, {3, 70}, {6, 135}};

    private final Paint bandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private final float density;
    private float shaderCenterX = Float.NaN;
    private float shaderCenterY = Float.NaN;

    LocketZoomDial(float density) {
        this.density = density;
        bandPaint.setStyle(Paint.Style.STROKE);
        bandPaint.setStrokeWidth(BAND_DP * density);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(density);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    /** {@code top} is the y position of the dial's highest point. */
    void draw(Canvas canvas, float centerX, float top, double zoom, double minZoom, double maxZoom,
              double[] stops, boolean showFocalLength, float alpha) {
        float centerY = top + RADIUS_DP * density;
        prepareShaders(centerX, centerY);
        bandPaint.setAlpha(Math.round(255f * alpha));
        rimPaint.setAlpha(Math.round(255f * alpha));
        drawArc(canvas, centerX, centerY, (RADIUS_DP - BAND_DP * 0.5f) * density, bandPaint);
        drawArc(canvas, centerX, centerY, (RADIUS_DP - 0.5f) * density, rimPaint);

        int firstTick = (int) Math.round(minZoom * 10d);
        for (int tenths = firstTick; tenths <= Math.round(maxZoom * 10d); tenths += tickStep(tenths)) {
            float angle = angleOf(tenths / 10d, zoom);
            float visible = visibility(angle) * alpha;
            if (visible > 0f) {
                boolean major = tenths == firstTick || tenths % (tickStep(tenths) * 10) == 0;
                drawTick(canvas, centerX, centerY, angle, major ? 19f : 16f, major ? 1.4f : 0.9f,
                        withAlpha(0xFFFFFFFF, visible * (major ? 1f : 0.4f)));
            }
        }
        for (double stop : stops) {
            float angle = angleOf(stop, zoom);
            // Make room for the current value in the middle.
            float visible = visibility(angle) * alpha * clamp01((Math.abs(angle) - 6f) / 4f);
            if (visible > 0f) {
                int mm = showFocalLength ? lensFocalLength(stop) : 0;
                drawLabel(canvas, centerX, centerY, angle, number(stop), mm, 13f, withAlpha(0xFFFFFFFF, visible),
                        withAlpha(0xFFFFFFFF, visible * 0.5f));
            }
        }
        int current = withAlpha(COLOR_CURRENT, alpha);
        drawTick(canvas, centerX, centerY, 0f, 20f, 2.2f, current);
        drawLabel(canvas, centerX, centerY, 0f, LocketCameraHardwarePro.formatZoomFactor(zoom),
                showFocalLength ? focalLength(zoom) : 0, 15.5f, current, current);
    }

    private void drawArc(Canvas canvas, float centerX, float centerY, float radius, Paint paint) {
        arc.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);
        canvas.drawArc(arc, 270f - HALF_ANGLE, 2f * HALF_ANGLE, false, paint);
    }

    private void prepareShaders(float centerX, float centerY) {
        if (centerX == shaderCenterX && centerY == shaderCenterY) {
            return;
        }
        shaderCenterX = centerX;
        shaderCenterY = centerY;
        bandPaint.setShader(fadingEnds(centerX, centerY, COLOR_BAND));
        rimPaint.setShader(fadingEnds(centerX, centerY, COLOR_RIM));
    }

    private static SweepGradient fadingEnds(float centerX, float centerY, int color) {
        int clear = color & 0x00FFFFFF;
        float end = 2f * HALF_ANGLE / 360f;
        float fade = FADE_ANGLE / 360f;
        SweepGradient gradient = new SweepGradient(centerX, centerY,
                new int[]{clear, color, color, clear, clear}, new float[]{0f, fade, end - fade, end, 1f});
        Matrix turn = new Matrix();
        turn.setRotate(270f - HALF_ANGLE, centerX, centerY);
        gradient.setLocalMatrix(turn);
        return gradient;
    }

    private void drawTick(Canvas canvas, float centerX, float centerY, float angle, float depthDp, float widthDp,
                          int color) {
        tickPaint.setColor(color);
        tickPaint.setStrokeWidth(widthDp * density);
        canvas.save();
        canvas.rotate(angle, centerX, centerY);
        canvas.drawLine(centerX, centerY - (RADIUS_DP - 8f) * density,
                centerX, centerY - (RADIUS_DP - depthDp) * density, tickPaint);
        canvas.restore();
    }

    private void drawLabel(Canvas canvas, float centerX, float centerY, float angle, String value, int focalLength,
                           float sizeDp, int valueColor, int focalLengthColor) {
        canvas.save();
        canvas.rotate(angle, centerX, centerY);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(sizeDp * density);
        textPaint.setColor(valueColor);
        canvas.drawText(value, centerX, centerY - (RADIUS_DP - 38f) * density, textPaint);
        if (focalLength > 0) {
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(9.5f * density);
            textPaint.setColor(focalLengthColor);
            canvas.drawText(focalLength + " mm", centerX, centerY - (RADIUS_DP - 51f) * density, textPaint);
        }
        canvas.restore();
    }

    // ------------------------------------------------------------------------------------------- pure parts

    /** Tenths between two marks: 0.1 up to 10x, where the marks have moved close together, then 0.5. */
    static int tickStep(int tenths) {
        return tenths < 100 ? 1 : 5;
    }

    /** Degrees from the top at which {@code zoom} stands while {@code current} is selected. */
    static float angleOf(double zoom, double current) {
        return (float) (Math.log(zoom / current) * DEGREES_PER_E);
    }

    /** The scale follows the finger: moving left by {@code dx} pixels turns larger factors to the top. */
    static double zoomAfterDrag(double startZoom, float dx, float density, double minZoom, double maxZoom) {
        double degrees = Math.toDegrees(-dx / (RADIUS_DP * density));
        double zoom = startZoom * Math.exp(degrees / DEGREES_PER_E);
        return Math.max(minZoom, Math.min(maxZoom, zoom));
    }

    /** Holds on to a stop that is almost reached, where the camera can use a lens without digital zoom. */
    static double snap(double zoom, double[] stops) {
        for (double stop : stops) {
            if (Math.abs(Math.log(zoom / stop)) < SNAP) {
                return stop;
            }
        }
        return zoom;
    }

    /** The focal length of the lens that is native to this stop, or {@code 0} for a digital step. */
    static int lensFocalLength(double stop) {
        for (double[] lens : LENSES) {
            if (Math.abs(lens[0] - stop) < 0.01d) {
                return (int) lens[1];
            }
        }
        return 0;
    }

    /** The focal length at any zoom, counted from the longest lens that is not longer. */
    static int focalLength(double zoom) {
        double[] used = LENSES[0];
        for (double[] lens : LENSES) {
            if (zoom >= lens[0] - 0.005d) {
                used = lens;
            }
        }
        return (int) Math.round(used[1] * zoom / used[0]);
    }

    private static float visibility(float angle) {
        return clamp01((HALF_ANGLE - 2f - Math.abs(angle)) / FADE_ANGLE);
    }

    private static String number(double zoom) {
        String text = LocketCameraHardwarePro.formatZoomFactor(zoom);
        return text.substring(0, text.length() - 1);
    }

    private static int withAlpha(int color, float alpha) {
        return (Math.round((color >>> 24) * clamp01(alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
