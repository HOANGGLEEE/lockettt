// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothArt.java
// Java / Android API 26+ / Drawing tools for the photobooth frames, in shares of the frame's side

package app.zaxor.extension.locket;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.io.File;
import java.util.Random;

/**
 * Shapes, patterns and lettering for {@link LocketBoothFrames}. All positions and sizes are shares of the side, so
 * a frame looks the same as a thumbnail and as a photo.
 */
final class LocketBoothArt {

    /** A drawing, or a part of one. */
    interface Draw {
        void on(LocketBoothArt art);
    }

    /** Somebody's handwriting: a typeface, how large it is drawn and how its letters stand. */
    static final class Hand {
        final Typeface face;
        /** Evens out how large the typefaces are drawn at the same size. */
        final float scale;
        /** Letters that stand apart are set a little unevenly, as by a hand. */
        final boolean apart;
        /** Drawn with a slightly thicker line. */
        final boolean thin;

        Hand(Typeface face, float scale, boolean apart, boolean thin) {
            this.face = face;
            this.scale = scale;
            this.apart = apart;
            this.thin = thin;
        }
    }

    /** The joined letters of Vietnamese exercise books (Playwrite VN). */
    static final Hand SCHOOL = handwriting("school", 0.68f, false, true);
    /** A felt pen (Mansalva). */
    static final Hand MARKER = handwriting("marker", 0.82f, true, false);
    /** A ballpoint pen (Mynerve). */
    static final Hand PEN = handwriting("pen", 0.90f, true, true);
    /** A broad, quick marker (Sedgwick Ave). */
    static final Hand BRUSH = handwriting("brush", 0.94f, true, false);

    static final Typeface SANS = systemFile("Roboto-Regular.ttf", "'wght' 500",
            Typeface.create("sans-serif-medium", Typeface.NORMAL));
    static final Typeface HEAVY = systemFile("Roboto-Regular.ttf", "'wght' 900",
            Typeface.create("sans-serif-black", Typeface.NORMAL));
    static final Typeface CONDENSED = systemFile("Roboto-Regular.ttf", "'wdth' 75, 'wght' 700",
            Typeface.create("sans-serif-condensed", Typeface.BOLD));
    static final Typeface PRINT = systemFile("NotoSerif-Regular.ttf", null, Typeface.SERIF);
    static final Typeface PRINT_BOLD = systemFile("NotoSerif-Bold.ttf", null, Typeface.create(Typeface.SERIF, Typeface.BOLD));
    static final Typeface PRINT_ITALIC = systemFile("NotoSerif-Italic.ttf", null,
            Typeface.create(Typeface.SERIF, Typeface.ITALIC));
    static final Typeface MONO = Typeface.create(
            systemFile("DroidSansMono.ttf", null, Typeface.MONOSPACE), Typeface.BOLD);

    /** A handwriting that the patch put into the app's assets, all of them under the SIL Open Font License. */
    private static Hand handwriting(String file, float scale, boolean apart, boolean thin) {
        try {
            Typeface face = Typeface.createFromAsset(LocketPatchesSettings.getAppContext().getAssets(),
                    LocketBoothPictures.FOLDER + file + ".ttf");
            return new Hand(face, scale, apart, thin);
        } catch (RuntimeException e) {
            LocketPatchesLogger.warn("Booth", "Handwriting " + file + " not readable: " + e);
            return new Hand(systemFile("DancingScript-Regular.ttf", "'wght' 700", Typeface.create("cursive", Typeface.BOLD)),
                    1f, false, false);
        }
    }

    /**
     * A typeface from its file in the system. ColorOS draws every typeface an app asks for by name, handwriting
     * included, in the phone's own font (OplusFontUtils.flipTypeface in Paint.setTypeface); it leaves alone those
     * that come from a file.
     */
    private static Typeface systemFile(String file, String axes, Typeface otherwise) {
        try {
            File font = new File("/system/fonts", file);
            if (!font.canRead()) {
                return otherwise;
            }
            Typeface.Builder builder = new Typeface.Builder(font);
            if (axes != null) {
                builder.setFontVariationSettings(axes);
            }
            Typeface face = builder.build();
            return face != null ? face : otherwise;
        } catch (Throwable ignored) {
            return otherwise;
        }
    }

