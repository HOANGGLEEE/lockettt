// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketHorizonRedrawTest.java
// Java / JUnit4 (JVM) / Unit tests for when the spirit level repaints the viewfinder

package app.zaxor.extension.locket;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocketHorizonRedrawTest {

    @Test
    public void steadyPhoneDoesNotRepaint() {
        assertFalse(LocketHorizonSensor.hasVisiblyMoved(false, 4.0f, 0f, 4.1f, 0f));
        assertFalse(LocketHorizonSensor.hasVisiblyMoved(true, 0.10f, 0.10f, 0.102f, 0.099f));
    }

    @Test
    public void tiltingRepaintsInEitherDirection() {
        assertTrue(LocketHorizonSensor.hasVisiblyMoved(false, 4.0f, 0f, 4.5f, 0f));
        assertTrue(LocketHorizonSensor.hasVisiblyMoved(false, 4.0f, 0f, 3.5f, 0f));
        assertTrue(LocketHorizonSensor.hasVisiblyMoved(true, 0.10f, 0.10f, 0.10f, 0.12f));
        assertTrue(LocketHorizonSensor.hasVisiblyMoved(true, 0.10f, 0.10f, 0.08f, 0.10f));
    }

    @Test
    public void slowDriftStillRepaintsBecauseItIsComparedWithTheLastDrawnAngle() {
        float drawn = 4.0f;
        int repaints = 0;
        for (int i = 1; i <= 100; i++) {
            float angle = 4.0f + i * 0.05f;
            if (LocketHorizonSensor.hasVisiblyMoved(false, drawn, 0f, angle, 0f)) {
                drawn = angle;
                repaints++;
            }
        }
        assertTrue("Expected about 20 repaints, got " + repaints, repaints >= 15 && repaints <= 21);
    }
}
