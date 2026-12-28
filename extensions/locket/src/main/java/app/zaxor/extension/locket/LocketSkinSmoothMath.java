// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketSkinSmoothMath.java
// Java / no Android classes / The arithmetic of LocketSkinSmooth, so it can be tested and timed on a PC

package app.zaxor.extension.locket;

/**
 * Evens out skin the way a retoucher separates a portrait into layers. The picture is averaged down to a small
 * one, the small one is smoothed with a filter that stops at edges, and only the difference between the two
 * goes back into the photo, enlarged, where the colour is skin. Everything finer than a pixel of the small
 * picture (pores, lashes, single hairs) never left the photo, so it stays as sharp as it was; what goes is the
 * blotchy part in between. Eyes, brows and the outline of the face are edges and keep their contrast.
 */
final class LocketSkinSmoothMath {

    /** How one strength works. */
    static final class Level {
        final String name;
        /** Share of the correction that is used, in 1/256. */
        final int blend;
        /** Spread of brightness, squared (levels of 255), up to which an area is texture and not an edge. */
        final float eps;
        /** Long side of the small picture: the larger, the finer the detail that is smoothed. */
        final int side;

        Level(String name, int blend, float eps, int side) {
            this.name = name;
            this.blend = blend;
            this.eps = eps;
            this.side = side;
        }
    }

    static final Level LIGHT = new Level("light", 150, 81f, 440);
    static final Level MEDIUM = new Level("medium", 205, 144f, 620);
    static final Level STRONG = new Level("strong", 256, 256f, 900);

    /** Largest change of one colour of one pixel, in levels. */
    static final int LIMIT = 28;
    /** The correction is kept in sixteenths of a level, so enlarging it leaves no steps. */
    static final int FRACTION = 16;
    /** A pixel this many times the texture's spread away from its surroundings starts to be left alone... */
    static final float PROTECT_FROM = 1.5f;
    /** ...and at this many times it is not touched at all. */
    static final float PROTECT_FULLY = 3f;
    /** Below this share of skin the photo has no face worth the work. */
    static final float MIN_COVERAGE = 0.01f;
    /** The small picture never gets more pixels than this, so its work arrays stay a few megabytes. */
    static final int MAX_SMALL_PIXELS = 700_000;

    /** The correction for a photo: what to add to each pixel of the small picture. */
    static final class Plan {
        /** Pixels of the photo per pixel of the small picture, each way. */
        final int k;
        final int lw;
        final int lh;
        final short[] red;
        final short[] green;
        final short[] blue;
        /** Share of the picture that counts as skin, 0 to 1. */
        final float coverage;

        Plan(int k, int lw, int lh, short[] red, short[] green, short[] blue, float coverage) {
            this.k = k;
            this.lw = lw;
            this.lh = lh;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.coverage = coverage;
        }
    }

    private LocketSkinSmoothMath() {
    }

    static Level levelFor(String name) {
        if (LIGHT.name.equals(name)) {
            return LIGHT;
        }
        if (MEDIUM.name.equals(name)) {
            return MEDIUM;
        }
        if (STRONG.name.equals(name)) {
            return STRONG;
        }
        return null;
    }

    /** Pixels of the photo that become one pixel of the small picture, each way. */
    static int scaleFor(int w, int h, Level level) {
        int k = Math.max(2, Math.round(Math.max(w, h) / (float) level.side));
        while ((long) small(w, k) * small(h, k) > MAX_SMALL_PIXELS) {
            k++;
        }
        return k;
    }

    static int small(int size, int k) {
        return (size + k - 1) / k;
    }

    /**
     * Adds the rows {@code px} (ARGB, {@code rows} of them, the first being row {@code firstRow} of the photo)
     * to the sums of the small picture. {@code firstRow} is a multiple of {@code k}, so two calls for
     * different bands never touch the same small row; {@link #finishAverage} turns the sums into means.
     */
    static void addToAverage(int[] px, int w, int rows, int firstRow, int k, float[] r, float[] g, float[] b,
            int lw) {
        for (int y = 0; y < rows; y++) {
            int out = ((firstRow + y) / k) * lw;
            int row = y * w;
            for (int lx = 0, x = 0; lx < lw; lx++) {
                int end = Math.min(w, x + k);
                int sr = 0;
                int sg = 0;
                int sb = 0;
                for (; x < end; x++) {
                    int c = px[row + x];
                    sr += (c >> 16) & 0xFF;
                    sg += (c >> 8) & 0xFF;
                    sb += c & 0xFF;
                }
                r[out + lx] += sr;
                g[out + lx] += sg;
                b[out + lx] += sb;
            }
        }
    }

    /** Divides the sums by the number of photo pixels each small pixel covers (fewer at the right and bottom). */
    static void finishAverage(float[] r, float[] g, float[] b, int w, int h, int k, int lw, int lh) {
        for (int ly = 0; ly < lh; ly++) {
            int high = Math.min(h, (ly + 1) * k) - ly * k;
            for (int lx = 0; lx < lw; lx++) {
                float n = high * (Math.min(w, (lx + 1) * k) - lx * k);
                int i = ly * lw + lx;
                r[i] /= n;
                g[i] /= n;
                b[i] /= n;
            }
        }
    }