    final Canvas canvas;
    final float s;
    /** Whose handwriting {@link #script} uses. */
    Hand hand = MARKER;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);

    LocketBoothArt(Canvas canvas, float side) {
        this.canvas = canvas;
        this.s = side;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    // ------------------------------------------------------------------------------------------------ areas

    void paper(int color) {
        canvas.drawColor(color);
    }

    void fade(int from, int to, float x0, float y0, float x1, float y1) {
        fill.setColor(0xFF000000);
        fill.setShader(new LinearGradient(x0 * s, y0 * s, x1 * s, y1 * s, from, to, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, s, s, fill);
        fill.setShader(null);
    }

    /** A band across the whole width that fades from one color to the other. */
    void shade(float top, float bottom, int from, int to) {
        fill.setColor(0xFF000000);
        fill.setShader(new LinearGradient(0f, top * s, 0f, bottom * s, from, to, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, top * s, s, bottom * s, fill);
        fill.setShader(null);
    }

    /** A band from top to bottom that fades from its left to its right color, like a fold of cloth. */
    void fadeBand(float left, float right, int from, int to) {
        fill.setColor(0xFF000000);
        fill.setShader(new LinearGradient(left * s, 0f, right * s, 0f, from, to, Shader.TileMode.CLAMP));
        canvas.drawRect(left * s, 0f, right * s + 1f, s, fill);
        fill.setShader(null);
    }

    void box(float l, float t, float r, float b, float corner, int color) {
        fill.setColor(color);
        canvas.drawRoundRect(new RectF(l * s, t * s, r * s, b * s), corner * s, corner * s, fill);
    }

    void frame(float l, float t, float r, float b, float corner, float width, int color) {
        line.setColor(color);
        line.setStrokeWidth(width * s);
        canvas.drawRoundRect(new RectF(l * s, t * s, r * s, b * s), corner * s, corner * s, line);
    }

    void dot(float x, float y, float radius, int color) {
        fill.setColor(color);
        canvas.drawCircle(x * s, y * s, radius * s, fill);
    }

    void ring(float x, float y, float radius, float width, int color) {
        line.setColor(color);
        line.setStrokeWidth(width * s);
        canvas.drawCircle(x * s, y * s, radius * s, line);
    }

    void stroke(float x0, float y0, float x1, float y1, float width, int color) {
        line.setColor(color);
        line.setStrokeWidth(width * s);
        canvas.drawLine(x0 * s, y0 * s, x1 * s, y1 * s, line);
    }

    void shape(Path path, int color) {
        fill.setColor(color);
        canvas.drawPath(path, fill);
    }

    void outline(Path path, float width, int color) {
        line.setColor(color);
        line.setStrokeWidth(width * s);
        canvas.drawPath(path, line);
    }

    /** A closed shape through the given points. */
    Path through(float... points) {
        Path path = new Path();
        for (int i = 0; i + 1 < points.length; i += 2) {
            if (i == 0) {
                path.moveTo(points[i] * s, points[i + 1] * s);
            } else {
                path.lineTo(points[i] * s, points[i + 1] * s);
            }
        }
        path.close();
        return path;
    }

    /** The outline of each cell, {@code gap} away from it. */
    void aroundCells(Iterable<LocketBoothFrame.Cell> cells, float gap, float width, int color) {
        for (LocketBoothFrame.Cell cell : cells) {
            outline(LocketBoothFrame.path(cell, s, gap * s), width, color);
        }
    }

    void behindCells(Iterable<LocketBoothFrame.Cell> cells, float grow, int color) {
        for (LocketBoothFrame.Cell cell : cells) {
            shape(LocketBoothFrame.path(cell, s, grow * s), color);
        }
    }

    /** A soft shadow below a card; the card itself is drawn over it. */
    void shadow(float l, float t, float r, float b, float angle, float blur, int color) {
        canvas.save();
        canvas.rotate(angle, (l + r) * 0.5f * s, (t + b) * 0.5f * s);
        fill.setColor(color);
        fill.setMaskFilter(new BlurMaskFilter(Math.max(1f, blur * s), BlurMaskFilter.Blur.NORMAL));
        canvas.drawRect(l * s, t * s, r * s, b * s, fill);
        fill.setMaskFilter(null);
        canvas.restore();
    }

    void glow(Path path, float width, float blur, int color) {
        line.setColor(color);
        line.setStrokeWidth(width * s);
        line.setMaskFilter(new BlurMaskFilter(Math.max(1f, blur * s), BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(path, line);
        line.setMaskFilter(null);
    }

    // ------------------------------------------------------------------------------------- light and material

    /** Fills a shape from its top color to its bottom color, a little slanted as if lit from the upper left. */
    void tint(Path path, int top, int bottom) {
        RectF b = new RectF();
        path.computeBounds(b, true);
        fill.setColor(0xFF000000);
        fill.setShader(new LinearGradient(b.left + b.width() * 0.35f, b.top, b.left + b.width() * 0.65f, b.bottom,
                top, bottom, Shader.TileMode.CLAMP));
        canvas.drawPath(path, fill);
        fill.setShader(null);
    }

    void oval(float x, float y, float rx, float ry, int top, int bottom) {
        Path path = new Path();
        path.addOval(new RectF((x - rx) * s, (y - ry) * s, (x + rx) * s, (y + ry) * s), Path.Direction.CW);
        tint(path, top, bottom);
    }

    void panel(float l, float t, float r, float b, float corner, int top, int bottom) {
        Path path = new Path();
        path.addRoundRect(new RectF(l * s, t * s, r * s, b * s), corner * s, corner * s, Path.Direction.CW);
        tint(path, top, bottom);
    }

    /** A round body lit from the upper left. */
    void ball(float x, float y, float radius, int light, int dark) {
        fill.setColor(0xFF000000);
        fill.setShader(new RadialGradient((x - radius * 0.32f) * s, (y - radius * 0.36f) * s, radius * 1.45f * s,
                light, dark, Shader.TileMode.CLAMP));
        canvas.drawCircle(x * s, y * s, radius * s, fill);
        fill.setShader(null);
    }

    /** Light that fades out around a point. */
    void light(float x, float y, float radius, int color) {
        fill.setColor(0xFF000000);
        fill.setShader(new RadialGradient(x * s, y * s, radius * s, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawCircle(x * s, y * s, radius * s, fill);
        fill.setShader(null);
    }

    /** Darker towards the corners. */
    void vignette(int color) {
        fill.setColor(0xFF000000);
        fill.setShader(new RadialGradient(0.5f * s, 0.5f * s, 0.74f * s,
                new int[]{color & 0x00FFFFFF, color & 0x00FFFFFF, color}, new float[]{0f, 0.58f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, s, s, fill);
        fill.setShader(null);
    }

    /** The grain of paper, so that large areas do not look like plastic. */
    void grain(int strength, long seed) {
        int side = 220;
        int[] pixels = new int[side * side];
        Random random = new Random(seed);
        for (int i = 0; i < pixels.length; i++) {
            int value = (int) (random.nextGaussian() * strength * 0.5f);
            value = Math.max(-strength, Math.min(strength, value));
            pixels[i] = value >= 0 ? (value << 24) | 0xFFFFFF : -value << 24;
        }
        BitmapShader shader = new BitmapShader(Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888),
                Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        Matrix scale = new Matrix();
        scale.setScale(s / 800f, s / 800f);
        shader.setLocalMatrix(scale);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setShader(shader);
        canvas.drawRect(0f, 0f, s, s, paint);
    }

    /** Round spots of light out of focus. */
    void bokeh(int count, float smallest, float largest, long seed, int... colors) {
        Random random = new Random(seed);
        for (int i = 0; i < count; i++) {
            float radius = smallest + random.nextFloat() * random.nextFloat() * (largest - smallest);
            light(random.nextFloat(), random.nextFloat(), radius, colors[i % colors.length]);
        }
    }

    /** Lets the photos lie on the paper: a shadow that follows each cell. */
    void cellShadow(Iterable<LocketBoothFrame.Cell> cells, float grow, float blur, int color) {
        fill.setColor(color);
        fill.setMaskFilter(new BlurMaskFilter(Math.max(1f, blur * s), BlurMaskFilter.Blur.NORMAL));
        canvas.save();
        canvas.translate(0f, blur * 0.55f * s);
        for (LocketBoothFrame.Cell cell : cells) {
            canvas.drawPath(LocketBoothFrame.path(cell, s, grow * s), fill);
        }
        canvas.restore();
        fill.setMaskFilter(null);
    }

    /** A soft dark edge inside each cell, as if the photo lay a little below its mount. */
    void sunken(Iterable<LocketBoothFrame.Cell> cells, float blur, int color) {
        line.setColor(color);
        line.setStrokeWidth(blur * 1.6f * s);
        line.setMaskFilter(new BlurMaskFilter(Math.max(1f, blur * s), BlurMaskFilter.Blur.NORMAL));
        for (LocketBoothFrame.Cell cell : cells) {
            Path path = LocketBoothFrame.path(cell, s, 0f);
            canvas.save();
            canvas.clipPath(path);
            canvas.drawPath(path, line);
            canvas.restore();
        }
        line.setMaskFilter(null);
    }

    /** Lace: half circles along a line. */
    void scallops(Path path, float radius, int color) {
        PathMeasure measure = new PathMeasure(path, false);
        float length = measure.getLength();
        int count = Math.max(3, Math.round(length / (radius * 1.7f * s)));
        float[] at = new float[2];
        for (int i = 0; i < count; i++) {
            measure.getPosTan(length * i / count, at, null);
            dot(at[0] / s, at[1] / s, radius, color);
        }
    }

    /** A dashed line; {@code round} for stitches, otherwise the stripes of a candy cane. */
    void dashed(Path path, float width, float on, float off, boolean round, int color) {
        line.setStrokeCap(round ? Paint.Cap.ROUND : Paint.Cap.BUTT);
        line.setPathEffect(new DashPathEffect(new float[]{on * s, off * s}, 0f));
        outline(path, width, color);
        line.setPathEffect(null);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    /** A curve through all the given points. */
    Path smooth(boolean closed, float... p) {
        int n = p.length / 2;
        Path path = new Path();
        path.moveTo(p[0] * s, p[1] * s);
        for (int i = 0; i < (closed ? n : n - 1); i++) {
            int a = closed ? (i + n - 1) % n : Math.max(0, i - 1);
            int c = (i + 1) % n;
            int d = closed ? (i + 2) % n : Math.min(n - 1, i + 2);
            path.cubicTo((p[i * 2] + (p[c * 2] - p[a * 2]) / 6f) * s,
                    (p[i * 2 + 1] + (p[c * 2 + 1] - p[a * 2 + 1]) / 6f) * s,
                    (p[c * 2] - (p[d * 2] - p[i * 2]) / 6f) * s,
                    (p[c * 2 + 1] - (p[d * 2 + 1] - p[i * 2 + 1]) / 6f) * s, p[c * 2] * s, p[c * 2 + 1] * s);
        }
        if (closed) {
            path.close();
        }
        return path;
    }

    /**
     * Draws something like a sticker: cut out with an {@code edge} of white paper (a share of its size, 0 for none)
     * and with a shadow below it. {@code draw} gets its own canvas from 0 to 1.
     */
    void sticker(float x, float y, float size, float angle, float edge, Draw draw) {
        int side = Math.max(10, Math.round(size * s));
        int pad = (int) Math.ceil(side * 0.14f);
        int full = side + 2 * pad;
        Bitmap picture = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888);
        Canvas own = new Canvas(picture);
        own.translate(pad, pad);
        draw.on(new LocketBoothArt(own, side));
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (edge > 0f) {
            // Put together before it is turned, which is much quicker.
            Bitmap cut = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888);
            Canvas paper = new Canvas(cut);
            Bitmap alpha = picture.extractAlpha();
            Paint white = new Paint();
            white.setColor(0xFFFFFFFF);
            for (int i = 0; i < 20; i++) {
                double turn = Math.PI * 2d * i / 20d;
                paper.drawBitmap(alpha, Math.round(Math.cos(turn) * edge * side), Math.round(Math.sin(turn) * edge * side), white);
            }
            paper.drawBitmap(picture, 0f, 0f, null);
            alpha.recycle();
            picture.recycle();
            picture = cut;
        }
        canvas.save();
        canvas.translate(x * s, y * s);
        canvas.rotate(angle);
        float start = -(side * 0.5f + pad);
        // The shadow falls down the page however the sticker is turned.
        float drop = Math.min(0.006f * s, side * 0.030f);
        Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
        soft.setMaskFilter(new BlurMaskFilter(Math.max(1f, drop * 1.3f), BlurMaskFilter.Blur.NORMAL));
        int[] offset = new int[2];
        Bitmap shadow = picture.extractAlpha(soft, offset);
        paint.setColor(0x59281C18);
        canvas.drawBitmap(shadow, start + offset[0] + (float) Math.sin(Math.toRadians(angle)) * drop * 1.4f,
                start + offset[1] + (float) Math.cos(Math.toRadians(angle)) * drop * 1.4f, paint);
        paint.setColor(0xFF000000);
        canvas.drawBitmap(picture, start, start, paint);
        canvas.restore();
        shadow.recycle();
        picture.recycle();
    }

    // --------------------------------------------------------------------------------------------- patterns

    /** Woven squares: stripes both ways that darken where they cross. */
    void gingham(int count, int stripe) {
        float step = 1f / count;
        for (int i = 0; i < count; i += 2) {
            box(i * step, 0f, (i + 1) * step, 1f, 0f, stripe);
            box(0f, i * step, 1f, (i + 1) * step, 0f, stripe);
        }
    }

    void checks(int count, int color) {
        float step = 1f / count;
        for (int y = 0; y < count; y++) {
            for (int x = y % 2; x < count; x += 2) {
                box(x * step, y * step, (x + 1) * step, (y + 1) * step, 0f, color);
            }
        }
    }

    void dots(int count, float radius, int color) {
        float step = 1f / count;
        for (int y = 0; y <= count; y++) {
            for (int x = 0; x <= count; x++) {
                dot((x + (y % 2) * 0.5f) * step, (y + 0.5f) * step, radius, color);
            }
        }
    }

    void grid(int count, float width, int color) {
        for (int i = 1; i < count; i++) {
            stroke(i / (float) count, 0f, i / (float) count, 1f, width, color);
            stroke(0f, i / (float) count, 1f, i / (float) count, width, color);
        }
    }

    /** Fine specks, the same ones every time. */
    void specks(int count, float radius, int color, long seed) {
        Random random = new Random(seed);
        for (int i = 0; i < count; i++) {
            dot(random.nextFloat(), random.nextFloat(), radius * (0.5f + random.nextFloat()), color);
        }
    }

    // ------------------------------------------------------------------------------------------ decorations

    /** A heart that fills the bounds. */
    static Path heart(RectF b) {
        float w = b.width();
        float h = b.height();
        Path path = new Path();
        path.moveTo(b.left + w * 0.5f, b.top + h * 0.24f);
        path.cubicTo(b.left + w * 0.40f, b.top - h * 0.02f, b.left, b.top - h * 0.04f, b.left, b.top + h * 0.34f);
        path.cubicTo(b.left, b.top + h * 0.62f, b.left + w * 0.30f, b.top + h * 0.80f,
                b.left + w * 0.5f, b.bottom);
        path.cubicTo(b.left + w * 0.70f, b.top + h * 0.80f, b.right, b.top + h * 0.62f,
                b.right, b.top + h * 0.34f);
        path.cubicTo(b.right, b.top - h * 0.04f, b.left + w * 0.60f, b.top - h * 0.02f,
                b.left + w * 0.5f, b.top + h * 0.24f);
        path.close();
        return path;
    }

    void heart(float x, float y, float size, float angle, int color) {
        canvas.save();
        canvas.rotate(angle, x * s, y * s);
        shape(heart(new RectF((x - size * 0.5f) * s, (y - size * 0.46f) * s, (x + size * 0.5f) * s,
                (y + size * 0.46f) * s)), color);
        canvas.restore();
    }

    /** A star with {@code points} tips; {@code inner} is the share of the radius between two tips. */
    void star(float x, float y, float radius, int points, float inner, float angle, int color) {
        Path path = new Path();
        for (int i = 0; i < points * 2; i++) {
            double a = Math.toRadians(angle - 90f) + Math.PI * i / points;
            float r = (i % 2 == 0 ? radius : radius * inner) * s;
            float px = x * s + (float) Math.cos(a) * r;
            float py = y * s + (float) Math.sin(a) * r;
            if (i == 0) {
                path.moveTo(px, py);
            } else {
                path.lineTo(px, py);
            }
        }
        path.close();
        shape(path, color);
    }

    /** A thin four-pointed sparkle with curved sides. */
    void sparkle(float x, float y, float radius, int color) {
        float r = radius * s;
        float cx = x * s;
        float cy = y * s;
        float pinch = r * 0.10f;
        Path path = new Path();
        path.moveTo(cx, cy - r);
        path.quadTo(cx + pinch, cy - pinch, cx + r, cy);
        path.quadTo(cx + pinch, cy + pinch, cx, cy + r);
        path.quadTo(cx - pinch, cy + pinch, cx - r, cy);
        path.quadTo(cx - pinch, cy - pinch, cx, cy - r);
        path.close();
        shape(path, color);
    }

    void snowflake(float x, float y, float radius, float width, int color) {
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * i / 3d;
            float dx = (float) Math.sin(a);
            float dy = (float) -Math.cos(a);
            stroke(x, y, x + dx * radius, y + dy * radius, width, color);
            for (int side = -1; side <= 1; side += 2) {
                double b = a + side * Math.PI / 4d;
                float bx = x + dx * radius * 0.58f;
                float by = y + dy * radius * 0.58f;
                stroke(bx, by, bx + (float) Math.sin(b) * radius * 0.34f, by - (float) Math.cos(b) * radius * 0.34f,
                        width, color);
            }
        }
    }

    /** A five-petal flower with stamens. */
    void blossom(float x, float y, float radius, float angle, int petal, int middle) {
        int light = mix(petal, 0xFFFFFFFF, 0.38f);
        int deep = mix(petal, middle, 0.30f);
        for (int i = 0; i < 5; i++) {
            canvas.save();
            canvas.rotate(angle + i * 72f, x * s, y * s);
            Path leaf = new Path();
            float r = radius * s;
            float cx = x * s;
            float cy = y * s;
            leaf.moveTo(cx, cy);
            leaf.cubicTo(cx - r * 0.62f, cy - r * 0.34f, cx - r * 0.52f, cy - r * 1.08f, cx - r * 0.09f, cy - r * 0.98f);
            leaf.quadTo(cx - r * 0.02f, cy - r * 0.93f, cx, cy - r * 0.80f);
            leaf.quadTo(cx + r * 0.02f, cy - r * 0.93f, cx + r * 0.09f, cy - r * 0.98f);
            leaf.cubicTo(cx + r * 0.52f, cy - r * 1.08f, cx + r * 0.62f, cy - r * 0.34f, cx, cy);
            leaf.close();
            tint(leaf, light, petal);
            outline(leaf, radius * 0.030f, (deep & 0x00FFFFFF) | 0x66000000);
            canvas.restore();
        }
        light(x, y, radius * 0.46f, (deep & 0x00FFFFFF) | 0x99000000);
        for (int i = 0; i < 10; i++) {
            double a = Math.toRadians(angle + 18f + i * 36f);
            float px = x + (float) Math.sin(a) * radius * 0.42f;
            float py = y - (float) Math.cos(a) * radius * 0.42f;
            stroke(x, y, px, py, radius * 0.035f, middle);
            dot(px, py, radius * 0.055f, middle);
        }
        dot(x, y, radius * 0.15f, middle);
    }

    void leaf(float x, float y, float length, float angle, int color) {
        canvas.save();
        canvas.rotate(angle, x * s, y * s);
        Path path = new Path();
        path.moveTo(x * s, y * s);
        path.quadTo((x + length * 0.5f) * s, (y - length * 0.34f) * s, (x + length) * s, y * s);
        path.quadTo((x + length * 0.5f) * s, (y + length * 0.34f) * s, x * s, y * s);
        path.close();
        shape(path, color);
        canvas.restore();
    }

    void cloud(float x, float y, float size, int color) {
        dot(x - size * 0.42f, y, size * 0.24f, color);
        dot(x - size * 0.12f, y - size * 0.16f, size * 0.32f, color);
        dot(x + size * 0.24f, y - size * 0.06f, size * 0.27f, color);
        dot(x + size * 0.48f, y + size * 0.04f, size * 0.18f, color);
        box(x - size * 0.50f, y, x + size * 0.54f, y + size * 0.22f, size * 0.11f, color);
    }

    /** A strip of paper tape. */
    void tape(float x, float y, float width, float height, float angle, int color) {
        canvas.save();
        canvas.rotate(angle, x * s, y * s);
        box(x - width * 0.5f, y - height * 0.5f, x + width * 0.5f, y + height * 0.5f, 0f, color);
        canvas.restore();
    }

    void ribbon(float x, float y, float size, float angle, int color, int dark) {
        canvas.save();
        canvas.rotate(angle, x * s, y * s);
        shape(through(x, y, x - size * 0.22f, y + size * 0.62f, x - size * 0.02f, y + size * 0.50f,
                x + size * 0.04f, y + size * 0.10f), dark);
        shape(through(x, y, x + size * 0.22f, y + size * 0.62f, x + size * 0.02f, y + size * 0.50f,
                x - size * 0.04f, y + size * 0.10f), dark);
        for (int side = -1; side <= 1; side += 2) {
            Path loop = new Path();
            loop.moveTo(x * s, y * s);
            loop.cubicTo((x + side * size * 0.20f) * s, (y - size * 0.46f) * s,
                    (x + side * size * 0.66f) * s, (y - size * 0.40f) * s,
                    (x + side * size * 0.58f) * s, y * s);
            loop.cubicTo((x + side * size * 0.62f) * s, (y + size * 0.30f) * s,
                    (x + side * size * 0.20f) * s, (y + size * 0.30f) * s, x * s, y * s);
            loop.close();
            shape(loop, color);
        }
        dot(x, y, size * 0.12f, dark);
        canvas.restore();
    }

    // -------------------------------------------------------------------------------------------- lettering

    void word(String value, float x, float y, float size, Typeface face, float spacing, Paint.Align align,
              int color) {
        text.setTypeface(face);
        text.setTextSize(size * s);
        text.setLetterSpacing(spacing);
        text.setTextAlign(align);
        text.setColor(color);
        canvas.drawText(value, x * s, y * s, text);
    }

    /** A line of handwriting around {@code x}. */
    void script(String value, float x, float y, float size, int color) {
        written(value, x, y, size, Paint.Align.CENTER, color);
    }

    /** A line of {@link #hand}writing. */
    void written(String value, float x, float y, float size, Paint.Align align, int color) {
        float pixels = size * hand.scale * s;
        text.setTypeface(hand.face);
        text.setTextSize(pixels);
        text.setLetterSpacing(0f);
        text.setFakeBoldText(hand.thin);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(color);
        float width = text.measureText(value);
        float left = x * s - (align == Paint.Align.CENTER ? width * 0.5f : align == Paint.Align.RIGHT ? width : 0f);
        if (hand.apart) {
            for (int i = 0; i < value.length(); i++) {
                // Nobody writes the same letter twice in exactly the same way.
                int chance = value.charAt(i) * 31 + i * 17;
                float at = left + text.measureText(value, 0, i);
                canvas.save();
                canvas.rotate((chance % 7 - 3) * 0.75f, at, y * s);
                canvas.drawText(value, i, i + 1, at, y * s + (chance / 7 % 5 - 2) * 0.014f * pixels, text);
                canvas.restore();
            }
        } else {
            canvas.drawText(value, left, y * s, text);
        }
        text.setFakeBoldText(false);
    }

    /** Handwriting like a neon tube. */
    void glowingScript(String value, float x, float y, float size, int glow, int color) {
        text.setMaskFilter(new BlurMaskFilter(Math.max(1f, size * 0.20f * s), BlurMaskFilter.Blur.NORMAL));
        script(value, x, y, size, glow);
        script(value, x, y, size, glow);
        text.setMaskFilter(null);
        script(value, x, y, size, color);
    }

    /** Handwriting with a rim and a soft shadow, for busy ground. */
    void scriptWithRim(String value, float x, float y, float size, int color, int rim) {
        text.setStyle(Paint.Style.STROKE);
        text.setStrokeJoin(Paint.Join.ROUND);
        text.setStrokeWidth(size * 0.17f * s);
        text.setMaskFilter(new BlurMaskFilter(Math.max(1f, size * 0.06f * s), BlurMaskFilter.Blur.NORMAL));
        script(value, x, y + size * 0.05f, size, 0x4D281C18);
        text.setMaskFilter(null);
        script(value, x, y, size, rim);
        text.setStyle(Paint.Style.FILL);
        script(value, x, y, size, color);
    }

    static int mix(int from, int to, float share) {
        int color = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (from >>> shift) & 0xFF;
            int b = (to >>> shift) & 0xFF;
            color |= Math.round(a + (b - a) * share) << shift;
        }
        return color;
    }

    /** Runs {@code draw} on a canvas turned around a point. */
    void turned(float x, float y, float angle, Runnable draw) {
        canvas.save();
        canvas.rotate(angle, x * s, y * s);
        draw.run();
        canvas.restore();
    }
}
