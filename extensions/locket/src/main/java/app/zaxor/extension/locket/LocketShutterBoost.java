// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketShutterBoost.java
// Java / Android API 26+ / Skips CameraX's pre-shot focus lock and its slow flash sequence when it is safe

package app.zaxor.extension.locket;

import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.os.SystemClock;

/**
 * In its quality mode CameraX locks focus, exposure and white balance before every shot and waits up to
 * one second for that. With capture priority {@value #PRIORITY_AUTO} the wait is skipped when the latest
 * viewfinder frames already report all three as settled; otherwise the shot goes through the full lock.
 * A photo that {@link LocketInstantReview} takes behind a picture the user already sees never waits: the lock
 * starts a new focus sweep, and a photo taken late or in the middle of it would not show that picture.
 *
 * <p>For a photo with the flash CameraX fires a metering flash, waits for the camera to answer and fires again.
 * With {@link LocketPatchOption#REAR_FLASH_FAST} it lights the LED steadily instead (its own "torch as flash"
 * path) and takes the photo as soon as the exposure has settled in that light.
 */
public final class LocketShutterBoost {

    static final String PRIORITY_AUTO = "auto";
    static final int CAPTURE_MODE_MAXIMIZE_QUALITY = 0;
    static final int CAPTURE_MODE_MINIMIZE_LATENCY = 1;
    /** {@code ImageCapture.FLASH_MODE_ON} and {@code ImageCapture.FLASH_TYPE_USE_TORCH_AS_FLASH}. */
    static final int FLASH_MODE_ON = 1;
    static final int FLASH_TYPE_TORCH = 1;
    /** CameraX's own limit is five seconds, which a scene that never settles would use up. */
    static final long TORCH_SETTLE_LIMIT_NS = 1_500_000_000L;
    /** The first frames in the LED's light still report the exposure of the dark scene as settled. */
    static final long TORCH_MIN_LIT_MS = 250L;

    private static final long MAX_SHOT_MS = 15_000L;
    private static final Tracker TRACKER = new Tracker();
    private static final Tracker EXPOSURE = new Tracker();

    private static volatile long shotStartMs;
    private static volatile boolean shotRefocused;
    private static volatile long ledLitMs = Long.MIN_VALUE / 2;
    /** When the LED began to light the frames, 0 while it is off. */
    private static volatile long ledSinceMs;

    private LocketShutterBoost() {
    }

    /** Hooked at the start of camera-pipe's {@code onCaptureCompleted}, once per viewfinder frame. */
    public static void onFrameResult(TotalCaptureResult result) {
        if (result == null) {
            return;
        }
        long nowMs = SystemClock.uptimeMillis();
        try {
            if (isLedLit(result.get(CaptureResult.FLASH_STATE), result.get(CaptureResult.FLASH_MODE))) {
                ledLitMs = nowMs;
                if (ledSinceMs == 0L) {
                    ledSinceMs = nowMs;
                }
            } else {
                ledSinceMs = 0L;
            }
            boolean auto = isAutoActive();
            boolean fastFlash = isFastFlashActive();
            if (!auto && !fastFlash) {
                return;
            }
            Integer aeMode = result.get(CaptureResult.CONTROL_AE_MODE);
            Integer aeState = result.get(CaptureResult.CONTROL_AE_STATE);
            if (fastFlash) {
                EXPOSURE.onFrame(isExposureSettled(aeMode, aeState), nowMs);
            }
            if (auto) {
                TRACKER.onFrame(isSettled(
                        result.get(CaptureResult.CONTROL_AF_MODE),
                        result.get(CaptureResult.CONTROL_AF_STATE),
                        aeMode,
                        aeState,
                        result.get(CaptureResult.CONTROL_AWB_MODE),
                        result.get(CaptureResult.CONTROL_AWB_STATE)), nowMs);
            }
        } catch (RuntimeException ignored) {
            // An unreadable frame is not proof that the picture is settled.
            TRACKER.onFrame(false, nowMs);
            EXPOSURE.onFrame(false, nowMs);
        }
    }

