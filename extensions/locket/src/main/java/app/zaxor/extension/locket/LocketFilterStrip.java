// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketFilterStrip.java
// Java / Android API 26+ / Row of filters to choose from at the bottom of the camera viewfinder

package app.zaxor.extension.locket;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

/**
 * The filters to choose from, opened with the round button on the viewfinder. A tap applies a filter at once and
 * leaves the row open, so that filters can be compared on the live picture.
 *
 * <p>Each filter is shown on a small picture of the scene the camera sees, renewed while the row is open.
 * Holding a filter shows a slider for its strength; the finger keeps sliding sideways to set it.
 * {@link LocketGridDrawable} draws the row and passes the touches on. Main thread only.
 */
final class LocketFilterStrip {

    private static final float SIDE_MARGIN_DP = 12f;
    private static final float GAP_ABOVE_BUTTON_DP = 10f;
    private static final float PADDING_DP = 9f;
    static final float CELL_DP = 58f;
    private static final float PICTURE_DP = 44f;
    private static final float PICTURE_CORNER_DP = 12f;
    private static final float LABEL_HEIGHT_DP = 16f;
    private static final float LABEL_SIZE_DP = 9.5f;
    private static final float PANEL_CORNER_DP = 21f;
    private static final float PANEL_HEIGHT_DP = PADDING_DP + PICTURE_DP + LABEL_HEIGHT_DP + 5f;
    private static final long FADE_MS = 160L;
    private static final long PICTURE_INTERVAL_MS = 200L;
    /** A copy of a TextureView holds up the main thread; the pause after it is at least this many times as long. */
    private static final long PICTURE_PAUSE_FACTOR = 25L;
    static final long HOLD_MS = 450L;
    /** How long the strength slider stays after the finger is lifted. */
    private static final long STRENGTH_SHOWN_MS = 1800L;
    static final int STRENGTH_STEP = 5;
    private static final float TRACK_INSET_DP = 26f;

    private static final int COLOR_PANEL = 0xB3000000;
    private static final int COLOR_PANEL_EDGE = 0x33FFFFFF;
    private static final int COLOR_LABEL = 0xD9FFFFFF;
    private static final int COLOR_NO_PICTURE = 0x26FFFFFF;

    private static LocketFilterStrip open;

    private final View preview;
    private final Runnable redraw;
    private final float density;
    private final int touchSlop;
    private final int maxFlingVelocity;
    private final OverScroller scroller;
    private final Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF panel = new RectF();
    private final RectF picture = new RectF();
    private final Runnable renewScene = this::renewScene;
    private final Runnable holdTile = this::onHoldTile;
    private final Runnable hideStrength = this::hideStrength;

    /** One per filter, all with the same picture of the scene. */
    private Paint[] picturePaints;
    private String paintsLook;
    private Shader scene;
    private int scroll;
    private long changedMs;
    private boolean dragging;
    private float downX;
    private float lastX;
    private VelocityTracker velocity;
    private int heldIndex = -1;
    private boolean strengthShown;
    private boolean adjusting;
    private int strengthBase;
    private int strength;

    /** {@code redraw} repaints the drawable that calls {@link #draw}. */
    LocketFilterStrip(View preview, float density, Runnable redraw) {
        this.preview = preview;
        this.density = density;
        this.redraw = redraw;
        Context context = preview.getContext();
        ViewConfiguration configuration = ViewConfiguration.get(context);
        touchSlop = configuration.getScaledTouchSlop();
        maxFlingVelocity = configuration.getScaledMaximumFlingVelocity();
        scroller = new OverScroller(context);
        edgePaint.setStyle(Paint.Style.STROKE);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
    }

    // --------------------------------------------------------------------------------------- open and close

    boolean isOpen() {
        return open == this;
    }

    void toggle() {
        if (open == this) {
            close();
            return;
        }
        close();
        open = this;
        changedMs = SystemClock.uptimeMillis();
        scroller.abortAnimation();
        scroll = scrollToCenter(activeIndex(), panelWidth(), density);
        renewScene();
        redraw.run();
    }

