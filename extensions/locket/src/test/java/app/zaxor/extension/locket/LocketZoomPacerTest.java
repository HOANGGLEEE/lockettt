// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketZoomPacerTest.java
// Java / JUnit4 (JVM) / Unit tests for zoom command pacing

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class LocketZoomPacerTest {

    private static final double FRAME_MS = 1000d / 120d;

    /** Replays the zoom pill: 300 ms from {@code from} to {@code to}, one value per 120 Hz frame. */
    private static List<double[]> replayPill(double from, double to, boolean jump) {
        LocketZoomPacer.Gate gate = new LocketZoomPacer.Gate();
        List<double[]> sent = new ArrayList<>();
        long flushAt = -1L;
        int frame = 0;
        for (long now = 1000L; now <= 2000L; now++) {
            if (flushAt >= 0L && now >= flushAt) {
                double held = gate.take(now);
                if (!Double.isNaN(held)) {
                    sent.add(new double[]{now, held});
                }
                flushAt = -1L;
            }
            while (frame <= 36 && now >= 1000d + frame * FRAME_MS) {
                double value = from + (to - from) * Math.min(1d, frame / 36d);
                long delay = gate.offer(value, now, jump);
                if (delay < 0L) {
                    sent.add(new double[]{now, value});
                    flushAt = -1L;
                } else {
                    flushAt = now + delay;
                }
                frame++;
            }
        }
        return sent;
    }

    @Test
    public void smoothModeSendsOneCommandPerPreviewFrameAndEndsOnTarget() {
        List<double[]> sent = replayPill(1d, 3d, false);
        assertTrue("Expected about 10 commands, got " + sent.size(), sent.size() >= 8 && sent.size() <= 11);
        for (int i = 1; i < sent.size(); i++) {
            assertTrue(sent.get(i)[0] - sent.get(i - 1)[0] >= LocketZoomPacer.SMOOTH_INTERVAL_MS);
            assertTrue(sent.get(i)[1] > sent.get(i - 1)[1]);
        }
        assertEquals(3d, sent.get(sent.size() - 1)[1], 0d);
    }

    @Test
    public void jumpModeSendsOnlyTheTarget() {
        List<double[]> sent = replayPill(0.6d, 3d, true);
        assertEquals(1, sent.size());
        assertEquals(3d, sent.get(0)[1], 0d);
    }

    @Test
    public void jumpModeStillFollowsALongPinch() {
        LocketZoomPacer.Gate gate = new LocketZoomPacer.Gate();
        assertEquals(LocketZoomPacer.JUMP_SETTLE_MS, gate.offer(1d, 0L, true));
        assertEquals(0L, gate.offer(2d, LocketZoomPacer.JUMP_MAX_WAIT_MS, true));
        assertEquals(2d, gate.take(LocketZoomPacer.JUMP_MAX_WAIT_MS), 0d);
    }

    @Test
    public void aNewerDirectCommandDropsTheHeldOne() {
        LocketZoomPacer.Gate gate = new LocketZoomPacer.Gate();
        assertTrue(gate.offer(1d, 0L, false) < 0L);
        assertEquals(23L, gate.offer(1.5d, 10L, false));
        assertTrue(gate.offer(2d, 40L, false) < 0L);
        assertTrue(Double.isNaN(gate.take(41L)));
    }

    @Test
    public void pacingOptionIsLiveAndTranslated() {
        LocketPatchOption option = LocketPatchOption.ZOOM_COMMAND_PACING;
        assertEquals(LocketPatchFeature.ZOOM_TAP_STOPS, option.feature);
        assertEquals(3, option.presets.length);
        java.util.Locale previous = java.util.Locale.getDefault();
        java.util.Locale.setDefault(new java.util.Locale("vi", "VN"));
        try {
            assertFalse(option.title.equals(LocketI18n.optionTitle(option)));
            assertFalse(option.subtitle.equals(LocketI18n.optionSubtitle(option)));
            for (LocketPatchOption.Preset preset : option.presets) {
                assertFalse(preset.label.equals(LocketI18n.presetLabel(option, preset)));
            }
        } finally {
            java.util.Locale.setDefault(previous);
        }
    }
}
