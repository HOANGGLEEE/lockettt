// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketSkinSmoothTest.java
// Java / JUnit 4 / Skin smoothing: blotches fade, fine grain, dark rims and everything that is not skin stay

package app.zaxor.extension.locket;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Random;

import org.junit.Test;

public class LocketSkinSmoothTest {

    private static final int SIZE = 600;
    private static final int SKIN_R = 214;
    private static final int SKIN_G = 170;
    private static final int SKIN_B = 142;

    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }

    private static int green(int argb) {
        return (argb >> 8) & 0xFF;
    }

    /** Skin with a fine one-pixel grain everywhere and, if asked for, a soft darker spot in the middle. */
    private static int[] skin(int spotDepth) {
        int[] px = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int grain = ((x + y) & 1) == 0 ? 3 : -3;
                double d2 = ((x - 300) * (x - 300) + (y - 300) * (y - 300)) / (2.0 * 6 * 6);
                int spot = (int) Math.round(spotDepth * Math.exp(-d2));
                px[y * SIZE + x] = rgb(SKIN_R + grain - spot / 2, SKIN_G + grain - spot, SKIN_B + grain - spot);
            }
        }
        return px;
    }

    /** How far the middle of the spot lies below the skin 40 pixels beside it, averaged over small squares. */
    private static double spotDepth(int[] px) {
        return mean(px, 340, 300) - mean(px, 300, 300);
    }

    private static double mean(int[] px, int cx, int cy) {
        long sum = 0;
        for (int y = cy - 2; y < cy + 2; y++) {
            for (int x = cx - 2; x < cx + 2; x++) {
                sum += green(px[y * SIZE + x]);
            }
        }
        return sum / 16.0;
    }

    private static double grain(int[] px) {
        long sum = 0;
        int n = 0;
        for (int y = 100; y < 160; y++) {
            for (int x = 100; x < 160; x++) {
                sum += Math.abs(green(px[y * SIZE + x]) - green(px[y * SIZE + x + 1]));
                n++;
            }
        }
        return sum / (double) n;
    }

    @Test
    public void offIsTheDefaultAndUnknownNamesMeanOff() {
        assertEquals("off", LocketPatchOption.CAMERA_SKIN_SMOOTH.defaultValue);
        assertNull(LocketSkinSmoothMath.levelFor("off"));
        assertNull(LocketSkinSmoothMath.levelFor(null));
        assertNull(LocketSkinSmoothMath.levelFor("extreme"));
        assertSame(LocketSkinSmoothMath.LIGHT, LocketSkinSmoothMath.levelFor("light"));
        assertSame(LocketSkinSmoothMath.MEDIUM, LocketSkinSmoothMath.levelFor("medium"));
        assertSame(LocketSkinSmoothMath.STRONG, LocketSkinSmoothMath.levelFor("strong"));
    }

    @Test
    public void evenSkinStaysTheSame() {
        int[] px = skin(0);
        int[] before = px.clone();
        float coverage = LocketSkinSmoothMath.smooth(px, SIZE, SIZE, LocketSkinSmoothMath.STRONG);
        assertTrue("coverage " + coverage, coverage > 0.9f);
        assertArrayEquals(before, px);
    }

    @Test
    public void pictureWithoutSkinIsNotTouched() {
        Random random = new Random(3);
        int[] px = new int[SIZE * SIZE];
        for (int i = 0; i < px.length; i++) {
            int n = random.nextInt(40);
            px[i] = rgb(40 + n, 110 + n, 170 + n);
        }
        int[] before = px.clone();
        float coverage = LocketSkinSmoothMath.smooth(px, SIZE, SIZE, LocketSkinSmoothMath.STRONG);
        assertTrue("coverage " + coverage, coverage < LocketSkinSmoothMath.MIN_COVERAGE);
        assertArrayEquals(before, px);
    }

    @Test
    public void blotchFadesAndFineGrainStays() {
        int[] px = skin(14);
        double depthBefore = spotDepth(px);
        double grainBefore = grain(px);
        LocketSkinSmoothMath.smooth(px, SIZE, SIZE, LocketSkinSmoothMath.MEDIUM);
        double depthAfter = spotDepth(px);
        assertTrue("spot " + depthBefore + " -> " + depthAfter, depthAfter < depthBefore * 0.6);
        assertTrue("spot must not turn into a bright one: " + depthAfter, depthAfter > 0);
        assertEquals(grainBefore, grain(px), grainBefore * 0.05);
    }

    @Test
    public void aStrongerLevelSmoothsMore() {
        double[] left = new double[3];
        LocketSkinSmoothMath.Level[] levels = {
                LocketSkinSmoothMath.LIGHT, LocketSkinSmoothMath.MEDIUM, LocketSkinSmoothMath.STRONG};
        for (int i = 0; i < levels.length; i++) {
            int[] px = skin(12);
            LocketSkinSmoothMath.smooth(px, SIZE, SIZE, levels[i]);
            left[i] = spotDepth(px);
        }
        assertTrue(left[0] + " > " + left[1], left[0] > left[1]);
        assertTrue(left[1] + " > " + left[2], left[1] > left[2]);
    }

    @Test
    public void darkRimOnSkinKeepsItsContrast() {
        int[] px = skin(0);
        // The rim of a pair of glasses: a dark bar eight pixels thick across the face.
        for (int y = 296; y < 304; y++) {
            for (int x = 150; x < 450; x++) {
                px[y * SIZE + x] = rgb(42, 34, 32);
            }
        }
        int[] before = px.clone();
        LocketSkinSmoothMath.smooth(px, SIZE, SIZE, LocketSkinSmoothMath.STRONG);
        for (int x = 160; x < 440; x++) {
            int change = Math.abs(green(px[299 * SIZE + x]) - green(before[299 * SIZE + x]));
            assertTrue("rim at " + x + " changed by " + change, change <= 2);
        }
    }

    @Test
    public void noChangeIsLargerThanTheLimitAndAlphaStays() {
        Random random = new Random(5);
        int[] px = skin(0);
        // Rough skin: patches of very different brightness, more than any real face has.
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int patch = ((x / 24) * 7 + (y / 24) * 13) % 5 * 9 + random.nextInt(4);
                px[y * SIZE + x] = (rgb(SKIN_R - patch, SKIN_G - patch, SKIN_B - patch) & 0x00FFFFFF) | 0x7F000000;
            }
        }
        int[] before = px.clone();
        LocketSkinSmoothMath.smooth(px, SIZE, SIZE, LocketSkinSmoothMath.STRONG);
        boolean changed = false;
        for (int i = 0; i < px.length; i++) {
            assertEquals(0x7F000000, px[i] & 0xFF000000);
            for (int shift = 0; shift <= 16; shift += 8) {
                int change = Math.abs(((px[i] >> shift) & 0xFF) - ((before[i] >> shift) & 0xFF));
                assertTrue("change " + change, change <= LocketSkinSmoothMath.LIMIT);
                changed |= change > 0;
            }
        }
        assertTrue(changed);
    }

    @Test
    public void workingInBandsGivesTheSamePictureAsOnePass() {
        int w = 418;
        int h = 367;
        Random random = new Random(11);
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int patch = ((x / 17) * 5 + (y / 19) * 3) % 4 * 5 + random.nextInt(5);
                px[y * w + x] = rgb(SKIN_R - patch, SKIN_G - patch, SKIN_B - patch);
            }
        }
        int[] whole = px.clone();
        LocketSkinSmoothMath.Level level = LocketSkinSmoothMath.MEDIUM;
        LocketSkinSmoothMath.smooth(whole, w, h, level);

        int k = LocketSkinSmoothMath.scaleFor(w, h, level);
        int lw = LocketSkinSmoothMath.small(w, k);
        int lh = LocketSkinSmoothMath.small(h, k);
        float[] r = new float[lw * lh];
        float[] g = new float[lw * lh];
        float[] b = new float[lw * lh];
        int bandRows = k * 20;
        for (int y0 = 0; y0 < h; y0 += bandRows) {
            int rows = Math.min(h, y0 + bandRows) - y0;
            int[] band = new int[w * rows];
            System.arraycopy(px, y0 * w, band, 0, band.length);
            LocketSkinSmoothMath.addToAverage(band, w, rows, y0, k, r, g, b, lw);
        }
        LocketSkinSmoothMath.finishAverage(r, g, b, w, h, k, lw, lh);
        LocketSkinSmoothMath.Plan plan = LocketSkinSmoothMath.plan(r, g, b, lw, lh, k, Math.max(w, h), level);
        int[] banded = new int[w * h];
        for (int y0 = 0; y0 < h; y0 += bandRows) {
            int rows = Math.min(h, y0 + bandRows) - y0;
            int[] band = new int[w * rows];
            System.arraycopy(px, y0 * w, band, 0, band.length);
            LocketSkinSmoothMath.add(band, w, rows, y0, plan);
            System.arraycopy(band, 0, banded, y0 * w, band.length);
        }
        assertArrayEquals(whole, banded);
    }

    @Test
    public void theSmallPictureStaysSmallForEveryPhotoSize() {
        LocketSkinSmoothMath.Level[] levels = {
                LocketSkinSmoothMath.LIGHT, LocketSkinSmoothMath.MEDIUM, LocketSkinSmoothMath.STRONG};
        int[][] sizes = {{1200, 1200}, {1440, 1440}, {2464, 2464}, {3280, 2464}, {4096, 3072}, {64, 64}};
        for (LocketSkinSmoothMath.Level level : levels) {
            for (int[] size : sizes) {
                int k = LocketSkinSmoothMath.scaleFor(size[0], size[1], level);
                assertTrue(k >= 2);
                long pixels = (long) LocketSkinSmoothMath.small(size[0], k) * LocketSkinSmoothMath.small(size[1], k);
                assertTrue(level.name + " " + size[0] + "x" + size[1] + " -> " + pixels,
                        pixels <= LocketSkinSmoothMath.MAX_SMALL_PIXELS);
            }
        }
        assertEquals(4, LocketSkinSmoothMath.scaleFor(2464, 2464, LocketSkinSmoothMath.MEDIUM));
        assertEquals(2, LocketSkinSmoothMath.scaleFor(1200, 1200, LocketSkinSmoothMath.MEDIUM));
    }

    @Test
    public void skinColoursCountAndOthersDoNot() {
        assertTrue(LocketSkinSmoothMath.skin(224, 187, 160) > 0.95f);
        assertTrue(LocketSkinSmoothMath.skin(198, 150, 115) > 0.95f);
        assertTrue(LocketSkinSmoothMath.skin(120, 80, 60) > 0.95f);
        assertEquals(0f, LocketSkinSmoothMath.skin(60, 110, 180), 0f);
        assertEquals(0f, LocketSkinSmoothMath.skin(80, 160, 70), 0f);
        assertEquals(0f, LocketSkinSmoothMath.skin(240, 240, 240), 0f);
        assertEquals(0f, LocketSkinSmoothMath.skin(255, 140, 0), 0f);
        assertTrue(LocketSkinSmoothMath.skin(30, 24, 22) < 0.05f);
    }
}
