// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketShutterHaptic.java
// Java / Android API 26+ / A short click of the vibration motor at the shutter press, like the stock camera

package app.zaxor.extension.locket;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;

/**
 * Locket's capture button gives no haptic feedback on Android (only the small shutter in the navigation bar,
 * which opens the camera, does). This clicks once when JavaScript asks for the viewfinder picture, which is the
 * moment of the press, also for the volume keys and remote shutters. It uses the window's own haptic feedback,
 * so it follows the system's touch feedback setting and the "Disable haptics" patch.
 */
public final class LocketShutterHaptic {

    /** One click per press, although a press may ask for the picture more than once. */
    static final long REPEAT_MS = 300L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static long lastClickMs = -REPEAT_MS;

    private LocketShutterHaptic() {
    }

    static boolean isEnabled() {
        return LocketPatchesSettings.isApplied(LocketPatchFeature.FASTER_PHOTO_FALLBACK)
                && LocketPatchesSettings.isActive(LocketPatchFeature.FASTER_PHOTO_FALLBACK)
                && LocketPatchesSettings.getOptionBoolean(LocketPatchOption.CAMERA_SHUTTER_HAPTIC);
    }

    /** {@code true} when a click is due at {@code now}; records it. */
    static synchronized boolean claim(long now) {
        if (now - lastClickMs < REPEAT_MS) {
            return false;
        }
        lastClickMs = now;
        return true;
    }

    static synchronized void resetForTesting() {
        lastClickMs = -REPEAT_MS;
    }

    /** Called at the shutter press (JavaScript thread). */
    static void onShutterPressed() {
        try {
            if (!isEnabled() || !claim(SystemClock.uptimeMillis())) {
                return;
            }
            Activity activity = LocketPatchesEntry.getCurrentActivity();
            if (activity == null || activity.getWindow() == null) {
                return;
            }
            View decor = activity.getWindow().getDecorView();
            MAIN.post(() -> LocketGridDrawable.performSafeHaptic(decor, HapticFeedbackConstants.VIRTUAL_KEY));
        } catch (Throwable t) {
            LocketPatchesLogger.warn("ShutterHaptic", "No click: " + t);
        }
    }
}
