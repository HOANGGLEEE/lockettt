// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketFastFlashTest.java
// Java / JUnit 4 / Photos with the flash that use the LED as a steady light

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Locale;

public class LocketFastFlashTest {

    private static final int FLASH_AUTO = 0;
    private static final int FLASH_ON = LocketShutterBoost.FLASH_MODE_ON;
    private static final int FLASH_OFF = 2;
    private static final int ONE_SHOT_FLASH = 0;
    private static final int TORCH = LocketShutterBoost.FLASH_TYPE_TORCH;

    @Test
    public void onlyAPhotoWithTheFlashOnUsesTheLedAsLight() {
        assertEquals(TORCH, LocketShutterBoost.flashTypeFor(FLASH_ON, ONE_SHOT_FLASH, true));
        assertEquals(ONE_SHOT_FLASH, LocketShutterBoost.flashTypeFor(FLASH_ON, ONE_SHOT_FLASH, false));
        assertEquals(ONE_SHOT_FLASH, LocketShutterBoost.flashTypeFor(FLASH_OFF, ONE_SHOT_FLASH, true));
        assertEquals(ONE_SHOT_FLASH, LocketShutterBoost.flashTypeFor(FLASH_AUTO, ONE_SHOT_FLASH, true));
    }

    @Test
    public void aFlashTypeTheAppAskedForStays() {
        assertEquals(TORCH, LocketShutterBoost.flashTypeFor(FLASH_OFF, TORCH, true));
        assertEquals(TORCH, LocketShutterBoost.flashTypeFor(FLASH_ON, TORCH, false));
    }

    @Test
    public void focusSweepIsSkippedOnlyForAutomaticCapture() {
        int quality = LocketShutterBoost.CAPTURE_MODE_MAXIMIZE_QUALITY;
        int latency = LocketShutterBoost.CAPTURE_MODE_MINIMIZE_LATENCY;
        assertEquals(latency, LocketShutterBoost.torchShotModeFor(quality, true));
        assertEquals(quality, LocketShutterBoost.torchShotModeFor(quality, false));
        assertEquals(latency, LocketShutterBoost.torchShotModeFor(latency, false));
        assertEquals(2, LocketShutterBoost.torchShotModeFor(2, true));
    }

    @Test
    public void photoWaitsForTheLedAndThenForASteadyExposure() {
        assertFalse(LocketShutterBoost.isTorchSettled(LocketShutterBoost.TORCH_MIN_LIT_MS - 1L, true));
        assertFalse(LocketShutterBoost.isTorchSettled(1_000L, false));
        assertTrue(LocketShutterBoost.isTorchSettled(LocketShutterBoost.TORCH_MIN_LIT_MS, true));
    }

    @Test
    public void waitForTheLightIsShorterThanTheShotsDeadline() {
        long settleLimitMs = LocketShutterBoost.TORCH_SETTLE_LIMIT_NS / 1_000_000L;
        assertTrue(settleLimitMs + 1_500L <= LocketInstantReview.FLASH_DEADLINE_MS);
        assertTrue(LocketInstantReview.FLASH_DEADLINE_MS > LocketInstantReview.DEADLINE_MS);
    }

    @Test
    public void flashShotWaitsForTheSensorPhotoAndGetsMoreTime() {
        LocketInstantReview.Shot plain = new LocketInstantReview.Shot(false, false, false);
        LocketInstantReview.Shot flash = new LocketInstantReview.Shot(false, false, true);
        assertFalse(plain.waitForSensor);
        assertTrue(flash.waitForSensor);
        assertEquals(LocketInstantReview.DEADLINE_MS, plain.deadlineMs);
        assertEquals(LocketInstantReview.FLASH_DEADLINE_MS, flash.deadlineMs);
    }

    @Test
    public void optionIsOnByDefaultTranslatedAndKnownToJavaScript() {
        LocketPatchOption option = LocketPatchOption.REAR_FLASH_FAST;
        assertEquals("true", option.defaultValue);
        assertEquals("capture_with_flash", option.valueKey);
        assertEquals("locket:flash:back", LocketBridgeDispatcher.FLASH_BUTTON_BACK);
        Locale previous = Locale.getDefault();
        Locale.setDefault(new Locale("vi", "VN"));
        try {
            assertFalse(option.title.equals(LocketI18n.optionTitle(option)));
            assertFalse(option.subtitle.equals(LocketI18n.optionSubtitle(option)));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
