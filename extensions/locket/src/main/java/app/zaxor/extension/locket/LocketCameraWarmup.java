// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketCameraWarmup.java
// Java / Android API 26+ / Starts CameraX while React Native is still booting

package app.zaxor.extension.locket;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.SystemClock;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * VisionCamera only asks CameraX for its process-wide provider once the camera module is loaded, late in
 * a cold start. Asking for the same provider from {@code MainActivity.onCreate} lets that work overlap
 * with the rest of the start. The camera itself is not opened.
 */
public final class LocketCameraWarmup {

    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private static volatile String[] providerSpec;

    private LocketCameraWarmup() {
    }

    /** Called from {@code MainApplication.onCreate} with {@code "class|companionField|getInstanceMethod"}. */
    public static void configure(String packed) {
        providerSpec = parseSpec(packed);
    }

    static String[] parseSpec(String packed) {
        if (packed == null) {
            return null;
        }
        String[] parts = packed.split("\\|", -1);
        if (parts.length != 3) {
            return null;
        }
        for (String part : parts) {
            if (part.isEmpty()) {
                return null;
            }
        }
        return parts;
    }

    static void start(Activity activity) {
        final String[] spec = providerSpec;
        if (activity == null || spec == null
                || !LocketPatchesSettings.isCameraFallbackJpegQualityOverridden()
                || !LocketPatchesSettings.getOptionBoolean(LocketPatchOption.CAMERA_PREWARM)
                || activity.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                || !STARTED.compareAndSet(false, true)) {
            return;
        }
        final Context app = activity.getApplicationContext();
        new Thread(() -> requestProvider(spec, app), "zaxor-camera-warmup").start();
    }

    private static void requestProvider(String[] spec, Context app) {
        long startMs = SystemClock.uptimeMillis();
        try {
            Class<?> provider = Class.forName(spec[0], true, app.getClassLoader());
            Field companionField = provider.getDeclaredField(spec[1]);
            companionField.setAccessible(true);
            Object companion = companionField.get(null);
            Method getInstance = companion.getClass().getDeclaredMethod(spec[2], Context.class);
            getInstance.setAccessible(true);
            getInstance.invoke(companion, app);
            LocketPatchesLogger.info("Warmup", "Requested CameraX early ("
                    + (SystemClock.uptimeMillis() - startMs) + " ms)");
        } catch (Throwable t) {
            LocketPatchesLogger.warn("Warmup", "CameraX starts at its usual time: " + t);
        }
    }
}