    static void close() {
        LocketFilterStrip strip = open;
        if (strip != null) {
            open = null;
            strip.preview.removeCallbacks(strip.renewScene);
            strip.preview.removeCallbacks(strip.hideStrength);
            strip.endTouch();
            strip.strengthShown = false;
            strip.changedMs = SystemClock.uptimeMillis();
            strip.redraw.run();
        }
    }

    // ------------------------------------------------------------------------------------------------ scene

    private void renewScene() {
        preview.removeCallbacks(renewScene);
        if (!isOpen()) {
            return;
        }
        long startMs = SystemClock.uptimeMillis();
        boolean moving = velocity != null || !scroller.isFinished();
        if (scene == null || (!moving && LocketGridDrawable.isViewfinderInFront())) {
            LocketScenePicture.take(preview, Math.round(PICTURE_DP * density), this::showScene);
        }
        long heldUpMs = SystemClock.uptimeMillis() - startMs;
        preview.postDelayed(renewScene, Math.max(PICTURE_INTERVAL_MS, heldUpMs * PICTURE_PAUSE_FACTOR));
    }

    private void showScene(Bitmap picture) {
        scene = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        if (picturePaints != null) {
            for (Paint paint : picturePaints) {
                paint.setShader(scene);
            }
        }
        redraw.run();
    }

    // ------------------------------------------------------------------------------------------------ touch

    /** Returns {@code true} when the touch belongs to the open row and must not reach Locket. */
    static boolean dispatchTouch(MotionEvent event) {
        LocketFilterStrip strip = open;
        return strip != null && strip.onTouch(event);
    }

    private boolean onTouch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getRawX();
        if (action == MotionEvent.ACTION_DOWN) {
            endTouch();
            if (!isOnPanel(x, event.getRawY())) {
                return false;
            }
            scroller.abortAnimation();
            dragging = false;
            downX = x;
            lastX = x;
            velocity = VelocityTracker.obtain();
            velocity.addMovement(event);
            if (strengthShown) {
                // Touching the slider again carries on from the strength it shows.
                preview.removeCallbacks(hideStrength);
                startAdjusting(x);
            } else {
                int[] at = new int[2];
                preview.getLocationOnScreen(at);
                heldIndex = indexAt(x - at[0] - SIDE_MARGIN_DP * density, scroll, density);
                preview.postDelayed(holdTile, HOLD_MS);
            }
            return true;
        }
        if (velocity == null) {
            return false;
        }
        velocity.addMovement(event);
        if (adjusting) {
            if (action == MotionEvent.ACTION_MOVE) {
                int next = strengthAfterDrag(strengthBase, x - downX, trackWidth());
                if (next != strength) {
                    strength = next;
                    LocketPatchesSettings.setOptionIntLive(preview.getContext(),
                            LocketPatchOption.CAMERA_FILTER_INTENSITY_PCT, next);
                    redraw.run();
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                LocketPatchesSettings.setOptionInt(preview.getContext(),
                        LocketPatchOption.CAMERA_FILTER_INTENSITY_PCT, strength);
                preview.postDelayed(hideStrength, STRENGTH_SHOWN_MS);
                endTouch();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (!dragging && Math.abs(x - downX) > touchSlop) {
                dragging = true;
                preview.removeCallbacks(holdTile);
            }
            if (!dragging) {
                lastX = x;
            }
            if (dragging) {
                scroll = clampScroll(Math.round(scroll + lastX - x), panelWidth(), density);
                lastX = x;
                redraw.run();
            }
        } else if (action == MotionEvent.ACTION_UP) {
            if (dragging) {
                velocity.computeCurrentVelocity(1000, maxFlingVelocity);
                scroller.fling(scroll, 0, Math.round(-velocity.getXVelocity()), 0,
                        0, maxScroll(panelWidth(), density), 0, 0);
                redraw.run();
            } else {
                int[] at = new int[2];
                preview.getLocationOnScreen(at);
                select(indexAt(x - at[0] - SIDE_MARGIN_DP * density, scroll, density));
            }
            endTouch();
        } else if (action == MotionEvent.ACTION_CANCEL) {
            endTouch();
        }
        return true;
    }

    private void endTouch() {
        preview.removeCallbacks(holdTile);
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
        dragging = false;
        adjusting = false;
        heldIndex = -1;
    }

    private void onHoldTile() {
        int index = heldIndex;
        if (velocity == null || dragging || index <= 0) {
            // "Original" has no strength.
            return;
        }
        if (index != activeIndex()) {
            select(index);
        }
        strengthShown = true;
        startAdjusting(lastX);
        LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.LONG_PRESS);
        redraw.run();
    }

