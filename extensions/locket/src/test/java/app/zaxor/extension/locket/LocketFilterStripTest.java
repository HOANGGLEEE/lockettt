// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketFilterStripTest.java
// Java / JUnit 4 / Layout of the filter row on the viewfinder

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class LocketFilterStripTest {

    private static final float DENSITY = 4f;
    private static final float VIEWFINDER = 1400f;
    private static final float PANEL_WIDTH = VIEWFINDER - 2f * 12f * DENSITY;
    private static final int COUNT = LocketPhotoProcessor.FILTER_ORDER.length;

    @Test
    public void rowEndsAboveTheRoundButton() {
        float[] row = LocketFilterStrip.panelRect(VIEWFINDER, VIEWFINDER, DENSITY);
        float[] button = LocketGridDrawable.computeDrawerAnchorRect(VIEWFINDER, VIEWFINDER, DENSITY);
        assertTrue(row[3] < button[1]);
        assertTrue(row[0] > 0f && row[2] < VIEWFINDER && row[1] > VIEWFINDER * 0.5f);
    }

    @Test
    public void everyFilterCanBeScrolledIntoViewAndTapped() {
        for (int i = 0; i < COUNT; i++) {
            int scroll = LocketFilterStrip.scrollToCenter(i, PANEL_WIDTH, DENSITY);
            assertEquals(scroll, LocketFilterStrip.clampScroll(scroll, PANEL_WIDTH, DENSITY));
            boolean found = false;
            for (float x = 0f; x < PANEL_WIDTH; x += 4f) {
                found |= LocketFilterStrip.indexAt(x, scroll, DENSITY) == i;
            }
            assertTrue("filter " + i, found);
        }
    }

    @Test
    public void middleOfTheRowIsTheCenteredFilter() {
        int middle = COUNT / 2;
        int scroll = LocketFilterStrip.scrollToCenter(middle, PANEL_WIDTH, DENSITY);
        assertEquals(middle, LocketFilterStrip.indexAt(PANEL_WIDTH * 0.5f, scroll, DENSITY));
    }

    @Test
    public void nothingIsHitBesideTheFilters() {
        assertEquals(-1, LocketFilterStrip.indexAt(0f, 0, DENSITY));
        assertEquals(-1, LocketFilterStrip.indexAt(COUNT * LocketFilterStrip.CELL_DP * DENSITY + 40f, 0, DENSITY));
    }

    @Test
    public void scrollStopsAtBothEnds() {
        assertEquals(0, LocketFilterStrip.clampScroll(-50, PANEL_WIDTH, DENSITY));
        int max = LocketFilterStrip.maxScroll(PANEL_WIDTH, DENSITY);
        assertTrue(max > 0);
        assertEquals(max, LocketFilterStrip.clampScroll(max + 50, PANEL_WIDTH, DENSITY));
        assertEquals(0, LocketFilterStrip.maxScroll(100_000f, DENSITY));
    }

    @Test
    public void everyFilterHasItsOwnShortName() {
        for (boolean vietnamese : new boolean[]{true, false}) {
            Set<String> names = new HashSet<>();
            for (String filter : LocketPhotoProcessor.FILTER_ORDER) {
                String name = LocketFilterStrip.label(filter, vietnamese);
                assertTrue(name, name.length() <= 10);
                assertTrue(name, names.add(name));
            }
        }
    }
}
