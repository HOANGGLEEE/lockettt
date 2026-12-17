// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketPreviewMode.java
// Java / Android API 26+ / Moves the viewfinder to a TextureView only when a live colour effect needs one

package app.zaxor.extension.locket;

import android.view.View;

import java.lang.reflect.Method;

/**
 * Locket's own viewfinder is a SurfaceView, which the system composes without redrawing the app window
 * for every camera frame. Live colour filters need a TextureView, so the viewfinder is switched through
 * VisionCamera's {@code setImplementationMode}, which also reconnects the camera image.
 */
final class LocketPreviewMode {

    static final String MODE_AUTO = "auto";
    static final String MODE_TEXTURE = "texture";

    /** The new TextureView appears some frames after the switch; repeat the filter until it is there. */
    private static final long[] REAPPLY_DELAYS_MS = {150L, 500L, 1200L};

    private LocketPreviewMode() {
    }

    static boolean isTextureAlwaysRequested() {
        return MODE_TEXTURE.equals(LocketPatchesSettings.getOptionString(LocketPatchOption.VIEWFINDER_RENDER_MODE));
    }

    /**
     * Switches the active viewfinder if a live effect is on and it is still a SurfaceView. It is not
     * switched back when the effect is removed, so trying filters costs at most one reconnect.
     */
    static void ensureTextureViewIfNeeded(final View previewView) {
        if (previewView == null || !LocketPhotoProcessor.shouldUseCompatiblePreviewMode()) {
            return;
        }
        // Posted because the first call comes from inside the view's constructor, before it picks its mode.
        previewView.post(() -> switchAndReapply(previewView));
    }

    private static void switchAndReapply(final View previewView) {
        Object hybridView = LocketCameraProController.getActivePreviewView();
        if (hybridView == null || !LocketPhotoProcessor.shouldUseCompatiblePreviewMode()
                || !switchToCompatible(hybridView)) {
            return;
        }
        for (long delayMs : REAPPLY_DELAYS_MS) {
            previewView.postDelayed(() -> LocketPhotoProcessor.applyLivePreviewFilter(previewView), delayMs);
        }
    }

    /** Returns {@code true} only when the mode was actually changed by this call. */
    static boolean switchToCompatible(Object hybridView) {
        try {
            Method getter = hybridView.getClass().getMethod("getImplementationMode");
            getter.setAccessible(true);
            Object current = getter.invoke(hybridView);
            Class<?> modeClass = getter.getReturnType();
            Object compatible = modeClass.getField("COMPATIBLE").get(null);
            if (current == compatible) {
                return false;
            }
            Method setter = hybridView.getClass().getMethod("setImplementationMode", modeClass);
            setter.setAccessible(true);
            setter.invoke(hybridView, compatible);
            LocketPatchesLogger.info("Preview", "Viewfinder switched to TextureView for a live effect");
            return true;
        } catch (Throwable t) {
            LocketPatchesLogger.warn("Preview", "Viewfinder switch skipped: " + t);
            return false;
        }
    }
}
