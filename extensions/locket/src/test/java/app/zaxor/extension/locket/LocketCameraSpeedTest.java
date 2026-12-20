// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketCameraSpeedTest.java
// Java / JUnit4 (JVM) / Unit tests for automatic capture, viewfinder switching and the early camera start

package app.zaxor.extension.locket;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.hardware.camera2.CameraMetadata;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class LocketCameraSpeedTest {

    private static final int AF = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE;
    private static final int AF_OK = CameraMetadata.CONTROL_AF_STATE_PASSIVE_FOCUSED;
    private static final int AE = CameraMetadata.CONTROL_AE_MODE_ON;
    private static final int AE_OK = CameraMetadata.CONTROL_AE_STATE_CONVERGED;
    private static final int AWB = CameraMetadata.CONTROL_AWB_MODE_AUTO;
    private static final int AWB_OK = CameraMetadata.CONTROL_AWB_STATE_CONVERGED;

    @Test
    public void settledPictureNeedsFocusExposureAndWhiteBalance() {
        assertTrue(LocketShutterBoost.isSettled(AF, AF_OK, AE, AE_OK, AWB, AWB_OK));
        assertTrue(LocketShutterBoost.isSettled(AF, CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED,
                AE, CameraMetadata.CONTROL_AE_STATE_LOCKED, AWB, CameraMetadata.CONTROL_AWB_STATE_LOCKED));
        assertFalse(LocketShutterBoost.isSettled(AF, CameraMetadata.CONTROL_AF_STATE_PASSIVE_SCAN,
                AE, AE_OK, AWB, AWB_OK));
        assertFalse(LocketShutterBoost.isSettled(AF, CameraMetadata.CONTROL_AF_STATE_PASSIVE_UNFOCUSED,
                AE, AE_OK, AWB, AWB_OK));
        assertFalse(LocketShutterBoost.isSettled(AF, AF_OK,
                AE, CameraMetadata.CONTROL_AE_STATE_SEARCHING, AWB, AWB_OK));
        assertFalse(LocketShutterBoost.isSettled(AF, AF_OK,
                AE, AE_OK, AWB, CameraMetadata.CONTROL_AWB_STATE_SEARCHING));
    }

    @Test
    public void darkScenesCountAsSettledExposure() {
        assertTrue(LocketShutterBoost.isSettled(AF, AF_OK,
                AE, CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED, AWB, AWB_OK));
    }

    @Test
    public void aSteadyTorchCountsAsLight() {
        assertTrue(LocketShutterBoost.isLedLit(CameraMetadata.FLASH_STATE_FIRED, null));
        assertTrue(LocketShutterBoost.isLedLit(CameraMetadata.FLASH_STATE_READY, CameraMetadata.FLASH_MODE_TORCH));
        assertFalse(LocketShutterBoost.isLedLit(CameraMetadata.FLASH_STATE_READY, CameraMetadata.FLASH_MODE_OFF));
        assertFalse(LocketShutterBoost.isLedLit(null, null));
    }

    @Test
    public void videosAreExportedAsLargeAsSourceAndBitrateAllow() {
        assertEquals(1080, LocketVideoHelper.chooseExportEdge(720, 1080, 1080, 8_000_000, false));
        assertEquals("No upscaling", 900, LocketVideoHelper.chooseExportEdge(720, 1080, 901, 8_000_000, false));
        assertEquals("Small source", 720, LocketVideoHelper.chooseExportEdge(720, 1080, 480, 8_000_000, false));
        assertEquals("Too few bits", 720, LocketVideoHelper.chooseExportEdge(720, 1080, 2160, 2_500_000, false));
        assertEquals("15 s camera clip", 1080, LocketVideoHelper.chooseExportEdge(
                720, 1080, 1080, LocketVideoHelper.computeAudioAwareBitrateBps(15_000L, 128_000), false));
        assertEquals("One minute", 720, LocketVideoHelper.chooseExportEdge(
                720, 1080, 1080, LocketVideoHelper.computeAudioAwareBitrateBps(60_000L, 128_000), false));
        assertEquals("4K recording", 1080, LocketVideoHelper.chooseExportEdge(720, 2160, 2160, 8_000_000, false));
        assertEquals("60 fps, 10 s", 1080, LocketVideoHelper.chooseExportEdge(
                720, 1080, 1080, LocketVideoHelper.computeAudioAwareBitrateBps(10_000L, 128_000), true));
        assertEquals("60 fps, 15 s", 1080, LocketVideoHelper.chooseExportEdge(
                720, 1080, 1080, LocketVideoHelper.computeAudioAwareBitrateBps(15_000L, 128_000), true));
        assertEquals("60 fps with bits for 30", 720, LocketVideoHelper.chooseExportEdge(720, 1080, 1080, 4_000_000, true));
        assertEquals("4 Mbps are enough for 30 fps", 1080, LocketVideoHelper.chooseExportEdge(720, 1080, 1080, 4_000_000, false));
        assertEquals("video/hevc", LocketVideoHelper.exportMime(59.9f, true));
        assertEquals("video/avc", LocketVideoHelper.exportMime(59.9f, false));
        assertEquals("video/avc", LocketVideoHelper.exportMime(30f, true));
        assertEquals("unknown rate", "video/avc", LocketVideoHelper.exportMime(0f, true));
    }

    @Test
    public void recordingSizeKeepsItsShape() {
        assertArrayEquals(new double[]{1080.0, 1920.0}, LocketVideoHelper.scaleToShortSide(720, 1280, 1080), 0.0);
        assertArrayEquals(new double[]{1920.0, 1080.0}, LocketVideoHelper.scaleToShortSide(1280, 720, 1080), 0.0);
        assertArrayEquals(new double[]{2160.0, 3840.0}, LocketVideoHelper.scaleToShortSide(720, 1280, 2160), 0.0);
        assertNull(LocketVideoHelper.scaleToShortSide(1080, 1920, 1080));
        assertNull(LocketVideoHelper.scaleToShortSide(720, 1280, 720));
        assertNull(LocketVideoHelper.scaleToShortSide(0, 0, 1080));
    }

    @Test
    public void missingValuesKeepTheFocusLock() {
        assertFalse(LocketShutterBoost.isSettled(null, AF_OK, AE, AE_OK, AWB, AWB_OK));
        assertFalse(LocketShutterBoost.isSettled(AF, null, AE, AE_OK, AWB, AWB_OK));
        assertFalse(LocketShutterBoost.isSettled(AF, AF_OK, AE, null, AWB, AWB_OK));
        assertFalse(LocketShutterBoost.isSettled(AF, AF_OK, AE, AE_OK, null, null));
    }

    @Test
    public void fixedFocusAndManualWhiteBalanceHaveNothingToWaitFor() {
        assertTrue(LocketShutterBoost.isSettled(CameraMetadata.CONTROL_AF_MODE_OFF,
                CameraMetadata.CONTROL_AF_STATE_INACTIVE, AE, AE_OK,
                CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT, CameraMetadata.CONTROL_AWB_STATE_INACTIVE));
    }

    @Test
    public void trackerNeedsSeveralFreshSettledFrames() {
        LocketShutterBoost.Tracker tracker = new LocketShutterBoost.Tracker();
        assertFalse(tracker.isSteady(0L));
        tracker.onFrame(true, 1000L);
        tracker.onFrame(true, 1033L);
        assertFalse(tracker.isSteady(1034L));
        tracker.onFrame(true, 1066L);
        assertTrue(tracker.isSteady(1067L));
        assertFalse("Stale frames must not count", tracker.isSteady(1067L + 250L));
        tracker.onFrame(false, 1100L);
        assertFalse("Refocusing must restore the lock", tracker.isSteady(1101L));
    }

    @Test
    public void trackerStartsAgainAfterALensSwitchGap() {
        LocketShutterBoost.Tracker tracker = new LocketShutterBoost.Tracker();
        for (int i = 0; i < 10; i++) {
            tracker.onFrame(true, 1000L + i * 33L);
        }
        tracker.onFrame(true, 2500L);
        assertFalse(tracker.isSteady(2501L));
    }

    @Test
    public void otherCaptureModesAreNeverChanged() {
        assertEquals(1, LocketShutterBoost.resolveShotMode(1));
        assertEquals(2, LocketShutterBoost.resolveShotMode(2));
        assertEquals("No viewfinder frame seen yet", 0, LocketShutterBoost.resolveShotMode(0));
    }

    public enum FakeMode { PERFORMANCE, COMPATIBLE }

    public static class FakePreview {
        FakeMode mode = FakeMode.PERFORMANCE;
        int switches;

        public FakeMode getImplementationMode() {
            return mode;
        }

        public void setImplementationMode(FakeMode value) {
            mode = value;
            switches++;
        }
    }

    @Test
    public void viewfinderSwitchesOnceAndIgnoresUnknownViews() {
        FakePreview preview = new FakePreview();
        assertTrue(LocketPreviewMode.switchToCompatible(preview));
        assertFalse(LocketPreviewMode.switchToCompatible(preview));
        assertSame(FakeMode.COMPATIBLE, preview.mode);
        assertEquals(1, preview.switches);
        assertFalse(LocketPreviewMode.switchToCompatible(new Object()));
    }

    private static String firstPhotoSize(int[]... sizes) {
        int[] first = sizes[LocketPhotoSize.order(Arrays.asList(sizes), LocketPhotoSize.MIN_SQUARE_PX).get(0)];
        return first[0] + "x" + first[1];
    }

    @Test
    public void photoSizeIsTheSmallestFourByThreeThatFillsTheUpload() {
        // JPEG sizes of the Find X8 Ultra's main and front cameras.
        assertEquals("3280x2464", firstPhotoSize(new int[]{4096, 3072}, new int[]{3840, 2160},
                new int[]{3280, 2464}, new int[]{3280, 1856}, new int[]{2560, 1440}, new int[]{1920, 1440}));
        assertEquals("3280x2464", firstPhotoSize(new int[]{1920, 1080}, new int[]{1920, 1440}, new int[]{3280, 2464}));
        // A sensor without a large enough 4:3 photo keeps its largest one.
        assertEquals("1920x1440", firstPhotoSize(new int[]{1280, 960}, new int[]{2560, 1440}, new int[]{1920, 1440}));
        assertEquals(Arrays.asList(1, 2, 0, 3), LocketPhotoSize.order(Arrays.asList(new int[]{1920, 1440},
                new int[]{3280, 2464}, new int[]{4096, 3072}, new int[]{1920, 1080}), 1920));
    }

    @Test
    public void photoSizeListIsUntouchedUnlessTheRatioWasForced() {
        List<Object> stock = Arrays.asList(new Object(), new Object());
        LocketPhotoSize.resolveAspectRatio("16:9");
        assertSame(stock, LocketPhotoSize.preferPhotoSizes(stock));
        assertEquals("16:9", LocketPhotoSize.resolveAspectRatio("16:9"));
    }

    @Test
    public void exportStaysStockOutsideLocketsOwnVideoStep() {
        assertNull(LocketVideoHelper.resolveExportVideoMimeType());
    }

    @Test
    public void providerSpecMustBeComplete() {
        assertArrayEquals(new String[]{"s0.n", "b", "c"}, LocketCameraWarmup.parseSpec("s0.n|b|c"));
        assertNull(LocketCameraWarmup.parseSpec(null));
        assertNull(LocketCameraWarmup.parseSpec("s0.n|b"));
        assertNull(LocketCameraWarmup.parseSpec("s0.n||c"));
    }

    @Test
    public void optionsDefaultToTheFasterPathAndAreTranslated() {
        assertEquals("auto", LocketPatchOption.CAMERA_CAPTURE_PRIORITY.defaultValue);
        assertEquals("auto", LocketPatchOption.VIEWFINDER_RENDER_MODE.defaultValue);
        assertEquals("true", LocketPatchOption.CAMERA_PREWARM.defaultValue);
        assertEquals("auto", LocketPatchOption.CAMERA_PHOTO_SIZE.defaultValue);
        assertEquals("true", LocketPatchOption.CAMERA_INSTANT_REVIEW.defaultValue);
        assertEquals("true", LocketPatchOption.HQ_VIDEO_H264_EXPORT.defaultValue);
        assertEquals("true", LocketPatchOption.VIDEO_MUTE_EXPORT_AUDIO.defaultValue);
        java.util.Locale previous = java.util.Locale.getDefault();
        java.util.Locale.setDefault(new java.util.Locale("vi", "VN"));
        try {
            for (LocketPatchOption option : new LocketPatchOption[]{LocketPatchOption.CAMERA_CAPTURE_PRIORITY,
                    LocketPatchOption.VIEWFINDER_RENDER_MODE, LocketPatchOption.CAMERA_PREWARM,
                    LocketPatchOption.CAMERA_PHOTO_SIZE, LocketPatchOption.CAMERA_INSTANT_REVIEW,
                    LocketPatchOption.HQ_VIDEO_H264_EXPORT}) {
                assertFalse(option.title.equals(LocketI18n.optionTitle(option)));
                assertFalse(option.subtitle.equals(LocketI18n.optionSubtitle(option)));
                for (LocketPatchOption.Preset preset : option.presets) {
                    assertFalse(preset.label.equals(LocketI18n.presetLabel(option, preset)));
                }
            }
        } finally {
            java.util.Locale.setDefault(previous);
        }
    }
}
