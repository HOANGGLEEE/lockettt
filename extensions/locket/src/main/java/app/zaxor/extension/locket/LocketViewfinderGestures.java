// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketViewfinderGestures.java
// Java / Android API 26+ / Stock camera gestures on Locket's viewfinder and camera roll button

package app.zaxor.extension.locket;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import java.lang.ref.WeakReference;

/**
 * Gestures of a stock camera app, read from {@code MainActivity.dispatchTouchEvent} before React Native sees them:
 * <ul>
 *   <li>swipe sideways on the viewfinder to change the filter;</li>
 *   <li>after a tap, which Locket uses to focus, drag up or down beside that point to change the exposure;</li>
 *   <li>hold the camera roll button to shoot with the phone's own camera; what was shot comes back through
 *       Locket's camera roll.</li>
 * </ul>
 * Locket itself switches the camera on a double tap of the viewfinder; this class only hides the exposure sun then.
 * Small moves of a finger on the viewfinder are held back until the gesture is clear. A swipe sideways or an exposure
 * drag is then taken over and React Native gets a cancel; anything else, such as the vertical swipe to the history,
 * goes on to Locket. Taps and pinches reach Locket as before. Main thread only.
 */
final class LocketViewfinderGestures {

    private static final int NONE = 0;
    private static final int TRACKING = 1;
    private static final int SWIPE = 2;
    private static final int EXPOSURE = 3;
    private static final int HOLDING_CAMERA_ROLL = 4;
    private static final int OPENED_CAMERA = 5;

    static final long DOUBLE_TAP_MS = 300L;
    static final long TAP_MAX_MS = 250L;
    static final float TAP_SLOP_DP = 12f;
    static final float DOUBLE_TAP_SLOP_DP = 48f;
    /** A finger that moved this far shows which gesture it makes. */
    static final float DECIDE_DP = 16f;
    static final float SWIPE_CHANGE_DP = 56f;
    /** The drag must start this close to the focus point. */
    static final float EXPOSURE_REACH_DP = 90f;
    /** A drag over this distance changes the exposure by one stop. */
    static final float DP_PER_EV = 90f;
    /** How long the sun next to the focus point stays ready after a tap or a change. */
    static final long EXPOSURE_WINDOW_MS = 3000L;
    static final long CAMERA_ROLL_HOLD_MS = 500L;
    private static final float CAMERA_ROLL_PAD_DP = 14f;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable OPEN_CAMERA = LocketViewfinderGestures::openPhoneCamera;
    private static final Runnable REDRAW = LocketGridDrawable::refreshAll;

    private static int mode = NONE;
    private static WeakReference<Activity> activityRef = new WeakReference<>(null);
    private static float density = 1f;
    private static long downTime;
    private static float downRawX;
    private static float downRawY;
    private static float downX;
    private static float downY;

    private static long lastTapMs;
    private static float lastTapX;
    private static float lastTapY;

    private static WeakReference<View> focusPreview = new WeakReference<>(null);
    private static long focusMs;
    private static long exposureChangedMs;
    private static float focusRawX;
    private static float focusRawY;
    private static float focusLocalX;
    private static float focusLocalY;
    private static int exposureTenths;
    private static int dragBaseTenths;

    private LocketViewfinderGestures() {
    }

    /** {@code true} once a gesture is taken over here, so that the rest of the touch goes nowhere else. */
    static boolean hasTakenOver() {
        return mode == SWIPE || mode == EXPOSURE || mode == OPENED_CAMERA;
    }

    /** Another part of the overlay took this touch. */
    static void forget() {
        MAIN.removeCallbacks(OPEN_CAMERA);
        mode = NONE;
    }

