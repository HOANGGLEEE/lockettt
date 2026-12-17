// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketZoomRowTest.java
// Java / JUnit4 (JVM) / Unit tests for the focal length buttons below the viewfinder

package app.zaxor.extension.locket;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocketZoomRowTest {

    private static final double[] STOPS = {0.6, 1, 2, 3, 6};

    @Test
    public void rowFitsBetweenViewfinderAndShutterOnTheFindX8Ultra() {
        // Viewfinder 1440x1440 px at density 4; the shutter ring starts 215 px below it.
        int[] row = LocketZoomRow.placeRow(1440, 1440, 4f, STOPS.length);
        assertEquals("Centred", 1440, row[0] + row[2]);
        assertTrue("Below the viewfinder", row[1] >= 1440 + 16);
        assertTrue("Above the shutter", row[3] <= 1440 + 215 - 16);
        assertTrue("Inside the screen", row[0] > 0);
    }

    @Test
    public void everyPartOfTheRowBelongsToOneButton() {
        assertEquals(-1, LocketZoomRow.indexAt(-1f, 500f, 5));
        assertEquals(0, LocketZoomRow.indexAt(0f, 500f, 5));
        assertEquals(0, LocketZoomRow.indexAt(99f, 500f, 5));
        assertEquals(1, LocketZoomRow.indexAt(100f, 500f, 5));
        assertEquals(4, LocketZoomRow.indexAt(499f, 500f, 5));
        assertEquals(-1, LocketZoomRow.indexAt(500f, 500f, 5));
        assertEquals(-1, LocketZoomRow.indexAt(0f, 0f, 0));
    }

    @Test
    public void onlyStopsOfTheCurrentLensAreShown() {
        assertArrayEquals(STOPS, LocketZoomRow.supportedStops(STOPS, 0.6, 20), 0);
        assertArrayEquals("Front camera", new double[]{1, 2, 3, 6}, LocketZoomRow.supportedStops(STOPS, 1, 10), 0);
        assertEquals(0, LocketZoomRow.supportedStops(STOPS, 30, 40).length);
    }

    @Test
    public void zoomBetweenTwoStopsIsShownOnTheLowerOne() {
        assertEquals(0, LocketZoomRow.activeIndex(STOPS, 0.6));
        assertEquals(1, LocketZoomRow.activeIndex(STOPS, 1.0));
        assertEquals(1, LocketZoomRow.activeIndex(STOPS, 1.7));
        assertEquals("Rounding error", 3, LocketZoomRow.activeIndex(STOPS, 2.9999999));
        assertEquals(4, LocketZoomRow.activeIndex(STOPS, 12.0));
        assertEquals("1.7×", LocketZoomRow.label(1, 1.7, true));
        assertEquals("3×", LocketZoomRow.label(3, 2.9999999, true));
        assertEquals("0.6", LocketZoomRow.label(0.6, 1.7, false));
        assertEquals("6", LocketZoomRow.label(6, 1.7, false));
    }

    @Test
    public void dialHasTheScaleOfTheStockCamera() {
        // Read off a screenshot of the OPPO camera app at 1.2x.
        assertEquals(0f, LocketZoomDial.angleOf(1.2, 1.2), 0.001f);
        assertEquals(-19.7f, LocketZoomDial.angleOf(0.6, 1.2), 1f);
        assertEquals(13.9f, LocketZoomDial.angleOf(2, 1.2), 1f);
        assertEquals(25f, LocketZoomDial.angleOf(3, 1.2), 1f);
        assertEquals(44.4f, LocketZoomDial.angleOf(6, 1.2), 1f);
        assertEquals(58.4f, LocketZoomDial.angleOf(10, 1.2), 1f);
    }

    @Test
    public void draggingTheDialLeftZoomsIn() {
        assertEquals(1.0, LocketZoomDial.zoomAfterDrag(1, 0f, 4f, 0.6, 10), 1e-9);
        assertTrue(LocketZoomDial.zoomAfterDrag(1, -200f, 4f, 0.6, 10) > 1.3);
        assertTrue(LocketZoomDial.zoomAfterDrag(1, 100f, 4f, 0.6, 10) < 0.9);
        assertEquals(0.6, LocketZoomDial.zoomAfterDrag(1, 5000f, 4f, 0.6, 10), 1e-9);
        assertEquals(10, LocketZoomDial.zoomAfterDrag(1, -5000f, 4f, 0.6, 10), 1e-9);
        // The scale must stay under the finger: what was 100 px beside the middle is in the middle afterwards.
        double there = LocketZoomDial.zoomAfterDrag(2, -100f, 4f, 0.6, 10);
        assertEquals(Math.toDegrees(100 / (LocketZoomDial.RADIUS_DP * 4f)), LocketZoomDial.angleOf(there, 2), 0.01);
    }

    @Test
    public void dialHoldsOnToAStopOnlyWhenAlmostThere() {
        assertEquals(3, LocketZoomDial.snap(2.96, STOPS), 0);
        assertEquals(3, LocketZoomDial.snap(3.05, STOPS), 0);
        assertEquals(2.8, LocketZoomDial.snap(2.8, STOPS), 0);
    }

    @Test
    public void focalLengthsMatchTheStockCamera() {
        assertEquals(15, LocketZoomDial.focalLength(0.6));
        assertEquals(23, LocketZoomDial.focalLength(1));
        assertEquals(28, LocketZoomDial.focalLength(1.2));
        assertEquals(70, LocketZoomDial.focalLength(3));
        assertEquals(135, LocketZoomDial.focalLength(6));
        assertEquals(70, LocketZoomDial.lensFocalLength(3));
        assertEquals("2x has no lens of its own", 0, LocketZoomDial.lensFocalLength(2));
    }

    @Test
    public void dialNamesItsUpperEnd() {
        assertArrayEquals("Rear", new double[]{0.6, 1, 2, 3, 6, 10, 20}, LocketZoomRow.dialStops(STOPS, 20), 0);
        assertArrayEquals("Front", new double[]{1, 2, 10}, LocketZoomRow.dialStops(new double[]{1, 2}, 10), 0);
        assertArrayEquals(new double[]{0.6, 1, 2, 3, 6, 8}, LocketZoomRow.dialStops(STOPS, 8), 0);
        assertArrayEquals(STOPS, LocketZoomRow.dialStops(STOPS, 6), 0);
    }

    @Test
    public void marksOfTheDialMeetTenAndTwenty() {
        int tenths = 6;
        boolean ten = false;
        while (tenths < 200) {
            ten |= tenths == 100;
            tenths += LocketZoomDial.tickStep(tenths);
        }
        assertTrue(ten);
        assertEquals(200, tenths);
    }

    @Test
    public void dialEndsAboveTheShutter() {
        assertTrue(LocketZoomDial.BAND_DP - LocketZoomDial.TOP_ABOVE_EDGE_DP <= 215f / 4f - 4f);
    }

    @Test
    public void everyZoomValueOfTheScriptReachesTheCameraWhileTheDialIsIdle() {
        assertFalse(LocketZoomRow.onZoomRequested(2.5));
        assertFalse(LocketZoomRow.onZoomRequested(1.0));
    }
}