    private void startAdjusting(float x) {
        adjusting = true;
        downX = x;
        strengthBase = LocketPatchesSettings.getOptionInt(LocketPatchOption.CAMERA_FILTER_INTENSITY_PCT);
        strength = strengthBase;
    }

    private void hideStrength() {
        if (strengthShown && !adjusting) {
            strengthShown = false;
            redraw.run();
        }
    }

    private float trackWidth() {
        return panelWidth() - 2f * TRACK_INSET_DP * density;
    }

    /** Sliding over the whole track goes from the weakest to the full strength, in steps of 5 %. */
    static int strengthAfterDrag(int base, float dx, float trackWidth) {
        LocketPatchOption option = LocketPatchOption.CAMERA_FILTER_INTENSITY_PCT;
        float range = option.maxValue - option.minValue;
        int raw = base + Math.round(dx / Math.max(1f, trackWidth) * range / STRENGTH_STEP) * STRENGTH_STEP;
        return option.clampInt(raw);
    }

    private boolean isOnPanel(float rawX, float rawY) {
        if (!LocketGridDrawable.isViewLive(preview)) {
            return false;
        }
        int[] at = new int[2];
        preview.getLocationOnScreen(at);
        float[] p = panelRect(preview.getWidth(), preview.getHeight(), density);
        return rawX >= at[0] + p[0] && rawX <= at[0] + p[2] && rawY >= at[1] + p[1] && rawY <= at[1] + p[3]
                && !LocketGridDrawable.isCoveredByHigherSibling(preview, rawX, rawY);
    }

