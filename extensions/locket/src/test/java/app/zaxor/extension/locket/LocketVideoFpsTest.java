// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketVideoFpsTest.java
// Java / JUnit 4 / Which camera frame rate is taken for 60 fps

package app.zaxor.extension.locket;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LocketVideoFpsTest {

    /** The back camera of the OPPO Find X8 Ultra. */
    private static final int[][] BACK = {{10, 10}, {10, 15}, {15, 15}, {10, 22}, {10, 24}, {24, 24}, {10, 30},
            {30, 30}, {10, 60}, {60, 60}};
    /** The same camera next to a stream that only reaches 30 fps, as the front camera with full-size photos. */
    private static final int[][] ONLY_30 = {{10, 10}, {10, 15}, {15, 15}, {10, 24}, {24, 24}, {10, 30}, {30, 30}};

    private static int[] chosen(int[][] offered, boolean fixed) {
        int index = LocketVideoFps.choose(offered, fixed);
        return index < 0 ? null : offered[index];
    }

    @Test
    public void theDarkGetsRoomUnlessTheRateIsFixed() {
        assertArrayEquals(new int[]{10, 60}, chosen(BACK, false));
        assertArrayEquals(new int[]{60, 60}, chosen(BACK, true));
    }

    @Test
    public void aCameraWithoutMoreThan30StaysAsItIs() {
        assertEquals(-1, LocketVideoFps.choose(ONLY_30, false));
        assertEquals(-1, LocketVideoFps.choose(ONLY_30, true));
        assertEquals(-1, LocketVideoFps.choose(new int[0][], false));
    }

    @Test
    public void theSlowestRateIsAsCloseTo30AsThereIs() {
        int[][] phone = {{7, 60}, {24, 60}, {30, 60}, {60, 60}, {30, 120}, {120, 120}};
        assertArrayEquals(new int[]{30, 60}, chosen(phone, false));
        assertArrayEquals(new int[]{60, 60}, chosen(phone, true));
        assertArrayEquals("only a fixed one", new int[]{60, 60}, chosen(new int[][]{{30, 30}, {60, 60}}, false));
        assertArrayEquals("48 fps is the most", new int[]{48, 48}, chosen(new int[][]{{30, 30}, {48, 48}}, false));
    }

    @Test
    public void sixtyIsRecordedAtNoMoreThan1080() {
        assertEquals(1080, LocketVideoHelper.recordingShortSide(2160, true));
        assertEquals(720, LocketVideoHelper.recordingShortSide(720, true));
        assertEquals(2160, LocketVideoHelper.recordingShortSide(2160, false));
    }

    @Test
    public void sixtyIsAChoiceAndNotTheDefault() {
        StringBuilder choices = new StringBuilder();
        for (LocketPatchOption.Preset preset : LocketPatchOption.HQ_VIDEO_FPS.presets) {
            choices.append(preset.value).append(' ');
        }
        assertEquals(LocketVideoFps.STOCK + " " + LocketVideoFps.AUTO + " " + LocketVideoFps.FIXED + " ", choices.toString());
        assertEquals(LocketVideoFps.STOCK, LocketPatchOption.HQ_VIDEO_FPS.defaultValue);
    }
}