    /**
     * Works out the correction from the small picture. Each colour is smoothed by a guided filter led by the
     * brightness, so all three stop at the same edges and no colour fringe appears.
     */
    static Plan plan(float[] r, float[] g, float[] b, int lw, int lh, int k, int photoLongSide, Level level) {
        int n = lw * lh;
        int rad = Math.max(2, Math.round(photoLongSide / 50f / k));
        float[] tmp = new float[n];
        float[] mask = new float[n];
        float[] luma = new float[n];
        float[] work = new float[n];
        double skin = 0;
        for (int i = 0; i < n; i++) {
            luma[i] = 0.299f * r[i] + 0.587f * g[i] + 0.114f * b[i];
            work[i] = skin(r[i], g[i], b[i]);
        }
        // Softened, so the correction fades out towards the rim of the skin instead of ending in a line; never
        // raised, so a collar, an earring or a wall beside the face stays out of it.
        box(work, mask, tmp, lw, lh, Math.max(1, rad / 2));
        for (int i = 0; i < n; i++) {
            mask[i] = Math.min(mask[i], work[i]);
            skin += mask[i];
        }
        float coverage = (float) (skin / n);
        if (coverage < MIN_COVERAGE) {
            return new Plan(k, lw, lh, null, null, null, coverage);
        }
        float[] meanLuma = new float[n];
        float[] spread = new float[n];
        box(luma, meanLuma, tmp, lw, lh, rad);
        // A pixel far from the brightness around it is a feature, not a blemish: the rim of glasses, a brow,
        // lashes, a nostril. The filter alone would fade such thin dark things towards the skin beside them.
        float texture = (float) Math.sqrt(level.eps);
        for (int i = 0; i < n; i++) {
            mask[i] *= 1f - ramp(Math.abs(luma[i] - meanLuma[i]), PROTECT_FROM * texture, PROTECT_FULLY * texture);
            work[i] = luma[i] * luma[i];
        }
        box(work, spread, tmp, lw, lh, rad);
        for (int i = 0; i < n; i++) {
            spread[i] = Math.max(0f, spread[i] - meanLuma[i] * meanLuma[i]) + level.eps;
        }
        float[] second = new float[n];
        float[] third = new float[n];
        short[] red = correction(r, luma, meanLuma, spread, mask, level.blend, lw, lh, rad, tmp, work, second, third);
        short[] green = correction(g, luma, meanLuma, spread, mask, level.blend, lw, lh, rad, tmp, work, second, third);
        short[] blue = correction(b, luma, meanLuma, spread, mask, level.blend, lw, lh, rad, tmp, work, second, third);
        return new Plan(k, lw, lh, red, green, blue, coverage);
    }

    /** Guided filter of one colour {@code p} led by {@code luma}; returns mask x blend x (smoothed - p). */
    private static short[] correction(float[] p, float[] luma, float[] meanLuma, float[] spread, float[] mask,
            int blend, int lw, int lh, int rad, float[] tmp, float[] a, float[] bb, float[] c) {
        int n = lw * lh;
        box(p, bb, tmp, lw, lh, rad);
        for (int i = 0; i < n; i++) {
            a[i] = luma[i] * p[i];
        }
        box(a, c, tmp, lw, lh, rad);
        for (int i = 0; i < n; i++) {
            float slope = (c[i] - meanLuma[i] * bb[i]) / spread[i];
            a[i] = slope;
            bb[i] = bb[i] - slope * meanLuma[i];
        }
        box(a, c, tmp, lw, lh, rad);
        box(bb, a, tmp, lw, lh, rad);
        short[] out = new short[n];
        float gain = blend / 256f * FRACTION;
        int cap = LIMIT * FRACTION;
        for (int i = 0; i < n; i++) {
            float smoothed = c[i] * luma[i] + a[i];
            int d = Math.round(mask[i] * gain * (smoothed - p[i]));
            out[i] = (short) (d > cap ? cap : d < -cap ? -cap : d);
        }
        return out;
    }

    /**
     * How much a colour looks like skin, 0 to 1: redder than green, green not far below blue, not dark, not a
     * pure colour. Chosen wide on purpose: a beige wall that counts as skin only loses a little unevenness,
     * while a face that does not count gets nothing.
     */
    static float skin(float r, float g, float b) {
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float luma = 0.299f * r + 0.587f * g + 0.114f * b;
        return ramp(r - g, 3f, 14f)
                * ramp(r - b, 6f, 24f)
                * ramp(g - b, -25f, -8f)
                * ramp(luma, 30f, 60f)
                * (1f - ramp((max - min) / Math.max(max, 1f), 0.62f, 0.80f));
    }

    private static float ramp(float v, float from, float to) {
        return v <= from ? 0f : v >= to ? 1f : (v - from) / (to - from);
    }

