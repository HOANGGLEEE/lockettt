// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketFrontLight.java
// Java / Android API 26+ / Bright screen while the front camera's flash button is on

package app.zaxor.extension.locket;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;

/**
 * Lights the face as long as the flash button is on for the front camera, like the fill light of a stock camera
 * app. Locket itself covers the whole screen with white for each photo instead; which of the two happens is
 * {@link LocketPatchOption#SELFIE_FLASH_MODE}, and Locket's JavaScript reads the same option.
 *
 * <p>JavaScript reports the flash button with {@code locket:flash:on} and {@code locket:flash:off}. The screen is
 * bright only while the viewfinder is in front, not in sheets or in the history, and on the review screen only
 * until the sensor photo is taken. {@link LocketScreenFlash} controls the brightness during a white flash.
 */
final class LocketFrontLight implements ViewTreeObserver.OnPreDrawListener {

    static final String MODE_LIGHT = "light";
    static final String MODE_FLASH = "flash";
    static final String MODE_BOTH = "both";

    private static final long UPDATE_INTERVAL_MS = 100L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LocketFrontLight INSTANCE = new LocketFrontLight();
    private static final Runnable UPDATE = INSTANCE::update;

    /** The front camera is chosen and its flash button is on. */
    private static volatile boolean flashOn;
    private static volatile boolean lit;

    // Main thread only.
    private WeakReference<View> watchedRoot = new WeakReference<>(null);
    private long lastUpdateMs;
    private boolean updateScheduled;

    private LocketFrontLight() {
    }

    /** Called from the JavaScript thread, also while the patches are paused, so that the state is never stale. */
    static void onFlashButton(boolean on) {
        flashOn = on;
        refresh();
    }

    /** Settings may have changed. Safe on every thread. */
    static void refresh() {
        MAIN.removeCallbacks(UPDATE);
        MAIN.post(UPDATE);
    }

    static boolean isLit() {
        return lit;
    }

    /** Sheets, the review screen and scrolling move the viewfinder out of view, so the light follows every redraw. */
    @Override
    public boolean onPreDraw() {
        if (!updateScheduled) {
            updateScheduled = true;
            long due = lastUpdateMs + UPDATE_INTERVAL_MS - SystemClock.uptimeMillis();
            MAIN.postDelayed(UPDATE, Math.max(0L, due));
        }
        return true;
    }

    private void update() {
        updateScheduled = false;
        lastUpdateMs = SystemClock.uptimeMillis();
        Activity activity = LocketPatchesEntry.getCurrentActivity();
        boolean wanted = isWanted() && activity != null && !activity.isDestroyed();
        watch(wanted ? activity.getWindow().getDecorView() : null);
        boolean before = lit;
        // The review screen opens at once, while the sensor is still taking the photo and needs the light.
        lit = wanted && (LocketGridDrawable.isViewfinderInFront() || (before && LocketInstantReview.isTakingPhoto()));
        if (lit != before) {
            LocketPatchesLogger.info("FrontLight", lit ? "Screen light on" : "Screen light off");
        }
        if (lit || before) {
            // Locket resets the brightness itself some time after a flash photo, so this is checked every time.
            LocketScreenFlash.applyRestingBrightness(activity);
        }
    }

    private static boolean isWanted() {
        return flashOn
                && LocketPatchesSettings.isApplied(LocketPatchFeature.SELFIE_SCREEN_FLASH)
                && LocketPatchesSettings.isActive(LocketPatchFeature.SELFIE_SCREEN_FLASH)
                && !MODE_FLASH.equals(LocketPatchesSettings.getOptionString(LocketPatchOption.SELFIE_FLASH_MODE));
    }

    private void watch(View root) {
        View watched = watchedRoot.get();
        if (watched == root) {
            return;
        }
        if (watched != null) {
            watched.getViewTreeObserver().removeOnPreDrawListener(this);
        }
        if (root != null) {
            root.getViewTreeObserver().addOnPreDrawListener(this);
        }
        watchedRoot = new WeakReference<>(root);
    }
}
