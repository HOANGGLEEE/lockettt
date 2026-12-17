// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketBoothTest.java
// Java / JUnit 4 / Photobooth frames: cells, order, taps and frames added by the user

package app.zaxor.extension.locket;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

public class LocketBoothTest {

    private static final int N = 60;

    private static void clear(boolean[] points, int l, int t, int r, int b) {
        for (int y = t; y < b; y++) {
            for (int x = l; x < r; x++) {
                points[y * N + x] = true;
            }
        }
    }

    @Test
    public void everyFrameHasItsOwnIdAndCellsInsideThePicture() {
        Set<String> ids = new HashSet<>();
        for (LocketBoothFrames.Group group : LocketBoothFrames.groups()) {
            for (LocketBoothFrame frame : group.frames) {
                assertTrue(frame.id, ids.add(frame.id));
                assertTrue(frame.id, frame.cells.size() >= 1 && frame.cells.size() <= 4);
                assertFalse(frame.id, LocketBoothImports.isOwn(frame));
                for (LocketBoothFrame.Cell cell : frame.cells) {
                    assertTrue(frame.id, cell.left >= 0f && cell.top >= 0f && cell.right <= 1f && cell.bottom <= 1f);
                    assertTrue(frame.id, cell.width() > 0.15f && cell.height() > 0.15f);
                }
                assertEquals(frame, LocketBoothFrames.find(frame.id));
            }
        }
        assertEquals(30, ids.size());
    }

    @Test
    public void cellsFillInOrderAndAnEmptiedOneComesNext() {
        Object[] photos = new Object[4];
        assertEquals(0, LocketBooth.nextEmpty(photos));
        photos[0] = photos[1] = photos[2] = photos[3] = "photo";
        assertEquals(-1, LocketBooth.nextEmpty(photos));
        photos[2] = null;
        assertEquals(2, LocketBooth.nextEmpty(photos));
    }

    @Test
    public void aTapFindsItsCell() {
        List<LocketBoothFrame.Cell> cells = LocketBoothFrames.find("co_dien").cells;
        assertEquals(0, LocketBooth.cellAt(cells, 0.25f, 0.25f));
        assertEquals(1, LocketBooth.cellAt(cells, 0.75f, 0.25f));
        assertEquals(2, LocketBooth.cellAt(cells, 0.25f, 0.70f));
        assertEquals(-1, LocketBooth.cellAt(cells, 0.50f, 0.98f));
    }

    @Test
    public void aTapInACellPointsAtTheSameSpotOfTheViewfinder() {
        LocketBoothFrame.Cell square = LocketBoothFrame.Cell.rect(0.5f, 0.5f, 0.9f, 0.9f, 0f);
        assertArrayEquals(new float[]{0.5f, 0.5f}, square.toViewfinder(0.7f, 0.7f), 0.001f);
        assertArrayEquals(new float[]{0f, 0f}, square.toViewfinder(0.5f, 0.5f), 0.001f);
        // A tall cell shows the full height and only the middle of the width.
        LocketBoothFrame.Cell tall = LocketBoothFrame.Cell.rect(0.1f, 0.1f, 0.3f, 0.9f, 0f);
        assertArrayEquals(new float[]{0.375f, 0f}, tall.toViewfinder(0.1f, 0.1f), 0.001f);
        // A turned cell is turned back.
        LocketBoothFrame.Cell turned = LocketBoothFrame.Cell.tilted(0.2f, 0.2f, 0.6f, 0.6f, 90f);
        assertArrayEquals(new float[]{0f, 0.5f}, turned.toViewfinder(0.4f, 0.2f), 0.001f);
    }

    @Test
    public void seeThroughAreasBecomeCellsInReadingOrder() {
        boolean[] points = new boolean[N * N];
        clear(points, 32, 5, 55, 27);
        clear(points, 5, 6, 28, 28);
        clear(points, 5, 33, 28, 55);
        clear(points, 32, 33, 55, 55);
        clear(points, 29, 29, 31, 31);
        List<LocketBoothFrame.Cell> cells = LocketBoothImports.findCells(points, N);
        assertEquals("the small gap in the middle is no cell", 4, cells.size());
        assertTrue(cells.get(0).left < 0.2f && cells.get(0).top < 0.2f);
        assertTrue(cells.get(1).left > 0.4f && cells.get(1).top < 0.2f);
        assertTrue(cells.get(2).left < 0.2f && cells.get(2).top > 0.4f);
        assertTrue(cells.get(3).left > 0.4f && cells.get(3).top > 0.4f);
    }

    @Test
    public void theOutsideOfAFrameIsNoCellUnlessThereIsNothingElse() {
        boolean[] points = new boolean[N * N];
        java.util.Arrays.fill(points, true);
        for (int y = 6; y < 54; y++) {
            for (int x = 6; x < 54; x++) {
                points[y * N + x] = false;
            }
        }
        clear(points, 12, 12, 48, 48);
        List<LocketBoothFrame.Cell> cells = LocketBoothImports.findCells(points, N);
        assertEquals(1, cells.size());
        assertEquals(0.2f, cells.get(0).left, 0.02f);

        java.util.Arrays.fill(points, true);
        cells = LocketBoothImports.findCells(points, N);
        assertEquals(1, cells.size());
        assertTrue(cells.get(0).isFullBleed());
        assertTrue(LocketBoothImports.findCells(new boolean[N * N], N).isEmpty());
    }

    @Test
    public void cellsSurviveSavingAndLoading() {
        List<LocketBoothFrame.Cell> cells = LocketBoothFrames.find("ba_o").cells;
        List<LocketBoothFrame.Cell> read = LocketBoothImports.parse(LocketBoothImports.format(cells));
        assertEquals(3, read.size());
        assertEquals(cells.get(2).bottom, read.get(2).bottom, 0.0001f);
        assertTrue(LocketBoothImports.parse("").isEmpty());
    }

    @Test
    public void theTwoButtonsDoNotShareAPoint() {
        float[] open = LocketBooth.buttonRect(1440f, 4f);
        float[] close = LocketBooth.closeRect(1440f, 4f);
        float between = (open[2] + close[0]) * 0.5f;
        float y = (open[1] + open[3]) * 0.5f;
        assertTrue(LocketBooth.isOnButton(open, between - 1f, y, 4f));
        assertFalse(LocketBooth.isOnButton(close, between - 1f, y, 4f));
        assertTrue(LocketBooth.isOnButton(close, between + 1f, y, 4f));
        assertFalse(LocketBooth.isOnButton(open, between + 1f, y, 4f));
    }

    @Test
    public void aSlowCopyLeavesTimeForTheRestOfTheScreen() {
        assertEquals(28L, LocketBooth.pauseAfter(5L));
        assertEquals(40L, LocketBooth.pauseAfter(40L));
    }

    @Test
    public void countdownChoicesGoRound() {
        assertEquals(3, LocketBoothSheet.nextSeconds(0));
        assertEquals(5, LocketBoothSheet.nextSeconds(3));
        assertEquals(10, LocketBoothSheet.nextSeconds(7));
        assertEquals(0, LocketBoothSheet.nextSeconds(10));
        assertEquals("3", LocketPatchOption.BOOTH_TIMER_SEC.defaultValue);
        assertEquals("true", LocketPatchOption.BOOTH_QUICK_BUTTON.defaultValue);
    }
}
