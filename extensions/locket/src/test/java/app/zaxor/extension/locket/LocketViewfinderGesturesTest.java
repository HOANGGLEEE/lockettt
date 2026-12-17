// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketViewfinderGesturesTest.java
// Java / JUnit 4 / Gesture rules on the viewfinder and the filter strength slider

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocketViewfinderGesturesTest {

    private static final float DENSITY = 3.5f;

    private static float dp(float value) {
        return value * DENSITY;
    }

    @Test
    public void smallMovesWaitUntilTheGestureIsClear() {
        assertEquals(LocketViewfinderGestures.UNDECIDED, LocketViewfinderGestures.classify(dp(10), dp(4), DENSITY));
        assertEquals(LocketViewfinderGestures.UNDECIDED, LocketViewfinderGestures.classify(dp(-3), dp(12), DENSITY));
    }

    @Test
    public void movesAreSortedBySide() {
        assertEquals(LocketViewfinderGestures.SIDEWAYS, LocketViewfinderGestures.classify(dp(-40), dp(8), DENSITY));
        assertEquals(LocketViewfinderGestures.SIDEWAYS, LocketViewfinderGestures.classify(dp(30), dp(-10), DENSITY));
        assertEquals(LocketViewfinderGestures.UP_DOWN, LocketViewfinderGestures.classify(dp(5), dp(-40), DENSITY));
        assertEquals(LocketViewfinderGestures.UP_DOWN, LocketViewfinderGestures.classify(dp(-8), dp(20), DENSITY));
        // A slanted swipe is left to Locket.
        assertEquals(LocketViewfinderGestures.SLANTED, LocketViewfinderGestures.classify(dp(30), dp(30), DENSITY));
    }

    @Test
    public void swipeLeftGoesToTheNextFilter() {
        assertEquals(1, LocketViewfinderGestures.filterStep(dp(-80), DENSITY));
        assertEquals(-1, LocketViewfinderGestures.filterStep(dp(80), DENSITY));
        assertEquals(0, LocketViewfinderGestures.filterStep(dp(-40), DENSITY));
    }

    @Test
    public void draggingUpBrightens() {
        float stop = dp(LocketViewfinderGestures.DP_PER_EV);
        assertEquals(10, LocketViewfinderGestures.exposureAfterDrag(0, -stop, DENSITY));
        assertEquals(-5, LocketViewfinderGestures.exposureAfterDrag(0, stop / 2f, DENSITY));
        assertEquals(15, LocketViewfinderGestures.exposureAfterDrag(5, -stop, DENSITY));
        assertEquals(20, LocketViewfinderGestures.exposureAfterDrag(0, -stop * 5f, DENSITY));
        assertEquals(-20, LocketViewfinderGestures.exposureAfterDrag(0, stop * 5f, DENSITY));
        assertEquals(0, LocketViewfinderGestures.exposureAfterDrag(0, 0f, DENSITY));
    }

    @Test
    public void exposureStopsBecomeCameraSteps() {
        // VisionCamera's setExposureBias takes CameraX's compensation index, not stops.
        assertEquals(12, LocketCameraProController.exposureIndexFor(2.0, 1d / 6d, -12, 12));
        assertEquals(3, LocketCameraProController.exposureIndexFor(0.5, 1d / 6d, -12, 12));
        assertEquals(-4, LocketCameraProController.exposureIndexFor(-0.7, 1d / 6d, -12, 12));
        assertEquals(12, LocketCameraProController.exposureIndexFor(3.0, 1d / 6d, -12, 12));
        assertEquals(-12, LocketCameraProController.exposureIndexFor(-3.0, 1d / 6d, -12, 12));
        assertEquals(3, LocketCameraProController.exposureIndexFor(1.0, 1d / 3d, -6, 6));
        assertEquals(0, LocketCameraProController.exposureIndexFor(0.0, 1d / 6d, -12, 12));
        // Step unknown: a sixth of a stop over a wide range, a third over a narrow one.
        assertEquals(6, LocketCameraProController.exposureIndexFor(1.0, 0d, -24, 24));
        assertEquals(3, LocketCameraProController.exposureIndexFor(1.0, 0d, -6, 6));
    }

    @Test
    public void strengthMovesInStepsAcrossTheTrack() {
        float track = 1000f;
        assertEquals(60, LocketFilterStrip.strengthAfterDrag(100, -track / 2f, track));
        assertEquals(100, LocketFilterStrip.strengthAfterDrag(50, track, track));
        assertEquals(20, LocketFilterStrip.strengthAfterDrag(40, -track, track));
        assertEquals(75, LocketFilterStrip.strengthAfterDrag(75, 3f, track));
        for (float dx = -track; dx <= track; dx += 37f) {
            int value = LocketFilterStrip.strengthAfterDrag(100, dx, track);
            assertTrue(value >= 20 && value <= 100 && value % LocketFilterStrip.STRENGTH_STEP == 0);
        }
    }

    @Test
    public void softerSensorPhotosKeepTheViewfinderPicture() {
        // Measured on the phone: 0.59 and 0.82 looked blurrier than the viewfinder, 1.00 did not.
        assertTrue(LocketInstantReview.keepsGrab(0.59f, true));
        assertTrue(LocketInstantReview.keepsGrab(0.82f, true));
        assertTrue(!LocketInstantReview.keepsGrab(1.00f, true));
        assertTrue(!LocketInstantReview.keepsGrab(0.59f, false));
        assertEquals("true", LocketPatchOption.CAMERA_KEEP_SHARPER.defaultValue);
    }

    @Test
    public void newOptionsAreOnByDefault() {
        LocketPatchOption[] options = {
                LocketPatchOption.VIEWFINDER_SWIPE_FILTER,
                LocketPatchOption.FOCUS_DRAG_EXPOSURE,
                LocketPatchOption.GALLERY_HOLD_CAMERA,
        };
        for (LocketPatchOption option : options) {
            assertEquals(option.id, "true", option.defaultValue);
        }
    }
}
