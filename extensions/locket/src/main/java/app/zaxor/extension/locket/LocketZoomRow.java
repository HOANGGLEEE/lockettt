// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketZoomRow.java
// Java / Android API 26+ / Focal length buttons between the camera viewfinder and the shutter button

package app.zaxor.extension.locket;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Always visible focal length buttons below the viewfinder, like in a stock camera app. Holding or dragging them
 * opens the {@link LocketZoomDial}.
 *
 * <p>The row is drawn in the overlay of the React Native view that holds the whole camera page, so it scrolls
 * with that page and React Native's own child views stay untouched. Taps arrive through
 * {@code MainActivity.dispatchTouchEvent}. A tap asks Locket's JavaScript to change the zoom, the same way the
 * volume keys do, so the zoom pill and pinch gesture keep the right value. The dial moves the camera directly,
 * because JavaScript answers every step with an animation, and tells JavaScript the result at the end.
 */
final class LocketZoomRow extends Drawable
        implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {

    private static final float BUTTON_DP = 32f;
    private static final float GAP_DP = 8f;
    private static final float PADDING_DP = 3f;
    /** The free strip between viewfinder and shutter is about 54 dp high; the row sits in its middle. */
    private static final float CENTER_BELOW_PREVIEW_DP = 27f;
    private static final float TOUCH_HEIGHT_DP = 48f;

    private static final long UPDATE_INTERVAL_MS = 100L;
    private static final long BOUNDS_INTERVAL_MS = 500L;
    /** JavaScript animates for 150 ms; a camera that has not moved after this did not get the message. */
    private static final long ZOOM_CONFIRM_MS = 500L;
    private static final long HOLD_MS = 300L;
    private static final float DRAG_SLOP_DP = 8f;
    private static final long DIAL_LINGER_MS = 900L;
    private static final long DIAL_FADE_MS = 140L;
    /** Below this point the shutter button begins. */
    private static final float DIAL_TOUCH_BELOW_EDGE_DP = 50f;
    private static final float AREA_BELOW_EDGE_DP = 100f;
    private static final double ZOOM_TOLERANCE = 0.05d;

    private static final int COLOR_ROW = 0x40000000;
    private static final int COLOR_PRESSED = 0x40FFFFFF;
    private static final int COLOR_ACTIVE = 0xFFFFFFFF;
    private static final int COLOR_ACTIVE_TEXT = 0xFF1C1B1F;
    private static final int COLOR_TEXT = 0xFFFFFFFF;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Main thread only, as is everything below except {@link #zoom}. */
    private static final Map<View, LocketZoomRow> ROWS = new HashMap<>();

    /** The zoom the camera was last asked for, from any source. */
    private static volatile double zoom = 1d;
    /** The zoom JavaScript believes in; differs from {@link #zoom} only while the dial is used. */
    private static volatile double scriptZoom = 1d;
    private static volatile boolean movingDirectly;
    /** Until then JavaScript's values are only its animation towards {@link #syncTarget}, where the camera already is. */
    private static volatile long syncUntilMs;
    private static volatile double syncTarget;
    private static Method setZoomMethod;
    private static double pendingTarget = Double.NaN;
    private static long lastBoundsMs;
    private static LocketZoomRow trackedRow;
    private static int trackedIndex = -1;
    private static boolean trackedInside;
    private static boolean dragging;
    private static float touchX;
    private static double dragStartZoom;

    private static final Runnable UPDATE_ALL = LocketZoomRow::updateAll;
    private static final Runnable SHOW_ZOOM = LocketZoomRow::showZoom;
    private static final Runnable CONFIRM_ZOOM = LocketZoomRow::confirmZoom;
    private static final Runnable START_DRAG = () -> startDrag(touchX);

    private final View preview;
    private final float density;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable update = this::update;
    private final Runnable hideDial = () -> showDial(false);
    private final Runnable redraw = this::invalidateSelf;
    private final LocketZoomDial dial;
    /** Where the buttons are, in the coordinates of {@link #host}; the drawable's bounds also hold the dial. */
    private Rect row = new Rect();

    private ViewGroup host;
    private ViewTreeObserver observer;
    private double[] stops = new double[0];
    private double shownZoom = Double.NaN;
    private long lastUpdateMs;
    private boolean updateScheduled;
    private boolean dialShown;
    private long dialChangedMs;

    private LocketZoomRow(View preview) {
        this.preview = preview;
        this.density = preview.getResources().getDisplayMetrics().density;
        this.dial = new LocketZoomDial(density);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
    }

    // ----------------------------------------------------------------------------------------- entry points

    static void attach(View preview) {
        if (ROWS.containsKey(preview)) {
            return;
        }
        LocketZoomRow row = new LocketZoomRow(preview);
        ROWS.put(preview, row);
        preview.addOnAttachStateChangeListener(row);
        if (preview.isAttachedToWindow()) {
            row.onViewAttachedToWindow(preview);
        }
    }

    static void detach(View preview) {
        LocketZoomRow row = ROWS.remove(preview);
        if (row != null) {
            preview.removeOnAttachStateChangeListener(row);
            row.onViewDetachedFromWindow(preview);
        }
    }

    /** Settings, lens or zoom may have changed. Safe on every thread. */
    static void refresh() {
        MAIN.removeCallbacks(UPDATE_ALL);
        MAIN.post(UPDATE_ALL);
    }

    /**
     * Called for every zoom value on its way to the camera, up to once per display frame. Returns {@code true}
     * when the value must not be sent, because JavaScript is only catching up with the dial.
     */
    static boolean onZoomRequested(double requested) {
        if (!movingDirectly) {
            scriptZoom = requested;
            if (SystemClock.uptimeMillis() < syncUntilMs) {
                if (Math.abs(requested - syncTarget) > 0.005d) {
                    return true;
                }
                syncUntilMs = 0L;
            }
        }
        if (requested != zoom) {
            zoom = requested;
            MAIN.removeCallbacks(SHOW_ZOOM);
            MAIN.post(SHOW_ZOOM);
        }
        return false;
    }

    private static void showZoom() {
        for (LocketZoomRow row : ROWS.values()) {
            row.shownZoom = currentZoom();
            row.invalidateSelf();
        }
    }

    /** A tapped stop counts at once, not only when the zoom animation has arrived. */
    private static double currentZoom() {
        return Double.isNaN(pendingTarget) ? zoom : pendingTarget;
    }

    /** Returns {@code true} when the touch belongs to the row and must not reach Locket. */
    static boolean dispatchTouch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getRawX();
        float y = event.getRawY();
        if (action == MotionEvent.ACTION_DOWN) {
            release();
            for (LocketZoomRow row : ROWS.values()) {
                boolean onDial = row.isOnDial(y);
                int index = onDial ? -1 : row.buttonAt(x, y);
                if (onDial || index >= 0) {
                    trackedRow = row;
                    trackedIndex = index;
                    trackedInside = true;
                    touchX = x;
                    if (onDial) {
                        startDrag(x);
                    } else {
                        MAIN.postDelayed(START_DRAG, HOLD_MS);
                        row.invalidateSelf();
                    }
                    return true;
                }
            }
            return false;
        }
        LocketZoomRow row = trackedRow;
        if (row == null) {
            return false;
        }
        boolean ended = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
        if (dragging) {
            if (ended) {
                row.endDrag();
            } else {
                row.drag(x);
            }
            return true;
        }
        boolean inside = row.buttonAt(x, y) == trackedIndex;
        if (ended) {
            int index = trackedIndex;
            release();
            if (action == MotionEvent.ACTION_UP && inside && index < row.stops.length) {
                row.select(row.stops[index]);
            }
        } else if (Math.abs(x - touchX) > DRAG_SLOP_DP * row.density) {
            startDrag(x);
        } else if (inside != trackedInside) {
            trackedInside = inside;
            row.invalidateSelf();
        }
        return true;
    }

    private static void release() {
        MAIN.removeCallbacks(START_DRAG);
        LocketZoomRow row = trackedRow;
        trackedRow = null;
        trackedIndex = -1;
        dragging = false;
        if (row != null) {
            row.invalidateSelf();
        }
    }

    // ------------------------------------------------------------------------------------------------ dial

    private static void startDrag(float x) {
        MAIN.removeCallbacks(START_DRAG);
        LocketZoomRow row = trackedRow;
        if (row == null || row.host == null) {
            return;
        }
        dragging = true;
        trackedIndex = -1;
        touchX = x;
        dragStartZoom = currentZoom();
        pendingTarget = Double.NaN;
        MAIN.removeCallbacks(CONFIRM_ZOOM);
        syncUntilMs = 0L;
        row.showDial(true);
        LocketGridDrawable.performSafeHaptic(row.preview, HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void drag(float x) {
        double target = LocketZoomDial.snap(LocketZoomDial.zoomAfterDrag(
                dragStartZoom, x - touchX, density, LocketCameraHardwarePro.getCachedMinZoom(),
                LocketCameraHardwarePro.getCachedMaxZoom()), dialStops(stops, LocketCameraHardwarePro.getCachedMaxZoom()));
        double before = zoom;
        if (Math.abs(target - before) < 0.005d || !moveCamera(target)) {
            return;
        }
        for (double stop : stops) {
            if (target == stop || (before < stop) != (target < stop)) {
                LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.CLOCK_TICK);
                break;
            }
        }
    }

    private void endDrag() {
        release();
        MAIN.removeCallbacks(hideDial);
        MAIN.postDelayed(hideDial, DIAL_LINGER_MS);
        double step = zoom - scriptZoom;
        if (Math.abs(step) > 0.001d) {
            syncTarget = zoom;
            syncUntilMs = SystemClock.uptimeMillis() + ZOOM_CONFIRM_MS;
            if (!tellScript(step)) {
                syncUntilMs = 0L;
            }
        }
        LocketPatchesLogger.info("ZoomRow", "Dial left at " + LocketCameraHardwarePro.formatZoomFactor(zoom));
    }

    /** Goes through {@code setZoom(D)}, where {@link LocketZoomPacer} limits how often the camera is asked. */
    private static boolean moveCamera(double target) {
        Object controller = LocketCameraProController.getActiveController();
        if (controller == null) {
            return false;
        }
        movingDirectly = true;
        try {
            if (setZoomMethod == null || setZoomMethod.getDeclaringClass() != controller.getClass()) {
                setZoomMethod = controller.getClass().getMethod("setZoom", double.class);
            }
            setZoomMethod.invoke(controller, target);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LocketPatchesLogger.warn("ZoomRow", "Dial could not move the camera: " + e);
            return false;
        } finally {
            movingDirectly = false;
        }
    }

    private void showDial(boolean show) {
        MAIN.removeCallbacks(hideDial);
        if (dialShown != show) {
            dialShown = show;
            dialChangedMs = SystemClock.uptimeMillis();
        }
        invalidateSelf();
    }

    private boolean isOnDial(float rawY) {
        if (!dialShown || host == null || !host.isShown()) {
            return false;
        }
        int[] at = new int[2];
        preview.getLocationOnScreen(at);
        float belowEdge = (rawY - at[1] - preview.getHeight()) / density;
        return belowEdge >= -LocketZoomDial.TOP_ABOVE_EDGE_DP && belowEdge <= DIAL_TOUCH_BELOW_EDGE_DP;
    }

    // --------------------------------------------------------------------------------------------- zooming

    private void select(double stop) {
        double target = LocketCameraHardwarePro.clampZoom(stop,
                LocketCameraHardwarePro.getCachedMinZoom(), LocketCameraHardwarePro.getCachedMaxZoom());
        LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.KEYBOARD_TAP);
        double step = target - scriptZoom;
        pendingTarget = target;
        syncUntilMs = 0L;
        boolean sent = Math.abs(step) <= 0.001d || tellScript(step);
        MAIN.removeCallbacks(CONFIRM_ZOOM);
        MAIN.postDelayed(CONFIRM_ZOOM, sent ? ZOOM_CONFIRM_MS : 0L);
        refresh();
    }

    /** Locket's volume key handler adds the step to its own zoom value and animates to the sum. */
    private static boolean tellScript(double step) {
        return LocketPatchesSettings.isApplied(LocketPatchFeature.VOLUME_ZOOM_AND_TIMER)
                && LocketJsChannel.emit("zoom", step > 0d ? "up" : "down", Math.abs(step));
    }

    /** Moves the camera directly when JavaScript did not, for example because its camera screen is busy. */
    private static void confirmZoom() {
        double target = pendingTarget;
        pendingTarget = Double.NaN;
        if (!Double.isNaN(target) && Math.abs(zoom - target) > ZOOM_TOLERANCE) {
            LocketPatchesLogger.info("ZoomRow", "Zoom set directly, Locket stayed at "
                    + LocketCameraHardwarePro.formatZoomFactor(zoom));
            LocketCameraHardwarePro.setZoomLiveClamped(target, true);
        }
        refresh();
    }

    // ------------------------------------------------------------------------------------- place and state

    @Override
    public void onViewAttachedToWindow(View v) {
        observer = preview.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
        update();
    }

    @Override
    public void onViewDetachedFromWindow(View v) {
        if (observer != null && observer.isAlive()) {
            observer.removeOnPreDrawListener(this);
        }
        observer = null;
        MAIN.removeCallbacks(update);
        updateScheduled = false;
        moveTo(null);
    }

    /** Locket shows its review screen and sheets above the viewfinder, so the row follows every redraw. */
    @Override
    public boolean onPreDraw() {
        if (!updateScheduled) {
            updateScheduled = true;
            long due = lastUpdateMs + UPDATE_INTERVAL_MS - SystemClock.uptimeMillis();
            MAIN.postDelayed(update, Math.max(0L, due));
        }
        return true;
    }

    private static void updateAll() {
        for (LocketZoomRow row : new ArrayList<>(ROWS.values())) {
            row.update();
        }
    }

    private void update() {
        updateScheduled = false;
        lastUpdateMs = SystemClock.uptimeMillis();
        try {
            double[] wanted = isWanted() ? visibleStops() : new double[0];
            ViewGroup page = wanted.length >= 2 ? findPage() : null;
            if (page == null) {
                moveTo(null);
                return;
            }
            int[] previewAt = new int[2];
            int[] pageAt = new int[2];
            preview.getLocationOnScreen(previewAt);
            page.getLocationOnScreen(pageAt);
            int[] p = placeRow(preview.getWidth(), preview.getHeight(), density, wanted.length);
            Rect place = new Rect(p[0], p[1], p[2], p[3]);
            place.offset(previewAt[0] - pageAt[0], previewAt[1] - pageAt[1]);
            boolean covered = LocketGridDrawable.isCoveredByHigherSibling(preview,
                    previewAt[0] + preview.getWidth() * 0.5f, previewAt[1] + preview.getHeight() * 0.5f)
                    || LocketGridDrawable.isCoveredByHigherSibling(page,
                    pageAt[0] + place.exactCenterX(), pageAt[1] + place.exactCenterY());
            if (covered) {
                moveTo(null);
                return;
            }
            double current = currentZoom();
            boolean changed = !Arrays.equals(wanted, stops) || current != shownZoom || !place.equals(row);
            stops = wanted;
            shownZoom = current;
            if (changed) {
                row = place;
                int edge = previewAt[1] - pageAt[1] + preview.getHeight();
                int left = previewAt[0] - pageAt[0];
                setBounds(left, Math.round(edge - LocketZoomDial.TOP_ABOVE_EDGE_DP * density),
                        left + preview.getWidth(), Math.round(edge + AREA_BELOW_EDGE_DP * density));
            }
            moveTo(page);
            if (changed) {
                invalidateSelf();
            }
        } catch (RuntimeException e) {
            LocketPatchesLogger.warn("ZoomRow", "Row hidden: " + e);
            moveTo(null);
        }
    }

    private boolean isWanted() {
        return !LocketPatchesSettings.isPaused()
                && LocketCameraHardwarePro.isZoomPickerActive()
                && LocketPatchesSettings.getOptionBoolean(LocketPatchOption.ZOOM_PICKER_ROW)
                && LocketGridDrawable.isViewLive(preview);
    }

    private static double[] visibleStops() {
        long now = SystemClock.uptimeMillis();
        if (now - lastBoundsMs >= BOUNDS_INTERVAL_MS) {
            lastBoundsMs = now;
            LocketCameraHardwarePro.pollLiveZoom();
        }
        return supportedStops(
                LocketCameraHardwarePro.parseQuickZoomStops(
                        LocketPatchesSettings.getOptionString(LocketPatchOption.ZOOM_PICKER_STOPS)),
                LocketCameraHardwarePro.getCachedMinZoom(), LocketCameraHardwarePro.getCachedMaxZoom());
    }

    /** The closest view around the viewfinder that also has room for the row below it. */
    private ViewGroup findPage() {
        int[] previewAt = new int[2];
        int[] at = new int[2];
        preview.getLocationOnScreen(previewAt);
        float bottom = previewAt[1] + preview.getHeight() + 2f * CENTER_BELOW_PREVIEW_DP * density;
        for (ViewParent parent = preview.getParent(); parent instanceof ViewGroup; parent = parent.getParent()) {
            ViewGroup group = (ViewGroup) parent;
            group.getLocationOnScreen(at);
            if (at[1] + group.getHeight() >= bottom) {
                return group;
            }
        }
        return null;
    }

    private void moveTo(ViewGroup page) {
        if (host == page) {
            return;
        }
        if (host != null) {
            host.getOverlay().remove(this);
        }
        if (page == null) {
            if (trackedRow == this) {
                release();
            }
            MAIN.removeCallbacks(hideDial);
            dialShown = false;
            dialChangedMs = 0L;
        }
        host = page;
        if (page != null) {
            page.getOverlay().add(this);
        }
    }

    private int buttonAt(float rawX, float rawY) {
        if (host == null || !host.isShown()) {
            return -1;
        }
        int[] at = new int[2];
        host.getLocationOnScreen(at);
        if (Math.abs(rawY - at[1] - row.exactCenterY()) > TOUCH_HEIGHT_DP * 0.5f * density) {
            return -1;
        }
        return indexAt(rawX - at[0] - row.left, row.width(), stops.length);
    }

    // --------------------------------------------------------------------------------------------- drawing

    @Override
    public void draw(Canvas canvas) {
        if (stops.length == 0 || row.isEmpty()) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        float faded = Math.min(1f, (now - dialChangedMs) / (float) DIAL_FADE_MS);
        float dialAlpha = dialShown ? faded : 1f - faded;
        if (faded < 1f) {
            scheduleSelf(redraw, now + 8L);
        }
        if (dialAlpha < 1f) {
            drawButtons(canvas, 1f - dialAlpha);
        }
        if (dialAlpha > 0f) {
            dial.draw(canvas, row.exactCenterX(), getBounds().top, shownZoom,
                    LocketCameraHardwarePro.getCachedMinZoom(), LocketCameraHardwarePro.getCachedMaxZoom(),
                    dialStops(stops, LocketCameraHardwarePro.getCachedMaxZoom()),
                    isFindX8Ultra() && !LocketCameraProController.isFrontCameraActive(), dialAlpha);
        }
    }

    private void drawButtons(Canvas canvas, float alpha) {
        int count = stops.length;
        float round = row.height() * 0.5f;
        fillPaint.setColor(faded(COLOR_ROW, alpha));
        canvas.drawRoundRect(row.left, row.top, row.right, row.bottom, round, round, fillPaint);
        int active = activeIndex(stops, shownZoom);
        float cell = row.width() / (float) count;
        float radius = BUTTON_DP * 0.5f * density;
        for (int i = 0; i < count; i++) {
            float cx = row.left + cell * (i + 0.5f);
            float cy = row.exactCenterY();
            boolean pressed = trackedRow == this && trackedIndex == i && trackedInside;
            if (i == active || pressed) {
                fillPaint.setColor(faded(i == active ? COLOR_ACTIVE : COLOR_PRESSED, alpha));
                canvas.drawCircle(cx, cy, radius, fillPaint);
            }
            String label = label(stops[i], shownZoom, i == active);
            textPaint.setTextSize((label.length() > 3 ? 11f : 12.5f) * density);
            textPaint.setColor(faded(i == active ? COLOR_ACTIVE_TEXT : COLOR_TEXT, alpha));
            canvas.drawText(label, cx, cy - (textPaint.ascent() + textPaint.descent()) * 0.5f, textPaint);
        }
    }

    private static int faded(int color, float alpha) {
        return (Math.round((color >>> 24) * alpha) << 24) | (color & 0x00FFFFFF);
    }

    /** The dial names real focal lengths, which are only known for this phone. */
    private static boolean isFindX8Ultra() {
        return "PKJ110".equals(Build.MODEL);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    // ------------------------------------------------------------------------------------------- pure parts

    /** Left, top, right and bottom of the row, relative to the viewfinder's top left corner. */
    static int[] placeRow(int previewWidth, int previewHeight, float density, int count) {
        float width = (count * BUTTON_DP + (count - 1) * GAP_DP + 2f * PADDING_DP + GAP_DP) * density;
        float height = (BUTTON_DP + 2f * PADDING_DP) * density;
        float centerX = previewWidth * 0.5f;
        float centerY = previewHeight + CENTER_BELOW_PREVIEW_DP * density;
        return new int[]{
                Math.round(centerX - width * 0.5f), Math.round(centerY - height * 0.5f),
                Math.round(centerX + width * 0.5f), Math.round(centerY + height * 0.5f)};
    }

    /** Leaves out what the current lens cannot do, such as 0.6x on the front camera. */
    static double[] supportedStops(double[] stops, double minZoom, double maxZoom) {
        List<Double> kept = new ArrayList<>();
        for (double stop : stops) {
            if (stop >= minZoom - ZOOM_TOLERANCE && stop <= maxZoom + ZOOM_TOLERANCE) {
                kept.add(stop);
            }
        }
        double[] result = new double[kept.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = kept.get(i);
        }
        return result;
    }

    /** The dial also names 10x and its upper end, which the row has no room for. */
    static double[] dialStops(double[] stops, double maxZoom) {
        double[] all = stops;
        for (double extra : new double[]{10d, maxZoom}) {
            double last = all.length == 0 ? 0d : all[all.length - 1];
            if (extra > last + 0.5d && extra <= maxZoom) {
                all = Arrays.copyOf(all, all.length + 1);
                all[all.length - 1] = extra;
            }
        }
        return all;
    }

    /** The last stop the zoom has reached, so 1.7x belongs to the 1x button. */
    static int activeIndex(double[] stops, double zoom) {
        int active = 0;
        for (int i = 1; i < stops.length; i++) {
            if (zoom >= stops[i] - ZOOM_TOLERANCE) {
                active = i;
            }
        }
        return active;
    }

    /** The active button shows the exact zoom, the others their stop. */
    static String label(double stop, double zoom, boolean active) {
        String text = LocketCameraHardwarePro.formatZoomFactor(active ? zoom : stop);
        return active ? text : text.substring(0, text.length() - 1);
    }

    /** Returns the button at {@code x} pixels from the row's left edge, or {@code -1}. */
    static int indexAt(float x, float width, int count) {
        return count > 0 && x >= 0f && x < width ? Math.min(count - 1, (int) (x * count / width)) : -1;
    }
}