    /** Returns {@code true} when the event belongs to a gesture taken over here. */
    static boolean dispatch(Activity activity, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            return onDown(activity, event);
        }
        switch (mode) {
            case HOLDING_CAMERA_ROLL:
                return onHoldingCameraRoll(event, action);
            case OPENED_CAMERA:
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    mode = NONE;
                }
                return true;
            case TRACKING:
                return onTracking(activity, event, action);
            case SWIPE:
                return onSwipe(event, action);
            case EXPOSURE:
                return onExposure(event, action);
            default:
                return false;
        }
    }

    private static boolean onDown(Activity activity, MotionEvent event) {
        MAIN.removeCallbacks(OPEN_CAMERA);
        mode = NONE;
        activityRef = new WeakReference<>(activity);
        density = activity.getResources().getDisplayMetrics().density;
        downTime = event.getDownTime();
        downRawX = event.getRawX();
        downRawY = event.getRawY();
        downX = event.getX();
        downY = event.getY();
        if (LocketPatchesSettings.isPaused()) {
            return false;
        }
        if (isOptionOn(LocketPatchOption.GALLERY_HOLD_CAMERA)
                && LocketGridDrawable.hasVisibleCameraViewfinder()
                && LocketCameraButtons.isOn(LocketCameraButtons.CAMERA_ROLL, downRawX, downRawY,
                CAMERA_ROLL_PAD_DP * density)) {
            mode = HOLDING_CAMERA_ROLL;
            MAIN.postDelayed(OPEN_CAMERA, CAMERA_ROLL_HOLD_MS);
            return false;
        }
        if (LocketGridDrawable.viewfinderAt(downRawX, downRawY) != null) {
            mode = TRACKING;
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------- viewfinder

    private static boolean onTracking(Activity activity, MotionEvent event, int action) {
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            // A pinch belongs to Locket.
            mode = NONE;
            return false;
        }
        float dx = event.getRawX() - downRawX;
        float dy = event.getRawY() - downRawY;
        if (action == MotionEvent.ACTION_MOVE) {
            boolean swipeOn = isSwipeFilterOn();
            boolean exposureOn = isExposureReady(SystemClock.uptimeMillis())
                    && isNear(downRawX, downRawY, focusRawX, focusRawY, EXPOSURE_REACH_DP * density);
            switch (classify(dx, dy, density)) {
                case UNDECIDED:
                    // Locket only sees the move once it is clear that the gesture is not taken over here.
                    return swipeOn || exposureOn;
                case SIDEWAYS:
                    if (swipeOn) {
                        mode = SWIPE;
                        cancelForLocket(activity);
                        return true;
                    }
                    break;
                case UP_DOWN:
                    if (exposureOn) {
                        mode = EXPOSURE;
                        dragBaseTenths = exposureTenths;
                        cancelForLocket(activity);
                        LocketGridDrawable.invalidateHorizonOnly();
                        return true;
                    }
                    break;
                default:
                    break;
            }
            mode = NONE;
            return false;
        }
        mode = NONE;
        if (action == MotionEvent.ACTION_UP
                && event.getEventTime() - downTime <= TAP_MAX_MS
                && isNear(event.getRawX(), event.getRawY(), downRawX, downRawY, TAP_SLOP_DP * density)) {
            onTap(activity, event.getRawX(), event.getRawY(), event.getEventTime());
        }
        return false;
    }

    private static void onTap(Activity activity, float rawX, float rawY, long timeMs) {
        if (timeMs - lastTapMs <= DOUBLE_TAP_MS
                && isNear(rawX, rawY, lastTapX, lastTapY, DOUBLE_TAP_SLOP_DP * density)) {
            // Locket switches the camera on its own double tap.
            lastTapMs = 0L;
            endExposure();
            return;
        }
        lastTapMs = timeMs;
        lastTapX = rawX;
        lastTapY = rawY;
        // Locket focuses on this point; a new point starts with the saved exposure again.
        View preview = LocketGridDrawable.viewfinderAt(rawX, rawY);
        if (preview == null || !isOptionOn(LocketPatchOption.FOCUS_DRAG_EXPOSURE)
                || !LocketCameraProController.supportsExposure()) {
            return;
        }
        int saved = LocketCameraProController.savedExposureTenths();
        if (focusMs > 0L && exposureTenths != saved) {
            LocketCameraProController.applyTransientExposureTenths(saved);
        }
        int[] at = new int[2];
        preview.getLocationOnScreen(at);
        focusPreview = new WeakReference<>(preview);
        focusRawX = rawX;
        focusRawY = rawY;
        focusLocalX = rawX - at[0];
        focusLocalY = rawY - at[1];
        focusMs = SystemClock.uptimeMillis();
        exposureChangedMs = 0L;
        exposureTenths = saved;
        scheduleRedraw();
    }

    private static boolean onSwipe(MotionEvent event, int action) {
        if (action == MotionEvent.ACTION_UP) {
            mode = NONE;
            int step = filterStep(event.getRawX() - downRawX, density);
            if (step != 0) {
                changeFilter(step);
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            mode = NONE;
        }
        return true;
    }

    private static boolean onExposure(MotionEvent event, int action) {
        if (action == MotionEvent.ACTION_MOVE) {
            int tenths = exposureAfterDrag(dragBaseTenths, event.getRawY() - downRawY, density);
            if (tenths != exposureTenths && LocketCameraProController.applyTransientExposureTenths(tenths)) {
                exposureTenths = tenths;
                LocketGridDrawable.invalidateHorizonOnly();
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mode = NONE;
            exposureChangedMs = SystemClock.uptimeMillis();
            LocketPatchesLogger.info("Gestures", "Exposure set to "
                    + LocketCameraProController.formatEvLabel(exposureTenths) + " by dragging");
            scheduleRedraw();
        }
        return true;
    }

    private static void changeFilter(int step) {
        String[] order = LocketPhotoProcessor.FILTER_ORDER;
        String active = LocketPhotoProcessor.getActiveFilterPreset();
        int index = 0;
        for (int i = 0; i < order.length; i++) {
            if (order[i].equals(active)) {
                index = i;
            }
        }
        String next = order[Math.floorMod(index + step, order.length)];
        Activity activity = activityRef.get();
        LocketPhotoProcessor.chooseFilterPreset(activity, next);
        LocketGridDrawable.showTransientHud(LocketPhotoProcessor.filterDisplayName(next, LocketI18n.isVietnamese()));
        View preview = LocketGridDrawable.viewfinderAt(downRawX, downRawY);
        if (preview != null) {
            LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    // ---------------------------------------------------------------------------------------- camera roll

    private static boolean onHoldingCameraRoll(MotionEvent event, int action) {
        if (action == MotionEvent.ACTION_MOVE
                && isNear(event.getRawX(), event.getRawY(), downRawX, downRawY, TAP_SLOP_DP * density)) {
            return false;
        }
        MAIN.removeCallbacks(OPEN_CAMERA);
        mode = NONE;
        return false;
    }

    private static void openPhoneCamera() {
        Activity activity = activityRef.get();
        if (mode != HOLDING_CAMERA_ROLL || activity == null || activity.isFinishing()) {
            return;
        }
        mode = OPENED_CAMERA;
        // Locket would open the camera roll when the finger is lifted.
        cancelForLocket(activity);
        if (LocketPhoneCameraShot.start(activity)) {
            View held = LocketCameraButtons.find(LocketCameraButtons.CAMERA_ROLL);
            if (held != null) {
                LocketGridDrawable.performSafeHaptic(held, HapticFeedbackConstants.LONG_PRESS);
            }
            LocketPatchesLogger.info("Gestures", "Camera roll held: opened the phone's camera");
        }
    }

    // ------------------------------------------------------------------------------------- exposure hint

    /** {@code [x, y, tenths, dragging]} in the given viewfinder's pixels while the sun is shown, else {@code null}. */
    static float[] exposureHint(View preview, long nowMs) {
        if (preview == null || preview != focusPreview.get() || !isExposureReady(nowMs)) {
            return null;
        }
        return new float[]{focusLocalX, focusLocalY, exposureTenths, mode == EXPOSURE ? 1f : 0f};
    }

    /** The camera was opened again with the saved exposure. Any thread. */
    static void onCameraRestarted() {
        MAIN.post(LocketViewfinderGestures::endExposure);
    }

    private static boolean isExposureReady(long nowMs) {
        if (focusMs == 0L || !isOptionOn(LocketPatchOption.FOCUS_DRAG_EXPOSURE)) {
            return false;
        }
        return mode == EXPOSURE || nowMs - Math.max(focusMs, exposureChangedMs) < EXPOSURE_WINDOW_MS;
    }

    private static void endExposure() {
        focusMs = 0L;
        exposureChangedMs = 0L;
        exposureTenths = LocketCameraProController.savedExposureTenths();
        scheduleRedraw();
    }

    private static void scheduleRedraw() {
        MAIN.removeCallbacks(REDRAW);
        MAIN.post(REDRAW);
        MAIN.postDelayed(REDRAW, EXPOSURE_WINDOW_MS + 50L);
    }

    // ------------------------------------------------------------------------------------------- helpers

    private static boolean isSwipeFilterOn() {
        return isOptionOn(LocketPatchOption.VIEWFINDER_SWIPE_FILTER)
                && LocketPhotoProcessor.isLiveFilterFeatureActive();
    }

    private static boolean isOptionOn(LocketPatchOption option) {
        return LocketPatchesSettings.isApplied(option.feature)
                && LocketPatchesSettings.isActive(option.feature)
                && LocketPatchesSettings.getOptionBoolean(option);
    }

    /** Taps the middle of {@code view} for Locket, past this class. */
    static void tapForLocket(Activity activity, View view) {
        int[] at = new int[2];
        view.getLocationInWindow(at);
        tapForLocket(activity, at[0] + view.getWidth() * 0.5f, at[1] + view.getHeight() * 0.5f);
    }

    /** A short tap at a point of the window. */
    static void tapForLocket(Activity activity, float x, float y) {
        long down = SystemClock.uptimeMillis();
        sendToLocket(activity, down, down, MotionEvent.ACTION_DOWN, x, y);
        MAIN.postDelayed(() -> sendToLocket(activity, down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y), 40L);
    }

    /** Tells React Native that the touch is over, so it neither taps, scrolls nor pinches. */
    private static void cancelForLocket(Activity activity) {
        sendToLocket(activity, downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, downX, downY);
    }

    /** Dispatches past {@code MainActivity.dispatchTouchEvent}, so this class does not see the event itself. */
    private static void sendToLocket(Activity activity, long down, long time, int action, float x, float y) {
        if (activity == null || activity.getWindow() == null) {
            return;
        }
        MotionEvent event = MotionEvent.obtain(down, time, action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try {
            activity.getWindow().superDispatchTouchEvent(event);
        } finally {
            event.recycle();
        }
    }

    static final int UNDECIDED = 0;
    static final int SIDEWAYS = 1;
    static final int UP_DOWN = 2;
    static final int SLANTED = 3;

    /** What a finger that moved by {@code dx, dy} pixels does. */
    static int classify(float dx, float dy, float density) {
        float ax = Math.abs(dx);
        float ay = Math.abs(dy);
        if (Math.max(ax, ay) < DECIDE_DP * density) {
            return UNDECIDED;
        }
        if (ax > 1.8f * ay) {
            return SIDEWAYS;
        }
        return ay > 1.5f * ax ? UP_DOWN : SLANTED;
    }

    /** -1 for a swipe to the right (previous filter), +1 to the left (next filter), 0 when too short. */
    static int filterStep(float dx, float density) {
        if (Math.abs(dx) < SWIPE_CHANGE_DP * density) {
            return 0;
        }
        return dx < 0f ? 1 : -1;
    }

    /** Dragging up brightens, in steps of a tenth of a stop between -2 and +2. */
    static int exposureAfterDrag(int baseTenths, float dy, float density) {
        int tenths = baseTenths + Math.round(-dy / (DP_PER_EV * density) * 10f);
        return Math.max(-20, Math.min(20, tenths));
    }

    private static boolean isNear(float x1, float y1, float x2, float y2, float distance) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        return dx * dx + dy * dy <= distance * distance;
    }
}