    private void select(int index) {
        if (index < 0) {
            return;
        }
        String filter = LocketPhotoProcessor.FILTER_ORDER[index];
        LocketPhotoProcessor.chooseFilterPreset(preview.getContext(), filter);
        LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.KEYBOARD_TAP);
        int target = scrollToCenter(index, panelWidth(), density);
        scroller.startScroll(scroll, 0, target - scroll, 0, 220);
        redraw.run();
        LocketPatchesLogger.debug("FilterStrip", "Filter chosen: " + filter);
    }

    private static int activeIndex() {
        String active = LocketPhotoProcessor.getActiveFilterPreset();
        for (int i = 0; i < LocketPhotoProcessor.FILTER_ORDER.length; i++) {
            if (LocketPhotoProcessor.FILTER_ORDER[i].equals(active)) {
                return i;
            }
        }
        return 0;
    }

    // ----------------------------------------------------------------------------------------------- layout

    /** Left, top, right and bottom of the row inside a viewfinder of the given size. */
    static float[] panelRect(float width, float height, float density) {
        float bottom = height - (LocketGridDrawable.BTN_BOTTOM_DP + LocketGridDrawable.BTN_SIZE_DP
                + GAP_ABOVE_BUTTON_DP) * density;
        float side = SIDE_MARGIN_DP * density;
        return new float[]{side, bottom - PANEL_HEIGHT_DP * density, width - side, bottom};
    }

    private float panelWidth() {
        return preview.getWidth() - 2f * SIDE_MARGIN_DP * density;
    }

    static int maxScroll(float panelWidth, float density) {
        float content = (LocketPhotoProcessor.FILTER_ORDER.length * CELL_DP + PADDING_DP) * density;
        return Math.max(0, Math.round(content - panelWidth));
    }

    static int clampScroll(int scroll, float panelWidth, float density) {
        return Math.max(0, Math.min(maxScroll(panelWidth, density), scroll));
    }

    static int scrollToCenter(int index, float panelWidth, float density) {
        float center = (PADDING_DP * 0.5f + (index + 0.5f) * CELL_DP) * density;
        return clampScroll(Math.round(center - panelWidth * 0.5f), panelWidth, density);
    }

    /** The filter at {@code x} pixels from the left edge of the row, or -1. */
    static int indexAt(float x, int scroll, float density) {
        int index = (int) Math.floor((x + scroll - PADDING_DP * 0.5f * density) / (CELL_DP * density));
        return index >= 0 && index < LocketPhotoProcessor.FILTER_ORDER.length ? index : -1;
    }

    // ---------------------------------------------------------------------------------------------- drawing

    void draw(Canvas canvas, float width, float height) {
        long elapsed = SystemClock.uptimeMillis() - changedMs;
        boolean moving = changedMs > 0L && elapsed < FADE_MS;
        float faded = moving ? elapsed / (float) FADE_MS : 1f;
        float alpha = isOpen() ? faded : 1f - faded;
        if (alpha <= 0f || changedMs == 0L) {
            return;
        }
        if (scroller.computeScrollOffset()) {
            scroll = clampScroll(scroller.getCurrX(), width - 2f * SIDE_MARGIN_DP * density, density);
            moving = true;
        }
        preparePaints();

        float[] p = panelRect(width, height, density);
        panel.set(p[0], p[1], p[2], p[3]);
        float corner = PANEL_CORNER_DP * density;
        canvas.save();
        canvas.translate(0f, (1f - alpha) * 8f * density);
        panelPaint.setColor(withAlpha(COLOR_PANEL, alpha));
        canvas.drawRoundRect(panel, corner, corner, panelPaint);
        edgePaint.setColor(withAlpha(COLOR_PANEL_EDGE, alpha));
        edgePaint.setStrokeWidth(density);
        canvas.drawRoundRect(panel, corner, corner, edgePaint);
        clip.reset();
        clip.addRoundRect(panel, corner, corner, Path.Direction.CW);
        canvas.clipPath(clip);

        boolean vietnamese = LocketI18n.isVietnamese();
        int active = activeIndex();
        int accent = LocketAccentColorEngine.getActiveAccentArgb();
        if (strengthShown) {
            drawStrength(canvas, active, accent, alpha, vietnamese);
            canvas.restore();
            if (moving) {
                preview.postOnAnimation(redraw);
            }
            return;
        }
        float cell = CELL_DP * density;
        float size = PICTURE_DP * density;
        float pictureCorner = PICTURE_CORNER_DP * density;
        labelPaint.setTextSize(LABEL_SIZE_DP * density);
        for (int i = 0; i < picturePaints.length; i++) {
            float left = panel.left + PADDING_DP * 0.5f * density + i * cell - scroll;
            if (left + cell < panel.left || left > panel.right) {
                continue;
            }
            canvas.save();
            canvas.translate(left + (cell - size) * 0.5f, panel.top + PADDING_DP * density);
            picture.set(0f, 0f, size, size);
            if (scene != null) {
                picturePaints[i].setAlpha(Math.round(255f * alpha));
                canvas.drawRoundRect(picture, pictureCorner, pictureCorner, picturePaints[i]);
            } else {
                panelPaint.setColor(withAlpha(COLOR_NO_PICTURE, alpha));
                canvas.drawRoundRect(picture, pictureCorner, pictureCorner, panelPaint);
            }
            if (i == active) {
                edgePaint.setColor(withAlpha(accent, alpha));
                edgePaint.setStrokeWidth(2f * density);
                picture.inset(-2.5f * density, -2.5f * density);
                canvas.drawRoundRect(picture, pictureCorner + 2.5f * density, pictureCorner + 2.5f * density, edgePaint);
            }
            canvas.restore();
            labelPaint.setColor(withAlpha(i == active ? accent : COLOR_LABEL, alpha));
            canvas.drawText(label(LocketPhotoProcessor.FILTER_ORDER[i], vietnamese), left + cell * 0.5f,
                    panel.top + (PADDING_DP + PICTURE_DP + LABEL_HEIGHT_DP - 2f) * density, labelPaint);
        }
        canvas.restore();
        if (moving) {
            preview.postOnAnimation(redraw);
        }
    }

    private void drawStrength(Canvas canvas, int active, int accent, float alpha, boolean vietnamese) {
        int pct = adjusting ? strength
                : LocketPatchesSettings.getOptionInt(LocketPatchOption.CAMERA_FILTER_INTENSITY_PCT);
        LocketPatchOption option = LocketPatchOption.CAMERA_FILTER_INTENSITY_PCT;
        float share = (pct - option.minValue) / (float) (option.maxValue - option.minValue);
        float left = panel.left + TRACK_INSET_DP * density;
        float right = panel.right - TRACK_INSET_DP * density;
        float y = panel.top + panel.height() * 0.66f;
        float knob = left + (right - left) * share;

        labelPaint.setTextSize(12f * density);
        labelPaint.setColor(withAlpha(COLOR_LABEL, alpha));
        String name = label(LocketPhotoProcessor.FILTER_ORDER[active], vietnamese);
        canvas.drawText(name + " · " + (vietnamese ? "Độ đậm " : "Strength ") + pct + "%",
                panel.centerX(), panel.top + panel.height() * 0.36f, labelPaint);

        edgePaint.setStrokeWidth(3f * density);
        edgePaint.setStrokeCap(Paint.Cap.ROUND);
        edgePaint.setColor(withAlpha(0x59FFFFFF, alpha));
        canvas.drawLine(knob, y, right, y, edgePaint);
        edgePaint.setColor(withAlpha(accent, alpha));
        canvas.drawLine(left, y, knob, y, edgePaint);
        edgePaint.setStrokeCap(Paint.Cap.BUTT);
        panelPaint.setColor(withAlpha(0xFFFFFFFF, alpha));
        canvas.drawCircle(knob, y, 8f * density, panelPaint);
    }

    private void preparePaints() {
        // The key names everything that changes the colors besides the filter itself.
        String look = LocketPhotoProcessor.buildLiveFilterKey(LocketPhotoProcessor.FILTER_IOS_VIVID,
                LocketPatchesSettings.getOptionInt(LocketPatchOption.CAMERA_FILTER_INTENSITY_PCT));
        if (look.equals(paintsLook)) {
            return;
        }
        paintsLook = look;
        picturePaints = new Paint[LocketPhotoProcessor.FILTER_ORDER.length];
        for (int i = 0; i < picturePaints.length; i++) {
            picturePaints[i] = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            picturePaints[i].setColorFilter(
                    LocketPhotoProcessor.liveColorFilter(LocketPhotoProcessor.FILTER_ORDER[i]));
            picturePaints[i].setShader(scene);
        }
    }

    private static int withAlpha(int argb, float alpha) {
        return (Math.round((argb >>> 24) * alpha) << 24) | (argb & 0x00FFFFFF);
    }

    /** Names that fit below a small picture; the settings use the longer ones. */
    static String label(String filter, boolean vietnamese) {
        switch (filter) {
            case LocketPhotoProcessor.FILTER_NONE:
                return vietnamese ? "Gốc" : "Original";
            case LocketPhotoProcessor.FILTER_IOS_VIVID:
                return vietnamese ? "Sống động" : "Vivid";
            case LocketPhotoProcessor.FILTER_FUJI_CLASSIC:
                return "Fuji";
            case LocketPhotoProcessor.FILTER_GOLDEN_HOUR:
                return vietnamese ? "Hoàng hôn" : "Golden";
            case LocketPhotoProcessor.FILTER_COOL_TOKYO:
                return "Tokyo";
            case LocketPhotoProcessor.FILTER_BW_NOIR:
                return vietnamese ? "Đen trắng" : "B&W";
            case LocketPhotoProcessor.FILTER_PASTEL_DREAM:
                return "Pastel";
            case LocketPhotoProcessor.FILTER_MOODY_NIGHT:
                return vietnamese ? "Đêm" : "Night";
            case LocketPhotoProcessor.FILTER_PEACH_GLOW:
                return vietnamese ? "Đào" : "Peach";
            case LocketPhotoProcessor.FILTER_SOFT_PINK:
                return vietnamese ? "Hồng" : "Pink";
            case LocketPhotoProcessor.FILTER_CPM35:
                return "CPM35";
            case LocketPhotoProcessor.FILTER_DISPOSABLE:
                return "Film 98";
            default:
                return LocketPhotoProcessor.filterDisplayName(filter, vietnamese);
        }
    }
}
