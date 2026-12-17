// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketZoomPacer.java
// Java / Android API 26+ / Paces VisionCamera 5 setZoom commands so lens switches are not flooded

package app.zaxor.extension.locket;

import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/**
 * Locket animates the zoom pill on the UI thread and calls {@code HybridCameraController.setZoom(D)} on
 * every display frame, which is about 36 camera requests in 300 ms on a 120 Hz screen. The preview only
 * runs at about 30 fps, so most of them are replaced before the camera can use them, and they arrive
 * while a multi-lens camera is busy changing its physical lens.
 *
 * <p>This class lets one command through per preview frame, or only the final one, and always delivers
 * the last requested value.
 */
@SuppressWarnings("unused")
public final class LocketZoomPacer {

    static final String MODE_SMOOTH = "smooth";
    static final String MODE_JUMP = "jump";
    static final String MODE_STOCK = "stock";

    /** One command per frame of a 30 fps preview. */
    static final long SMOOTH_INTERVAL_MS = 33L;
    /** Jump mode: the animation counts as finished after this long without a new value. */
    static final long JUMP_SETTLE_MS = 40L;
    /** Jump mode: longest wait while values keep coming, longer than the 300 ms pill animation. */
    static final long JUMP_MAX_WAIT_MS = 450L;

    private static final long SEND_NOW = -1L;
    private static final long SUMMARY_DELAY_MS = 250L;

    private static final Gate GATE = new Gate();
    private static final ThreadLocal<Boolean> FLUSHING = new ThreadLocal<>();
    private static final Runnable FLUSH = LocketZoomPacer::flush;
    private static final Runnable SUMMARY = LocketZoomPacer::logSummary;

    private static WeakReference<Object> target = new WeakReference<>(null);
    private static Handler mainHandler;
    private static double lastRequested = Double.NaN;
    private static int requestedCount;
    private static int sentCount;

    private LocketZoomPacer() {
    }

    /** Decides when a zoom value is sent. Holds no Android state, so it can be unit tested. */
    static final class Gate {
        private long lastSentMs = Long.MIN_VALUE;
        private long firstPendingMs;
        private double pending = Double.NaN;

        /** Returns {@code -1} to send {@code zoom} now, or the delay in ms after which {@link #take} is due. */
        long offer(double zoom, long nowMs, boolean jump) {
            if (jump) {
                if (Double.isNaN(pending)) {
                    firstPendingMs = nowMs;
                }
                pending = zoom;
                return Math.max(0L, Math.min(nowMs + JUMP_SETTLE_MS, firstPendingMs + JUMP_MAX_WAIT_MS) - nowMs);
            }
            if (lastSentMs == Long.MIN_VALUE || nowMs - lastSentMs >= SMOOTH_INTERVAL_MS) {
                pending = Double.NaN;
                lastSentMs = nowMs;
                return SEND_NOW;
            }
            pending = zoom;
            return lastSentMs + SMOOTH_INTERVAL_MS - nowMs;
        }

        /** Returns the held value and marks it as sent, or {@code NaN} when a newer value already went out. */
        double take(long nowMs) {
            double value = pending;
            pending = Double.NaN;
            if (!Double.isNaN(value)) {
                lastSentMs = nowMs;
            }
            return value;
        }

        void reset() {
            lastSentMs = Long.MIN_VALUE;
            pending = Double.NaN;
        }
    }

    /** Returns the active mode, or {@link #MODE_STOCK} when the zoom feature is absent or switched off. */
    static String currentMode() {
        if (!LocketPatchesSettings.isApplied(LocketPatchFeature.ZOOM_TAP_STOPS)
                || !LocketPatchesSettings.isActive(LocketPatchFeature.ZOOM_TAP_STOPS)) {
            return MODE_STOCK;
        }
        return LocketPatchesSettings.getOptionString(LocketPatchOption.ZOOM_COMMAND_PACING);
    }

    /**
     * Hooked at the start of {@code HybridCameraController.setZoom(D)}. Returns {@code true} when the call
     * must not reach the camera: the value is held and sent later from the main thread.
     */
    public static boolean shouldHold(Object controller, double zoom) {
        try {
            if (controller == null || Double.isNaN(zoom) || Boolean.TRUE.equals(FLUSHING.get())) {
                return false;
            }
            if (LocketZoomRow.onZoomRequested(zoom)) {
                return true;
            }
            String mode = currentMode();
            if (MODE_STOCK.equals(mode)) {
                return false;
            }
            synchronized (GATE) {
                if (target.get() != controller) {
                    target = new WeakReference<>(controller);
                    GATE.reset();
                }
                lastRequested = zoom;
                requestedCount++;
                long delay = GATE.offer(zoom, SystemClock.uptimeMillis(), MODE_JUMP.equals(mode));
                Handler handler = handler();
                handler.removeCallbacks(SUMMARY);
                handler.postDelayed(SUMMARY, SUMMARY_DELAY_MS);
                handler.removeCallbacks(FLUSH);
                if (delay == SEND_NOW) {
                    sentCount++;
                    return false;
                }
                handler.postDelayed(FLUSH, delay);
                return true;
            }
        } catch (Throwable t) {
            LocketPatchesLogger.debug("ZoomPacer", "Pacing skipped: " + t.getMessage());
            return false;
        }
    }

    /**
     * Moves the quick zoom bar to {@code to} through {@code setZoom(D)}, so it is paced like the zoom pill.
     * Returns {@code false} when pacing is off and the caller should use the stock animation.
     */
    static boolean animateTo(Object controller, double from, double to, long durationMs) throws Exception {
        String mode = currentMode();
        if (MODE_STOCK.equals(mode)) {
            return false;
        }
        Method setZoom = controller.getClass().getMethod("setZoom", double.class);
        if (MODE_JUMP.equals(mode) || Looper.myLooper() == null) {
            setZoom.invoke(controller, to);
            return true;
        }
        ValueAnimator animator = ValueAnimator.ofFloat((float) from, (float) to);
        animator.setDuration(durationMs);
        animator.addUpdateListener(a -> {
            // Use the exact target on the last frame: a float rounding error can miss a lens threshold.
            double value = a.getAnimatedFraction() >= 1f ? to : ((Float) a.getAnimatedValue()).doubleValue();
            try {
                setZoom.invoke(controller, value);
            } catch (Throwable t) {
                a.cancel();
                LocketPatchesLogger.debug("ZoomPacer", "Zoom step failed: " + t.getMessage());
            }
        });
        animator.start();
        return true;
    }

    private static void flush() {
        Object controller;
        double zoom;
        synchronized (GATE) {
            controller = target.get();
            zoom = GATE.take(SystemClock.uptimeMillis());
            if (controller == null || Double.isNaN(zoom)) {
                return;
            }
            sentCount++;
        }
        FLUSHING.set(Boolean.TRUE);
        try {
            controller.getClass().getMethod("setZoom", double.class).invoke(controller, zoom);
        } catch (Throwable t) {
            LocketPatchesLogger.debug("ZoomPacer", "Held zoom not delivered: " + t.getMessage());
        } finally {
            FLUSHING.remove();
        }
    }

    private static void logSummary() {
        String line;
        synchronized (GATE) {
            line = "Zoom settled at " + LocketCameraHardwarePro.formatZoomFactor(lastRequested)
                    + " (sent " + sentCount + " of " + requestedCount + " commands)";
            sentCount = 0;
            requestedCount = 0;
        }
        LocketPatchesLogger.info("ZoomPacer", line);
    }

    private static Handler handler() {
        if (mainHandler == null) {
            mainHandler = new Handler(Looper.getMainLooper());
        }
        return mainHandler;
    }
}