    /** Cameras report a steady torch as "fired" on every frame, as torch mode, or both. */
    static boolean isLedLit(Integer flashState, Integer flashMode) {
        return (flashState != null && flashState == CameraMetadata.FLASH_STATE_FIRED)
                || (flashMode != null && flashMode == CameraMetadata.FLASH_MODE_TORCH);
    }

    /** {@code true} while the LED lights the viewfinder. */
    static boolean isLedOn() {
        return SystemClock.uptimeMillis() - ledLitMs <= Tracker.MAX_FRAME_AGE_MS;
    }

    /**
     * Hooked where camera-pipe starts a capture without flash (lenses with and without an LED); returns the
     * capture mode to use for this shot.
     */
    public static int resolveShotMode(int captureMode) {
        long nowMs = SystemClock.uptimeMillis();
        int mode = captureMode;
        if (captureMode == CAPTURE_MODE_MAXIMIZE_QUALITY && isAutoActive()
                && (LocketInstantReview.isStillUrgent() || TRACKER.isSteady(nowMs))) {
            mode = CAPTURE_MODE_MINIMIZE_LATENCY;
        }
        // The hook also runs when the coroutine resumes, so only the first pass of a shot starts the clock.
        if (shotStartMs == 0L || nowMs - shotStartMs > MAX_SHOT_MS) {
            shotStartMs = nowMs;
            shotRefocused = mode == CAPTURE_MODE_MAXIMIZE_QUALITY;
        }
        return mode;
    }

    // ---------------------------------------------------------------------------------------- flash photos

    /** Hooked where camera-pipe chooses how to take a photo; returns the flash type to use. */
    public static int resolveFlashType(int flashMode, int flashType) {
        return flashTypeFor(flashMode, flashType, isFastFlashActive());
    }

    static int flashTypeFor(int flashMode, int flashType, boolean fastFlash) {
        return fastFlash && flashMode == FLASH_MODE_ON ? FLASH_TYPE_TORCH : flashType;
    }

    /**
     * Hooked at the start of camera-pipe's photo in torch light. In its quality mode CameraX would start a focus
     * sweep and wait for it; in the other modes it waits until focus, exposure and white balance have settled.
     */
    public static int resolveTorchShotMode(int captureMode) {
        return torchShotModeFor(captureMode, isFastFlashActive() && isAutoActive());
    }

    static int torchShotModeFor(int captureMode, boolean fastFlashAuto) {
        return fastFlashAuto && captureMode == CAPTURE_MODE_MAXIMIZE_QUALITY
                ? CAPTURE_MODE_MINIMIZE_LATENCY : captureMode;
    }

    /** Hooked at the same place; returns how long CameraX may wait for the picture to settle. */
    public static long resolveTorchSettleLimit(long limitNs) {
        return isFastFlashActive() ? Math.min(limitNs, TORCH_SETTLE_LIMIT_NS) : limitNs;
    }

    /**
     * Hooked at the same place; returns whether CameraX asks the camera for its own metering run in the torch's
     * light. This phone ends such a run only when CameraX's time limit is over.
     */
    public static boolean resolveTorchPrecapture(boolean precapture) {
        return precapture && !isFastFlashActive();
    }

    /** Hooked where camera-pipe has found a frame in torch light settled; returns whether to take the photo now. */
    public static boolean confirmTorchSettled(boolean settled) {
        long sinceMs = ledSinceMs;
        if (!settled || sinceMs == 0L || !isFastFlashActive()) {
            return settled;
        }
        long nowMs = SystemClock.uptimeMillis();
        return isTorchSettled(nowMs - sinceMs, EXPOSURE.isSteady(nowMs));
    }

    static boolean isTorchSettled(long litMs, boolean exposureSteady) {
        return litMs >= TORCH_MIN_LIT_MS && exposureSteady;
    }

