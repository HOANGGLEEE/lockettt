// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketShutterHapticTest.java
// Java / JUnit 4 / One vibration click per shutter press

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class LocketShutterHapticTest {

    @Before
    public void reset() {
        LocketShutterHaptic.resetForTesting();
    }

    @Test
    public void onePressClicksOnce() {
        assertTrue(LocketShutterHaptic.claim(10_000L));
        assertFalse(LocketShutterHaptic.claim(10_120L));
    }

    @Test
    public void quickSeparatePressesEachClick() {
        assertTrue(LocketShutterHaptic.claim(10_000L));
        assertTrue(LocketShutterHaptic.claim(10_000L + LocketShutterHaptic.REPEAT_MS));
        assertTrue(LocketShutterHaptic.claim(11_000L));
    }

    @Test
    public void onByDefault() {
        assertEquals("true", LocketPatchOption.CAMERA_SHUTTER_HAPTIC.defaultValue);
    }
}