    /** Mean over a square of {@code 2 x rad + 1} pixels each way, cut off at the picture's edges. */
    static void box(float[] src, float[] dst, float[] tmp, int w, int h, int rad) {
        float[] share = new float[w];
        for (int x = 0; x < w; x++) {
            share[x] = 1f / (Math.min(w - 1, x + rad) - Math.max(0, x - rad) + 1);
        }
        int lastAdding = w - rad - 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            float sum = 0;
            for (int x = 0; x <= rad && x < w; x++) {
                sum += src[row + x];
            }
            for (int x = 0; x < w; x++) {
                tmp[row + x] = sum * share[x];
                if (x < lastAdding) {
                    sum += src[row + x + rad + 1];
                }
                if (x >= rad) {
                    sum -= src[row + x - rad];
                }
            }
        }
        float[] column = new float[w];
        for (int y = 0; y <= rad && y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                column[x] += tmp[row + x];
            }
        }
        for (int y = 0; y < h; y++) {
            int lo = y - rad;
            int hi = y + rad;
            float part = 1f / (Math.min(h - 1, hi) - Math.max(0, lo) + 1);
            int row = y * w;
            if (hi + 1 < h && lo >= 0) {
                int add = (hi + 1) * w;
                int drop = lo * w;
                for (int x = 0; x < w; x++) {
                    float sum = column[x];
                    dst[row + x] = sum * part;
                    column[x] = sum + tmp[add + x] - tmp[drop + x];
                }
                continue;
            }
            for (int x = 0; x < w; x++) {
                dst[row + x] = column[x] * part;
            }
            if (hi + 1 < h) {
                int add = (hi + 1) * w;
                for (int x = 0; x < w; x++) {
                    column[x] += tmp[add + x];
                }
            }
            if (lo >= 0) {
                int drop = lo * w;
                for (int x = 0; x < w; x++) {
                    column[x] -= tmp[drop + x];
                }
            }
        }
    }

    /**
     * Adds the correction, enlarged without steps, to the rows {@code px} (the first being row {@code firstRow}
     * of a photo {@code w} wide). Alpha stays.
     */
    static void add(int[] px, int w, int rows, int firstRow, Plan plan) {
        int k = plan.k;
        int lw = plan.lw;
        int lh = plan.lh;
        int[] left = new int[w];
        int[] right = new int[w];
        int[] weight = new int[w];
        for (int x = 0; x < w; x++) {
            int f = ((2 * x + 1) * 128) / k - 128;
            int x0 = f < 0 ? 0 : Math.min(lw - 1, f >> 8);
            left[x] = x0;
            right[x] = Math.min(lw - 1, x0 + 1);
            weight[x] = f < 0 ? 0 : f & 0xFF;
        }
        short[] red = plan.red;
        short[] green = plan.green;
        short[] blue = plan.blue;
        for (int y = 0; y < rows; y++) {
            int f = ((2 * (firstRow + y) + 1) * 128) / k - 128;
            int y0 = f < 0 ? 0 : Math.min(lh - 1, f >> 8);
            int wy = f < 0 ? 0 : f & 0xFF;
            int uy = 256 - wy;
            int top = y0 * lw;
            int bottom = Math.min(lh - 1, y0 + 1) * lw;
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int wx = weight[x];
                int ux = 256 - wx;
                int i00 = top + left[x];
                int i01 = top + right[x];
                int i10 = bottom + left[x];
                int i11 = bottom + right[x];
                int dr = ((red[i00] * ux + red[i01] * wx) * uy + (red[i10] * ux + red[i11] * wx) * wy + (1 << 19)) >> 20;
                int dg = ((green[i00] * ux + green[i01] * wx) * uy + (green[i10] * ux + green[i11] * wx) * wy
                        + (1 << 19)) >> 20;
                int db = ((blue[i00] * ux + blue[i01] * wx) * uy + (blue[i10] * ux + blue[i11] * wx) * wy
                        + (1 << 19)) >> 20;
                if ((dr | dg | db) == 0) {
                    continue;
                }
                int c = px[row + x];
                int r = clampByte(((c >> 16) & 0xFF) + dr);
                int g = clampByte(((c >> 8) & 0xFF) + dg);
                int b = clampByte((c & 0xFF) + db);
                px[row + x] = (c & 0xFF000000) | (r << 16) | (g << 8) | b;
            }
        }
    }

    /**
     * The whole job on one array, on the calling thread. Returns the share of skin found; below
     * {@link #MIN_COVERAGE} the pixels are untouched.
     */
    static float smooth(int[] px, int w, int h, Level level) {
        int k = scaleFor(w, h, level);
        int lw = small(w, k);
        int lh = small(h, k);
        float[] r = new float[lw * lh];
        float[] g = new float[lw * lh];
        float[] b = new float[lw * lh];
        addToAverage(px, w, h, 0, k, r, g, b, lw);
        finishAverage(r, g, b, w, h, k, lw, lh);
        Plan plan = plan(r, g, b, lw, lh, k, Math.max(w, h), level);
        if (plan.red != null) {
            add(px, w, h, 0, plan);
        }
        return plan.coverage;
    }

    private static int clampByte(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }
}