    static boolean isFastFlashActive() {
        return LocketPatchesSettings.isCameraFallbackJpegQualityOverridden()
                && LocketPatchesSettings.getOptionBoolean(LocketPatchOption.REAR_FLASH_FAST);
    }

    /** Ends the clock of a photo that {@link LocketInstantReview} logs itself; returns whether it refocused. */
    static boolean endShot() {
        boolean refocused = shotStartMs != 0L && shotRefocused;
        shotStartMs = 0L;
        return refocused;
    }

    /** Logs how long the sensor photo took once VisionCamera has written its file. */
    static void onPhotoSaved(long fileBytes) {
        long startMs = shotStartMs;
        shotStartMs = 0L;
        if (startMs == 0L) {
            return;
        }
        LocketPatchesLogger.info("Shutter", "Sensor photo saved " + (SystemClock.uptimeMillis() - startMs)
                + " ms after capture began (" + (fileBytes / 1024L) + " KB, refocused=" + shotRefocused + ")");
    }

    private static boolean isAutoActive() {
        return LocketPatchesSettings.isCameraFallbackJpegQualityOverridden()
                && PRIORITY_AUTO.equals(LocketPatchesSettings.getOptionString(
                        LocketPatchOption.CAMERA_CAPTURE_PRIORITY));
    }

    /** Missing values count as not settled, so an unusual camera keeps CameraX's own behaviour. */
    static boolean isSettled(Integer afMode, Integer afState, Integer aeMode, Integer aeState,
                             Integer awbMode, Integer awbState) {
        return isFocusSettled(afMode, afState)
                && isExposureSettled(aeMode, aeState)
                && isWhiteBalanceSettled(awbMode, awbState);
    }

    private static boolean isFocusSettled(Integer mode, Integer state) {
        if (mode == null) {
            return false;
        }
        if (mode == CameraMetadata.CONTROL_AF_MODE_OFF || mode == CameraMetadata.CONTROL_AF_MODE_EDOF) {
            return true;
        }
        return state != null && (state == CameraMetadata.CONTROL_AF_STATE_PASSIVE_FOCUSED
                || state == CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED);
    }

    private static boolean isExposureSettled(Integer mode, Integer state) {
        if (mode == null) {
            return false;
        }
        // FLASH_REQUIRED is a settled exposure in a dark scene; waiting longer cannot improve it.
        return mode == CameraMetadata.CONTROL_AE_MODE_OFF
                || (state != null && (state == CameraMetadata.CONTROL_AE_STATE_CONVERGED
                || state == CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED
                || state == CameraMetadata.CONTROL_AE_STATE_LOCKED));
    }

    private static boolean isWhiteBalanceSettled(Integer mode, Integer state) {
        if (mode == null) {
            return false;
        }
        return mode != CameraMetadata.CONTROL_AWB_MODE_AUTO
                || (state != null && (state == CameraMetadata.CONTROL_AWB_STATE_CONVERGED
                || state == CameraMetadata.CONTROL_AWB_STATE_LOCKED));
    }

    /** Counts consecutive settled frames; a gap in the stream (lens switch, pause) starts the count again. */
    static final class Tracker {
        static final int STEADY_FRAMES = 3;
        static final long MAX_FRAME_AGE_MS = 250L;

        private int settledFrames;
        private long lastFrameMs = Long.MIN_VALUE / 2;

        synchronized void onFrame(boolean settled, long nowMs) {
            boolean continuous = nowMs - lastFrameMs <= MAX_FRAME_AGE_MS;
            settledFrames = settled ? (continuous ? Math.min(STEADY_FRAMES, settledFrames + 1) : 1) : 0;
            lastFrameMs = nowMs;
        }

        synchronized boolean isSteady(long nowMs) {
            return settledFrames >= STEADY_FRAMES && nowMs - lastFrameMs <= MAX_FRAME_AGE_MS;
        }
    }
}
