// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketShutterSoundTest.java
// Java / JUnit 4 / One shutter sound per photo

package app.zaxor.extension.locket;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class LocketShutterSoundTest {

    @Before
    public void reset() {
        LocketMechanicalShutter.resetForTesting();
    }

    @Test
    public void processingAfterAPressStaysQuiet() {
        assertTrue(LocketMechanicalShutter.claim(10_000L, LocketMechanicalShutter.PRESS_WINDOW_MS));
        // The sensor photo of the same shot, even a slow flash photo.
        assertFalse(LocketMechanicalShutter.claim(10_800L, LocketMechanicalShutter.LATE_WINDOW_MS));
        assertFalse(LocketMechanicalShutter.claim(13_900L, LocketMechanicalShutter.LATE_WINDOW_MS));
    }

    @Test
    public void everyPressIsHeard() {
        assertTrue(LocketMechanicalShutter.claim(10_000L, LocketMechanicalShutter.PRESS_WINDOW_MS));
        assertTrue(LocketMechanicalShutter.claim(11_300L, LocketMechanicalShutter.PRESS_WINDOW_MS));
        assertTrue(LocketMechanicalShutter.claim(12_600L, LocketMechanicalShutter.PRESS_WINDOW_MS));
    }

    @Test
    public void processingPlaysWhenNoPressWasHeard() {
        assertTrue(LocketMechanicalShutter.claim(10_000L, LocketMechanicalShutter.LATE_WINDOW_MS));
        assertTrue(LocketMechanicalShutter.claim(20_000L, LocketMechanicalShutter.LATE_WINDOW_MS));
    }
}
