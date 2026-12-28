// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBooth.java
// Java / Android API 26+ / Photobooth on the viewfinder: live picture in each cell, countdown, finished photo

package app.zaxor.extension.locket;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Takes the photos of a {@link LocketBoothFrame} one after the other, without Locket's review screen in between.
 *
 * <p>The frame covers the viewfinder. The cell whose turn it is shows copies of the camera image, about 30 a
 * second, so the user sees exactly what will be in the cell; cells that are done show their photo. Locket's shutter
 * reports here instead of taking a photo because JavaScript believes a self-timer is set (see
 * {@link LocketBridgeDispatcher}). With a countdown one press fills every cell. The finished picture is handed to
 * the review screen like a text card: staged, followed by a real shutter press.
 *
 * <p>Main thread only, except where noted.
 */
public final class LocketBooth {

    static final int PHOTO_SIDE = 1440;
    /** A cell of a frame with several photos is at most about 800 pixels long in the finished picture. */
    static final int SHOT_SIDE = 1080;
    private static final int MAX_COPY_SIDE = 1600;
    private static final int MAX_LIVE_SIDE = 900;
    private static final long LIVE_INTERVAL_MS = 33L;
    private static final long COVERED_POLL_MS = 300L;
    private static final long FLASH_MS = 160L;
    /** The finished frame stays this long before the review opens, so a cell can still be tapped. */
    private static final long SHOW_FINISHED_MS = 900L;
    private static final long REVIEW_TIMEOUT_MS = 2_500L;
    private static final long SHOT_TIMEOUT_MS = 1_500L;
    private static final long HOLD_MS = 450L;
    private static final float TAP_SLOP_DP = 12f;
    private static final float CLOSE_GAP_DP = 6f;
    private static final String PREF_FRAME = "lp_booth_frame";

    private static final int COLOR_EMPTY = 0xFF1A1A1D;
    private static final int COLOR_BEHIND = 0xFF000000;
    private static final int COLOR_BUTTON = 0x8A000000;

