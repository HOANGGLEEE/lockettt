// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketInstantReviewTest.java
// Java / JUnit4 (JVM) / Unit tests for matching the sensor photo to the viewfinder picture it replaces

package app.zaxor.extension.locket;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;

public class LocketInstantReviewTest {

    private static final int N = LocketInstantReview.GRID;

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    /** An uneven scene: a bright sky, a dark figure left of the middle and a lamp in the lower right corner. */
    private static float[] scene(float shiftX, float gain, float offset) {
        float[] luma = new float[N * N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float sx = x - shiftX;
                float value = 190f - 6f * y;
                value -= 110f * (float) Math.exp(-((sx - 6f) * (sx - 6f) / 8f + (y - 12f) * (y - 12f) / 30f));
                value += 90f * (float) Math.exp(-((sx - 16f) * (sx - 16f) + (y - 16f) * (y - 16f)) / 5f);
                luma[y * N + x] = value * gain + offset;
            }
        }
        return luma;
    }

    private static float[] flat(float value) {
        float[] luma = new float[N * N];
        java.util.Arrays.fill(luma, value);
        return luma;
    }

    private static LocketInstantReview.Match assertMatch(int turns, boolean mirror, float[] grab, float[] still) {
        return assertMatch(turns, mirror, grab, still, 0);
    }

    private static LocketInstantReview.Match assertMatch(
            int turns, boolean mirror, float[] grab, float[] still, int hold) {
        LocketInstantReview.Match match = LocketInstantReview.pickMatch(grab, still, hold);
        assertEquals(turns, match.turns);
        assertEquals(mirror, match.mirror);
        return match;
    }

    @Test
    public void lumaIsAveragedPerCellAndIgnoresAlpha() {
        int white = 0xffffffff;
        int black = 0xff000000;
        assertArrayEquals(new float[]{255f, 0f, 127.5f, 0.587f * 255f}, LocketInstantReview.cellMeans(
                LocketInstantReview.toLuma(new int[]{
                        white, white, black, black,
                        white, 0x00ffffff, black, black,
                        white, black, 0xff00ff00, 0xff00ff00,
                        black, white, 0xff00ff00, 0xff00ff00}), 4, 2), 0.01f);
    }

    /** A bright card on a dark table whose border is {@code softPx} wide, with grain of the given strength. */
    private static float[] card(float softPx, float grain) {
        int side = LocketInstantReview.COMPARE_SIDE;
        java.util.Random random = new java.util.Random(7L);
        float[] luma = new float[side * side];
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                float inside = Math.min(Math.min(x - 90f, 270f - x), Math.min(y - 90f, 270f - y));
                float edge = Math.max(0f, Math.min(1f, 0.5f + inside / softPx));
                luma[y * side + x] = 60f + 130f * edge + grain * (float) random.nextGaussian();
            }
        }
        return luma;
    }

    private static float edges(float softPx, float grain) {
        return LocketInstantReview.edgeStrength(card(softPx, grain), LocketInstantReview.COMPARE_SIDE, N);
    }

    @Test
    public void aPhotoTakenWhileFocusingIsSofterThanTheViewfinderPicture() {
        assertTrue("Same focus", edges(2f, 0f) / edges(2f, 0f) >= LocketInstantReview.MIN_SHARPNESS);
        assertTrue("Out of focus", edges(16f, 0f) / edges(2f, 0f) < LocketInstantReview.MIN_SHARPNESS);
        assertTrue("Grain is no detail", edges(2f, 0f) / edges(2f, 5f) > 0.8f);
    }

    @Test
    public void transformMirrorsFirstAndTurnsClockwise() {
        float[] in = {1, 2, 3, 4};
        assertArrayEquals(in, LocketInstantReview.transform(in, 2, 0, false), 0f);
        assertArrayEquals(new float[]{3, 1, 4, 2}, LocketInstantReview.transform(in, 2, 1, false), 0f);
        assertArrayEquals(new float[]{4, 3, 2, 1}, LocketInstantReview.transform(in, 2, 2, false), 0f);
        assertArrayEquals(new float[]{2, 1, 4, 3}, LocketInstantReview.transform(in, 2, 0, true), 0f);
        assertArrayEquals(new float[]{4, 2, 3, 1}, LocketInstantReview.transform(in, 2, 1, true), 0f);
        assertArrayEquals("The input stays untouched", new float[]{1, 2, 3, 4}, in, 0f);
    }

    @Test
    public void samePictureMatchesDespiteToneAndSmallMovement() {
        float[] grab = scene(0f, 1f, 0f);
        assertEquals(1f, assertMatch(0, false, grab, scene(0f, 1f, 0f)).score, 0.001f);
        assertTrue(assertMatch(0, false, grab, scene(0f, 1.2f, -25f)).score > 0.95f);
        assertTrue(assertMatch(0, false, grab, scene(0.4f, 1f, 0f)).score > 0.9f);
    }

    @Test
    public void sidewaysAndMirroredPhotosAreTurnedBackToTheViewfinderPicture() {
        float[] grab = scene(0f, 1f, 0f);
        for (int turns = 0; turns < 4; turns++) {
            // A still that was turned by the remaining quarters needs `turns` more to look like the grab.
            assertMatch(turns, false, grab, LocketInstantReview.transform(grab, N, (4 - turns) % 4, false), turns);
            assertMatch(turns, false, grab, LocketInstantReview.transform(grab, N, (4 - turns) % 4, false));
        }
        assertMatch(0, true, grab, LocketInstantReview.transform(grab, N, 0, true));
    }

    @Test
    public void aSidewaysPhoneTurnsEvenAnAlmostRoundSubject() {
        float[] grab = new float[N * N];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                float dx = x - 9.5f;
                float dy = y - 9.5f;
                grab[y * N + x] = 200f - 120f * (float) Math.exp(-(dx * dx / 18f + dy * dy / 30f)) - y;
            }
        }
        for (int turns = 1; turns <= 3; turns += 2) {
            float[] still = LocketInstantReview.transform(grab, N, 4 - turns, false);
            assertTrue("The pictures alone cannot tell", LocketInstantReview.similarity(grab, still) > 0.75f);
            assertMatch(turns, false, grab, still, turns);
        }
        assertMatch(2, false, grab, LocketInstantReview.transform(grab, N, 2, false), 2);
        assertMatch(0, false, grab, grab, 0);
    }

    @Test
    public void anotherSceneIsRejected() {
        float[] grab = scene(0f, 1f, 0f);
        float[] other = new float[N * N];
        for (int i = 0; i < other.length; i++) {
            other[i] = ((i % N) / 5 + (i / N) / 5) % 2 == 0 ? 200f : 40f;
        }
        assertTrue(assertMatch(0, false, grab, other).score < LocketInstantReview.MIN_MATCH);
        assertTrue("Covered lens", assertMatch(0, false, grab, flat(5f)).score < LocketInstantReview.MIN_MATCH);
    }

    @Test
    public void plainWallsMatchEvenWithNoise() {
        float[] noisy = flat(90f);
        for (int i = 0; i < noisy.length; i++) {
            noisy[i] += (i * 31 % 7) / 7f - 0.5f;
        }
        assertTrue(assertMatch(0, false, flat(120f), noisy).score > 0.9f);
    }

    @Test
    public void replacementCoversTheUploadWithoutShrinkingTheGrab() {
        assertEquals(1920, LocketInstantReview.targetSide(1440, 1920));
        assertEquals(1440, LocketInstantReview.targetSide(1440, 1020));
        assertEquals(1440, LocketInstantReview.targetSide(1440, 0));
        assertEquals(2160, LocketInstantReview.targetSide(1440, 4000));
    }

    @Test
    public void onlyAFinishedJpegIsReplaced() throws Exception {
        File file = folder.newFile("nitro_image_1.jpg");
        assertFalse("Created but empty", LocketInstantReview.isCompleteJpeg(file));
        Files.write(file.toPath(), new byte[]{(byte) 0xff, (byte) 0xd8, 1, 2, 3});
        assertFalse("Still being written", LocketInstantReview.isCompleteJpeg(file));
        Files.write(file.toPath(), new byte[]{(byte) 0xff, (byte) 0xd8, 1, 2, 3, (byte) 0xff, (byte) 0xd9});
        assertTrue(LocketInstantReview.isCompleteJpeg(file));
        assertFalse(LocketInstantReview.isCompleteJpeg(new File(folder.getRoot(), "gone.jpg")));
    }

    @Test
    public void cropIsSkippedOnlyWhenTheSquareFileWasResized() {
        assertTrue(LocketPhotoProcessor.isResizedSquare(1920, 1920, 1440.0, 1440.0));
        assertTrue(LocketPhotoProcessor.isResizedSquare(1080, 1080, 1440.0, 1440.0));
        assertFalse(LocketPhotoProcessor.isResizedSquare(1440, 1440, 1440.0, 1440.0));
        assertFalse("Untouched sensor photo", LocketPhotoProcessor.isResizedSquare(2464, 3280, 2464.0, 2464.0));
        assertFalse("Not a square crop", LocketPhotoProcessor.isResizedSquare(1920, 1920, 1440.0, 1080.0));
    }

    @Test
    public void withoutAShotEverythingStaysStock() {
        Object lifecycle = new Object();
        assertTrue(LocketInstantReview.keepCameraOpen(lifecycle, true));
        assertFalse("Nothing is being taken", LocketInstantReview.keepCameraOpen(lifecycle, false));
        assertFalse(LocketInstantReview.isStillUrgent());
        assertNull(LocketInstantReview.awaitSharper("nitro_image_1.jpg", 0L));
    }
}