    private static final int NOTHING = 0;
    private static final int BUTTON = 1;
    private static final int CLOSE = 2;
    private static final int VIEWFINDER = 3;
    /** A hold has done its work; the rest of the touch goes nowhere. */
    private static final int USED_UP = 4;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "LocketBooth");
        thread.setDaemon(true);
        return thread;
    });
    private static final Runnable LIVE = LocketBooth::renewLive;
    private static final Runnable COUNT = LocketBooth::onSecond;
    private static final Runnable DELIVER = LocketBooth::deliver;
    private static final Runnable HELD = LocketBooth::onHeld;

    /** One frame in use. */
    private static final class Session {
        final LocketBoothFrame frame;
        final Bitmap art;
        /** What the cells show; {@code null} for a cell without a photo. */
        final Bitmap[] photos;
        /** The filter a photo is still drawn with until its finished version is there. */
        final ColorFilter[] looks;
        /** Finished photos, written and read on the worker. */
        final Bitmap[] finished;
        LocketScenePicture.Copy live;
        LocketScenePicture.Copy spare = new LocketScenePicture.Copy();
        int liveSide;
        boolean copying;
        boolean shooting;
        boolean counting;
        int secondsLeft;
        long secondStartMs;
        int countdown;
        long flashMs;
        int flashCell = -1;

        Session(LocketBoothFrame frame, Bitmap art) {
            this.frame = frame;
            this.art = art;
            int count = frame.cells.size();
            photos = new Bitmap[count];
            looks = new ColorFilter[count];
            finished = new Bitmap[count];
        }

        int nextCell() {
            return nextEmpty(photos);
        }
    }

    private static Session session;
    /** Read from the JavaScript thread. */
    private static volatile boolean on;
    private static volatile boolean delivering;
    private static int opening;

    private static int pressed = NOTHING;
    private static MotionEvent down;
    private static boolean moved;

    private static final Paint PHOTO = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint LINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TEXT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF BOX = new RectF();

    private LocketBooth() {
    }

    // ------------------------------------------------------------------------------------------ on and off

    /** The shutter can only report here through the JavaScript hook of the self-timer patch. Any thread. */
    static boolean isAvailable() {
        return LocketBurstPhotoboothEngine.isFeatureActive()
                && LocketPatchesSettings.isApplied(LocketPatchFeature.VOLUME_ZOOM_AND_TIMER);
    }

    /** {@code true} while a frame covers the viewfinder. Any thread. */
    static boolean isOn() {
        return on && isAvailable();
    }

    /** {@code true} while the press that opens the review is this class's own. Any thread. */
    static boolean isDelivering() {
        return delivering;
    }

    static LocketBoothFrame currentFrame() {
        return session != null ? session.frame : null;
    }

    static String lastFrameId() {
        return LocketPatchesSettings.getExtraString(PREF_FRAME, "");
    }

    /** Puts a frame over the viewfinder. The frame is drawn on the worker first. */
    static void open(Context context, LocketBoothFrame frame) {
        close();
        int request = ++opening;
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        WORKER.execute(() -> {
            Bitmap art = null;
            try {
                art = frame.render(PHOTO_SIDE);
            } catch (RuntimeException | OutOfMemoryError e) {
                LocketPatchesLogger.warn("Booth", "Frame " + frame.id + " not drawn: " + e);
            }
            Bitmap drawn = art;
            MAIN.post(() -> {
                if (request == opening && drawn != null && isAvailable()) {
                    start(app, frame, drawn);
                }
            });
        });
    }

    private static void start(Context context, LocketBoothFrame frame, Bitmap art) {
        LocketDualCamEngine.setArmed(false);
        LocketHalfFrameEngine.setArmed(false);
        LocketBurstPhotoboothEngine.setArmed(false);
        LocketFilterStrip.close();
        session = new Session(frame, art);
        on = true;
        LocketPatchesSettings.setExtraString(context, PREF_FRAME, frame.id);
        LocketBridgeDispatcher.pushTimerConfigFromSettings();
        int count = frame.cells.size();
        int seconds = countdownSeconds();
        if (count > 1 && seconds > 0) {
            LocketGridDrawable.showTransientHud(LocketI18n.tr("Bấm chụp 1 lần, máy tự chụp đủ " + count + " ô",
                    "Press once, all " + count + " photos follow"));
        } else if (count > 1) {
            LocketGridDrawable.showTransientHud(LocketI18n.tr("Bấm chụp từng ô, đủ " + count + " ô là xong",
                    "Press for each of the " + count + " photos"));
        } else {
            LocketGridDrawable.refreshAll();
        }
        LocketPatchesLogger.info("Booth", "Frame on: " + frame.id + ", " + count + " cells, countdown " + seconds + " s");
        renewLive();
    }

    static void close() {
        opening++;
        Session s = session;
        session = null;
        boolean was = on;
        on = false;
        delivering = false;
        MAIN.removeCallbacks(LIVE);
        MAIN.removeCallbacks(COUNT);
        MAIN.removeCallbacks(DELIVER);
        endTouch();
        if (was && s != null) {
            LocketBridgeDispatcher.pushTimerConfigFromSettings();
            LocketGridDrawable.refreshAll();
            LocketPatchesLogger.info("Booth", "Frame off: " + s.frame.id);
        }
    }

    static int countdownSeconds() {
        return Math.max(0, Math.min(10, LocketPatchesSettings.getOptionInt(LocketPatchOption.BOOTH_TIMER_SEC)));
    }

    /** The app leaves the screen: nobody sees the countdown any more. */
    static void onPaused() {
        stopCounting();
    }

    /** JavaScript switched between photo and video, or a held shutter started a video. Any thread. */
    static void onCameraModeChanged() {
        MAIN.post(LocketBooth::close);
    }

    // ---------------------------------------------------------------------------------------------- shutter

    /** Locket's shutter, a volume key or a remote was pressed. Any thread. */
    static void onShutterPressed(boolean inVideoMode) {
        MAIN.post(() -> pressShutter(inVideoMode));
    }

    private static void pressShutter(boolean inVideoMode) {
        Session s = session;
        if (s == null || delivering || s.shooting) {
            return;
        }
        if (inVideoMode) {
            LocketGridDrawable.showTransientHud(LocketI18n.tr("Chuyển sang chế độ ảnh để chụp khung",
                    "Switch to photo mode for the frame"));
            return;
        }
        if (s.counting) {
            stopCounting();
            LocketGridDrawable.showTransientHud(LocketI18n.tr("Đã dừng. Bấm chụp để tiếp tục", "Stopped. Press to go on"));
            return;
        }
        if (s.nextCell() < 0) {
            MAIN.removeCallbacks(DELIVER);
            deliver();
            return;
        }
        s.countdown = countdownSeconds();
        if (s.countdown > 0) {
            startCounting(s);
        } else {
            shoot(s);
        }
    }

    private static void startCounting(Session s) {
        s.counting = true;
        s.secondsLeft = s.countdown;
        s.secondStartMs = SystemClock.uptimeMillis();
        MAIN.removeCallbacks(COUNT);
        MAIN.postDelayed(COUNT, 1000L);
        tick();
        redraw();
    }

    private static void onSecond() {
        Session s = session;
        if (s == null || !s.counting) {
            return;
        }
        s.secondsLeft--;
        s.secondStartMs = SystemClock.uptimeMillis();
        if (s.secondsLeft > 0) {
            MAIN.postDelayed(COUNT, 1000L);
            tick();
            redraw();
        } else {
            s.counting = false;
            shoot(s);
        }
    }

    private static void stopCounting() {
        MAIN.removeCallbacks(COUNT);
        Session s = session;
        if (s != null && s.counting) {
            s.counting = false;
            redraw();
        }
    }

    private static void tick() {
        View preview = LocketGridDrawable.frontViewfinder();
        if (preview != null) {
            LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    private static void shoot(Session s) {
        View preview = LocketGridDrawable.frontViewfinder();
        int index = s.nextCell();
        if (preview == null || index < 0) {
            redraw();
            return;
        }
        s.shooting = true;
        LocketShutterHaptic.onShutterPressed();
        LocketMechanicalShutter.onShutterPressed();
        int side = s.frame.cells.size() == 1 ? PHOTO_SIDE : SHOT_SIDE;
        boolean flip = LocketPhotoProcessor.needsUnmirrorCompensation();
        long startMs = SystemClock.uptimeMillis();
        Runnable timeout = () -> onShot(s, index, null, flip, startMs);
        MAIN.postDelayed(timeout, SHOT_TIMEOUT_MS);
        LocketScenePicture.copy(preview, side, MAX_COPY_SIDE, new LocketScenePicture.Copy(), copy -> {
            MAIN.removeCallbacks(timeout);
            Bitmap picture = null;
            if (copy != null) {
                picture = LocketScenePicture.cutOut(copy.bitmap, copy.toPicture, side);
                copy.bitmap.recycle();
            }
            onShot(s, index, picture, flip, startMs);
        });
    }

    private static void onShot(Session s, int index, Bitmap picture, boolean flip, long startMs) {
        if (session != s || !s.shooting) {
            return;
        }
        s.shooting = false;
        if (picture == null) {
            LocketGridDrawable.showTransientHud(LocketI18n.tr("Chưa lấy được hình. Bấm chụp lại nhé",
                    "No camera image yet. Press again"));
            LocketPatchesLogger.warn("Booth", "No camera image for cell " + (index + 1));
            return;
        }
        s.photos[index] = picture;
        s.looks[index] = LocketPhotoProcessor.liveColorFilter(LocketPhotoProcessor.getActiveFilterPreset());
        s.flashMs = SystemClock.uptimeMillis();
        s.flashCell = index;
        LocketPatchesLogger.info("Booth", "Cell " + (index + 1) + "/" + s.photos.length + " taken, "
                + picture.getWidth() + " px in " + (s.flashMs - startMs) + " ms");
        WORKER.execute(() -> finishPhoto(s, index, picture, flip));
        if (s.nextCell() < 0) {
            MAIN.postDelayed(DELIVER, SHOW_FINISHED_MS);
        } else if (s.countdown > 0) {
            startCounting(s);
        }
        redraw();
        renewLive();
    }

    /** Filter, film effects and mirroring, as for any other photo. Worker. */
    private static void finishPhoto(Session s, int index, Bitmap picture, boolean flip) {
        Bitmap photo = picture;
        try {
            // On a copy: the cell still shows the picture itself and is compared with it below.
            Bitmap skin = LocketSkinSmooth.isOn()
                    ? LocketSkinSmooth.apply(picture.copy(Bitmap.Config.ARGB_8888, true), true, "photobooth photo")
                    : picture;
            photo = LocketPhotoProcessor.gradeBoothPhoto(skin != null ? skin : picture);
            if (flip) {
                photo = LocketPhotoProcessor.flipHorizontal(photo);
            }
            if (s.photos.length == 1) {
                photo = LocketPhotoSharpen.apply(photo.copy(Bitmap.Config.ARGB_8888, true), true, "photobooth photo");
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            LocketPatchesLogger.warn("Booth", "Cell " + (index + 1) + " without effects: " + e);
        }
        Bitmap done = photo;
        s.finished[index] = done;
        MAIN.post(() -> {
            // Unless the cell was emptied again in the meantime.
            if (s.photos[index] == picture) {
                s.photos[index] = done;
                s.looks[index] = null;
                redraw();
            }
        });
    }

    // ------------------------------------------------------------------------------------------- finished

    private static void deliver() {
        Session s = session;
        if (s == null || delivering || s.nextCell() >= 0) {
            return;
        }
        delivering = true;
        // The photos are finished by then, because the worker does one thing after the other.
        WORKER.execute(() -> {
            long startMs = SystemClock.uptimeMillis();
            Bitmap picture = null;
            try {
                picture = s.frame.compose(s.finished, s.art, PHOTO_SIDE);
            } catch (RuntimeException | OutOfMemoryError e) {
                LocketPatchesLogger.warn("Booth", "Picture not put together: " + e);
            }
            Bitmap made = picture;
            LocketPatchesLogger.info("Booth", "Picture put together in " + (SystemClock.uptimeMillis() - startMs) + " ms");
            MAIN.post(() -> openReview(s, made));
        });
    }

    private static void openReview(Session s, Bitmap picture) {
        if (session != s || !delivering) {
            return;
        }
        boolean sent = false;
        if (picture != null && LocketGridDrawable.frontViewfinder() != null) {
            LocketTextStatusRenderer.stageNextCameraReview(picture);
            picture.recycle();
            sent = LocketJsChannel.emit("timer", "fire", 0.0d);
        }
        if (!sent) {
            reviewFailed(s);
            return;
        }
        MAIN.postDelayed(() -> {
            if (session == s && delivering) {
                reviewFailed(s);
            }
        }, REVIEW_TIMEOUT_MS);
    }

    private static void reviewFailed(Session s) {
        delivering = false;
        LocketTextStatusRenderer.clearStagedNextReview();
        LocketGridDrawable.showTransientHud(LocketI18n.tr("Chưa mở được màn gửi. Bấm chụp để thử lại",
                "The review did not open. Press to try again"));
        LocketPatchesLogger.warn("Booth", "Review did not take the picture of " + s.frame.id);
    }

    /** Locket's review got the picture: the frame is ready for the next round. Any thread. */
    static void onReviewGotPicture() {
        if (!delivering) {
            return;
        }
        MAIN.postDelayed(() -> {
            Session s = session;
            if (s == null || !delivering) {
                return;
            }
            delivering = false;
            for (int i = 0; i < s.photos.length; i++) {
                s.photos[i] = null;
                s.looks[i] = null;
            }
            redraw();
            renewLive();
        }, 500L);
    }

    // --------------------------------------------------------------------------------------- live picture

    private static void renewLive() {
        MAIN.removeCallbacks(LIVE);
        Session s = session;
        if (s == null || s.copying) {
            return;
        }
        int index = s.nextCell();
        if (index < 0 || s.frame.cells.get(index).isFullBleed()) {
            // Nothing to copy: all cells are full, or the viewfinder itself can be seen.
            return;
        }
        View preview = LocketGridDrawable.frontViewfinder();
        if (preview == null || !isOn()) {
            MAIN.postDelayed(LIVE, COVERED_POLL_MS);
            return;
        }
        LocketBoothFrame.Cell cell = s.frame.cells.get(index);
        int side = Math.max(1, Math.min(MAX_LIVE_SIDE,
                Math.round(Math.max(cell.width(), cell.height()) * preview.getWidth())));
        long startMs = SystemClock.uptimeMillis();
        s.copying = true;
        LocketScenePicture.copy(preview, side, MAX_COPY_SIDE, s.spare, copy -> {
            if (!s.copying) {
                return;
            }
            s.copying = false;
            if (session != s) {
                return;
            }
            if (copy != null) {
                // The picture on the screen is never written to; the two change places.
                LocketScenePicture.Copy shown = s.live;
                s.live = copy;
                s.liveSide = side;
                s.spare = shown != null ? shown : new LocketScenePicture.Copy();
                redraw();
            }
            long tookMs = SystemClock.uptimeMillis() - startMs;
            MAIN.removeCallbacks(LIVE);
            MAIN.postDelayed(LIVE, copy == null ? COVERED_POLL_MS : pauseAfter(tookMs));
        });
    }

    /** Leaves the main thread at least as much time as a copy takes. */
    static long pauseAfter(long tookMs) {
        return Math.max(tookMs, LIVE_INTERVAL_MS - tookMs);
    }

    private static void redraw() {
        LocketGridDrawable.invalidateHorizonOnly();
    }

    // -------------------------------------------------------------------------------------------- drawing

    /** Draws the frame with its cells over the viewfinder, below the buttons. */
    static void drawFrame(Canvas canvas, float side, float density) {
        Session s = session;
        if (s == null || !isOn()) {
            return;
        }
        List<LocketBoothFrame.Cell> cells = s.frame.cells;
        int next = s.nextCell();
        boolean seeThrough = next >= 0 && cells.get(next).isFullBleed();
        if (!seeThrough) {
            canvas.drawColor(COLOR_BEHIND);
        }
        for (int i = 0; i < cells.size(); i++) {
            LocketBoothFrame.Cell cell = cells.get(i);
            if (s.photos[i] != null) {
                PHOTO.setColorFilter(s.looks[i]);
                LocketBoothFrame.drawPhoto(canvas, cell, side, s.photos[i], PHOTO);
                PHOTO.setColorFilter(null);
            } else if (!cell.isFullBleed()) {
                canvas.save();
                LocketBoothFrame.enterCell(canvas, cell, side);
                canvas.drawColor(COLOR_EMPTY);
                if (i == next && s.live != null && s.live.bitmap != null) {
                    float photoSide = Math.max(cell.width(), cell.height()) * side + 2f;
                    canvas.translate((cell.left + cell.right) * 0.5f * side - photoSide * 0.5f,
                            (cell.top + cell.bottom) * 0.5f * side - photoSide * 0.5f);
                    canvas.scale(photoSide / s.liveSide, photoSide / s.liveSide);
                    PHOTO.setColorFilter(LocketPhotoProcessor.liveColorFilter(
                            LocketPhotoProcessor.getActiveFilterPreset()));
                    canvas.drawBitmap(s.live.bitmap, s.live.toPicture, PHOTO);
                    PHOTO.setColorFilter(null);
                } else {
                    drawNumber(canvas, String.valueOf(i + 1), (cell.left + cell.right) * 0.5f * side,
                            (cell.top + cell.bottom) * 0.5f * side, 26f * density, 0x59FFFFFF);
                }
                canvas.restore();
            }
        }
        BOX.set(0f, 0f, side, side);
        canvas.drawBitmap(s.art, null, BOX, PHOTO);

        boolean moving = drawFlash(canvas, s, side);
        if (next >= 0) {
            LocketBoothFrame.Cell cell = cells.get(next);
            if (cells.size() > 1) {
                Path edge = LocketBoothFrame.path(cell, side, 0f);
                LINE.setStyle(Paint.Style.STROKE);
                LINE.setStrokeWidth(2.5f * density);
                LINE.setColor(LocketAccentColorEngine.getActiveAccentArgb());
                canvas.drawPath(edge, LINE);
            }
            if (s.counting) {
                drawCountdown(canvas, s, (cell.left + cell.right) * 0.5f * side,
                        (cell.top + cell.bottom) * 0.5f * side, density);
                moving = true;
            }
        }
        if (moving) {
            redraw();
        }
    }

    private static boolean drawFlash(Canvas canvas, Session s, float side) {
        long elapsed = SystemClock.uptimeMillis() - s.flashMs;
        if (s.flashCell < 0 || elapsed >= FLASH_MS) {
            s.flashCell = -1;
            return false;
        }
        FILL.setColor((Math.round(220f * (1f - elapsed / (float) FLASH_MS)) << 24) | 0x00FFFFFF);
        canvas.drawPath(LocketBoothFrame.path(s.frame.cells.get(s.flashCell), side, 0f), FILL);
        return true;
    }

    private static void drawCountdown(Canvas canvas, Session s, float x, float y, float density) {
        float part = Math.min(1f, (SystemClock.uptimeMillis() - s.secondStartMs) / 1000f);
        float radius = 30f * density;
        FILL.setColor(0x80000000);
        canvas.drawCircle(x, y, radius, FILL);
        LINE.setStyle(Paint.Style.STROKE);
        LINE.setStrokeWidth(3.5f * density);
        LINE.setColor(LocketAccentColorEngine.getActiveAccentArgb());
        BOX.set(x - radius, y - radius, x + radius, y + radius);
        canvas.drawArc(BOX, -90f, 360f * (1f - part), false, LINE);
        drawNumber(canvas, String.valueOf(s.secondsLeft), x, y, 34f * density, 0xFFFFFFFF);
    }

    private static void drawNumber(Canvas canvas, String value, float x, float y, float size, int color) {
        TEXT.setTypeface(Typeface.DEFAULT_BOLD);
        TEXT.setTextAlign(Paint.Align.CENTER);
        TEXT.setTextSize(size);
        TEXT.setColor(color);
        canvas.drawText(value, x, y - (TEXT.ascent() + TEXT.descent()) * 0.5f, TEXT);
    }

    /** Draws something that belongs to a spot of the whole viewfinder where the live cell shows that spot. */
    static void toLiveCell(Canvas canvas, float side) {
        Session s = session;
        int next = s != null ? s.nextCell() : -1;
        if (next < 0 || s.frame.cells.get(next).isFullBleed()) {
            return;
        }
        LocketBoothFrame.Cell cell = s.frame.cells.get(next);
        float share = Math.max(cell.width(), cell.height());
        Matrix matrix = new Matrix();
        matrix.setTranslate(-side * 0.5f, -side * 0.5f);
        matrix.postScale(share, share);
        matrix.postRotate(cell.angle);
        matrix.postTranslate((cell.left + cell.right) * 0.5f * side, (cell.top + cell.bottom) * 0.5f * side);
        canvas.concat(matrix);
    }

    // -------------------------------------------------------------------------------------------- buttons

    static boolean isButtonVisible() {
        return isAvailable() && LocketPatchesSettings.isViewfinderIconsVisible()
                && (on || LocketPatchesSettings.getOptionBoolean(LocketPatchOption.BOOTH_QUICK_BUTTON));
    }

    /** Left, top, right and bottom of the button in the lower left corner, opposite the filter button. */
    static float[] buttonRect(float height, float density) {
        float size = LocketGridDrawable.BTN_SIZE_DP * density;
        float left = LocketGridDrawable.DRAWER_RIGHT_DP * density;
        float bottom = height - LocketGridDrawable.DRAWER_BOTTOM_DP * density;
        return new float[]{left, bottom - size, left + size, bottom};
    }

    static float[] closeRect(float height, float density) {
        float[] r = buttonRect(height, density);
        float shift = r[2] - r[0] + CLOSE_GAP_DP * density;
        return new float[]{r[0] + shift, r[1], r[2] + shift, r[3]};
    }

    static void drawButtons(Canvas canvas, float height, float density) {
        if (!isButtonVisible()) {
            return;
        }
        boolean active = isOn();
        int accent = LocketAccentColorEngine.getActiveAccentArgb();
        float[] r = buttonRect(height, density);
        drawButton(canvas, r, density, active, pressed == BUTTON, accent);
        float cx = (r[0] + r[2]) * 0.5f;
        float cy = (r[1] + r[3]) * 0.5f;
        LINE.setStyle(Paint.Style.STROKE);
        LINE.setStrokeCap(Paint.Cap.ROUND);
        LINE.setStrokeWidth(1.5f * density);
        LINE.setColor(active ? accent : 0xE0FFFFFF);
        float cell = 5.6f * density;
        float gap = 1.3f * density;
        for (int i = 0; i < 4; i++) {
            float left = cx + (i % 2 == 0 ? -gap - cell : gap);
            float top = cy + (i < 2 ? -gap - cell : gap);
            canvas.drawRoundRect(left, top, left + cell, top + cell, 1.5f * density, 1.5f * density, LINE);
        }
        if (active) {
            float[] c = closeRect(height, density);
            drawButton(canvas, c, density, false, pressed == CLOSE, accent);
            float x = (c[0] + c[2]) * 0.5f;
            float y = (c[1] + c[3]) * 0.5f;
            float arm = 4.6f * density;
            LINE.setStrokeWidth(1.9f * density);
            LINE.setColor(0xF2FFFFFF);
            canvas.drawLine(x - arm, y - arm, x + arm, y + arm, LINE);
            canvas.drawLine(x + arm, y - arm, x - arm, y + arm, LINE);
        }
        LINE.setStrokeCap(Paint.Cap.BUTT);
    }

    private static void drawButton(Canvas canvas, float[] r, float density, boolean active, boolean down, int accent) {
        float cx = (r[0] + r[2]) * 0.5f;
        float cy = (r[1] + r[3]) * 0.5f;
        float radius = (r[2] - r[0]) * 0.5f * (down ? 0.9f : 1f);
        FILL.setColor(COLOR_BUTTON);
        canvas.drawCircle(cx, cy, radius, FILL);
        LINE.setStyle(Paint.Style.STROKE);
        LINE.setStrokeWidth(density);
        LINE.setColor(active ? accent : 0x40FFFFFF);
        canvas.drawCircle(cx, cy, radius - density * 0.5f, LINE);
    }

    // ---------------------------------------------------------------------------------------------- touch

    /**
     * The buttons, and with a frame on also the viewfinder: a tap on a cell that is done empties it, a tap on the
     * live cell focuses there, and two fingers still zoom. Returns {@code true} when Locket must not see the event.
     */
    static boolean dispatchTouch(Activity activity, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            endTouch();
            if (!isButtonVisible() && !isOn()) {
                return false;
            }
            pressed = targetAt(event.getRawX(), event.getRawY());
            if (pressed == NOTHING) {
                return false;
            }
            down = MotionEvent.obtain(event);
            moved = false;
            if (pressed == BUTTON && isOn()) {
                MAIN.postDelayed(HELD, HOLD_MS);
            }
            redraw();
            return true;
        }
        if (pressed == USED_UP) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                endTouch();
            }
            return true;
        }
        if (pressed == NOTHING || down == null) {
            return false;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN && pressed == VIEWFINDER) {
            // Locket zooms with two fingers. It has not seen the first one yet.
            activity.getWindow().superDispatchTouchEvent(down);
            endTouch();
            return false;
        }
        float slop = TAP_SLOP_DP * activity.getResources().getDisplayMetrics().density;
        if (Math.abs(event.getRawX() - down.getRawX()) > slop || Math.abs(event.getRawY() - down.getRawY()) > slop) {
            moved = true;
            MAIN.removeCallbacks(HELD);
        }
        if (action == MotionEvent.ACTION_UP) {
            int target = pressed;
            boolean tap = !moved;
            endTouch();
            redraw();
            if (tap) {
                onTap(activity, target, event.getRawX(), event.getRawY());
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            endTouch();
            redraw();
        }
        return true;
    }

    private static void endTouch() {
        MAIN.removeCallbacks(HELD);
        pressed = NOTHING;
        if (down != null) {
            down.recycle();
            down = null;
        }
    }

    private static void onHeld() {
        View preview = LocketGridDrawable.frontViewfinder();
        if (pressed != BUTTON || preview == null) {
            return;
        }
        LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.LONG_PRESS);
        close();
        pressed = USED_UP;
    }

    private static int targetAt(float rawX, float rawY) {
        View preview = LocketGridDrawable.frontViewfinder();
        if (preview == null) {
            return NOTHING;
        }
        int[] at = new int[2];
        preview.getLocationOnScreen(at);
        float density = preview.getResources().getDisplayMetrics().density;
        float x = rawX - at[0];
        float y = rawY - at[1];
        if (isButtonVisible() && !LocketGridDrawable.isCoveredByHigherSibling(preview, rawX, rawY)) {
            if (isOn() && isOnButton(closeRect(preview.getHeight(), density), x, y, density)) {
                return CLOSE;
            }
            if (isOnButton(buttonRect(preview.getHeight(), density), x, y, density)) {
                return BUTTON;
            }
        }
        return isOn() && LocketGridDrawable.viewfinderAt(rawX, rawY) == preview ? VIEWFINDER : NOTHING;
    }

    /** The two buttons are close together, so only their own half of the gap counts sideways. */
    static boolean isOnButton(float[] r, float x, float y, float density) {
        float side = CLOSE_GAP_DP * 0.5f * density;
        float up = 8f * density;
        return x >= r[0] - side && x <= r[2] + side && y >= r[1] - up && y <= r[3] + up;
    }

    private static void onTap(Activity activity, int target, float rawX, float rawY) {
        View preview = LocketGridDrawable.frontViewfinder();
        if (preview == null) {
            return;
        }
        if (target == BUTTON) {
            LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.KEYBOARD_TAP);
            stopCounting();
            if (LocketTheme.isActivityAlive(activity)) {
                new LocketBoothSheet(activity).show();
            }
        } else if (target == CLOSE) {
            LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.KEYBOARD_TAP);
            close();
        } else if (target == VIEWFINDER) {
            tapFrame(activity, preview, rawX, rawY);
        }
    }

    private static void tapFrame(Activity activity, View preview, float rawX, float rawY) {
        Session s = session;
        if (s == null || delivering || s.shooting) {
            return;
        }
        int[] at = new int[2];
        preview.getLocationOnScreen(at);
        float x = (rawX - at[0]) / preview.getWidth();
        float y = (rawY - at[1]) / preview.getHeight();
        int index = cellAt(s.frame.cells, x, y);
        if (index >= 0 && s.photos[index] != null) {
            MAIN.removeCallbacks(DELIVER);
            stopCounting();
            s.photos[index] = null;
            s.looks[index] = null;
            LocketGridDrawable.performSafeHaptic(preview, HapticFeedbackConstants.KEYBOARD_TAP);
            LocketGridDrawable.showTransientHud(LocketI18n.tr("Chụp lại ô " + (index + 1), "Retake photo " + (index + 1)));
            renewLive();
            return;
        }
        if (index >= 0 && index == s.nextCell()) {
            float[] p = s.frame.cells.get(index).toViewfinder(x, y);
            preview.getLocationInWindow(at);
            LocketViewfinderGestures.tapForLocket(activity,
                    at[0] + p[0] * preview.getWidth(), at[1] + p[1] * preview.getHeight());
        }
    }

    // ------------------------------------------------------------------------------------- plain functions

    /** The first cell without a photo, or -1. */
    static int nextEmpty(Object[] photos) {
        for (int i = 0; i < photos.length; i++) {
            if (photos[i] == null) {
                return i;
            }
        }
        return -1;
    }

    /** The cell whose bounds contain the point, or -1. */
    static int cellAt(List<LocketBoothFrame.Cell> cells, float x, float y) {
        for (int i = 0; i < cells.size(); i++) {
            if (cells.get(i).contains(x, y)) {
                return i;
            }
        }
        return -1;
    }
}
