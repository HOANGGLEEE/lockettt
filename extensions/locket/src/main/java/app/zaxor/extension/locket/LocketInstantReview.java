// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketInstantReview.java
// Java / Android API 26+ / Shows the viewfinder picture at once and replaces it with a sharp sensor photo

package app.zaxor.extension.locket;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.TransitionDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.ImageView;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Locket's JavaScript takes its fast viewfinder grab; at the same moment this class asks VisionCamera for a
 * real sensor photo. When that photo shows the same picture it fades in on the review screen and replaces
 * the grab's file, which Locket only reads when the user sends or saves. On any failure the grab simply stays.
 *
 * <p>With the LED or the screen flash on, or a multi-shot mode armed, the grab's save waits for the sensor
 * photo instead, so the light stays on and every shot of a composition is sharp. The same happens while the
 * flash button is on for the back camera: JavaScript then leaves the flash to the sensor photo.
 */
public final class LocketInstantReview {

    /** The camera hold, a waiting save and a waiting Send all end this long after the shutter press. */
    static final long DEADLINE_MS = 2_500L;
    /** A photo with the flash may wait for the LED and the exposure first. */
    static final long FLASH_DEADLINE_MS = 4_000L;

    static final int GRID = 20;
    /** Both pictures are compared at this side: small enough to hide viewfinder noise, large enough to show blur. */
    static final int COMPARE_SIDE = GRID * 18;
    private static final int RECENT_SHOTS = 4;
    /** Luminance variance (0-255 scale) below which a picture counts as flat, so sensor noise is not compared. */
    private static final float FLATNESS = 18f;
    static final float MIN_MATCH = 0.55f;
    private static final float STRONG_MATCH = 0.85f;
    private static final float MATCH_MARGIN = 0.25f;
    /** Below this share of the grab's edge strength the lens was still focusing when the photo was taken. */
    static final float MIN_SHARPNESS = 0.25f;
    /** Below this share the sensor photo looks softer than what the viewfinder showed (shake, focus, noise filter). */
    static final float KEEP_SHARPER_SHARPNESS = 0.9f;

    private static final int FADE_MS = 150;
    private static final long REVIEW_RETRY_MS = 100L;
    private static final int REVIEW_RETRIES = 10;
    private static final long FILE_POLL_MS = 20L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "zaxor-instant-review");
        thread.setDaemon(true);
        return thread;
    });

    /** Set once JavaScript was told to take grabs, which it keeps doing until the app restarts. */
    private static volatile boolean routeActive;
    /** Set once JavaScript was told to take grabs also for photos with the flash, until the app restarts. */
    private static volatile boolean flashRouteActive;
    /** The back camera is chosen and its flash button is on. */
    private static volatile boolean rearFlashOn;
    private static volatile WeakReference<Object> photoOutput = new WeakReference<>(null);
    private static volatile WeakReference<Object> openLifecycle = new WeakReference<>(null);
    /** The lifecycle JavaScript wanted to stop while a sensor photo was being taken. */
    private static volatile WeakReference<Object> heldLifecycle = new WeakReference<>(null);
    /** The shot whose sensor photo is not saved yet; the camera stays open for it. */
    private static volatile Shot capturing;
    /** The newest shot; only this one may still change the review screen. */
    private static volatile Shot last;
    /** When JavaScript last asked for a picture of the viewfinder, which is Locket's shutter press. */
    private static volatile long lastSnapshotMs = -1L;
    /** Shots whose file Locket knows, newest last, because an earlier one may still be on its way out. */
    private static final ArrayDeque<Shot> RECENT = new ArrayDeque<>();

    private LocketInstantReview() {
    }

    /** One shutter press. The fields below a latch are written before it opens and read after it. */
    static final class Shot {
        final long pressMs = SystemClock.uptimeMillis();
        final boolean waitForSensor;
        final boolean unmirror;
        final boolean flash;
        final long deadlineMs;
        /** Quarter turns the phone is held away from portrait (VisionCamera's UP, RIGHT, DOWN, LEFT). */
        int hold;

        /** Opens once the grab is about to be saved ({@code file}, {@code key}, {@code grab*}) or never will be. */
        final CountDownLatch bound = new CountDownLatch(1);
        volatile File file;
        volatile String key = "";
        Look grabLook;
        int grabSide;

        /** Opens once the sensor photo was used or given up: the fields below are set. */
        final CountDownLatch done = new CountDownLatch(1);
        Bitmap sensorSquare;
        boolean saveGaveUp;
        boolean sharp;
        long finishedMs;

        private boolean captureEnded;
        private long jpegMs;
        private boolean refocused;
        private Match match;
        private float sharpness;
        private volatile long shownMs;

        Shot(boolean waitForSensor, boolean unmirror, boolean flash) {
            // The grab was taken before the flash and would be dark.
            this.waitForSensor = waitForSensor || flash;
            this.unmirror = unmirror;
            this.flash = flash;
            this.deadlineMs = flash ? FLASH_DEADLINE_MS : DEADLINE_MS;
        }

        long sincePress(long uptimeMs) {
            return uptimeMs - pressMs;
        }

        long remainingMs() {
            return Math.max(0L, deadlineMs - sincePress(SystemClock.uptimeMillis()));
        }
    }

    // ------------------------------------------------------------------------------------------- route

    /**
     * Called while the constants for JavaScript are collected. Returns {@code true} when JavaScript must take
     * the viewfinder grab although the user did not choose "Faster camera shutter".
     */
    static boolean publishRoute() {
        boolean active = LocketPatchesSettings.isApplied(LocketPatchFeature.FAST_CAMERA)
                && !LocketPatchesSettings.isActive(LocketPatchFeature.FAST_CAMERA)
                && LocketPatchesSettings.isCameraFallbackJpegQualityOverridden()
                && LocketPatchesSettings.getOptionBoolean(LocketPatchOption.CAMERA_INSTANT_REVIEW);
        if (active) {
            routeActive = true;
        }
        return active;
    }

    /**
     * Called for {@link LocketPatchOption#REAR_FLASH_FAST} while the constants for JavaScript are collected.
     * Returns {@code true} when JavaScript must take the grab also for a photo with the flash. That is only safe
     * while a sensor photo follows the grab and Locket reports its flash button.
     */
    static boolean publishFlashRoute(boolean wanted) {
        boolean active = wanted && publishRoute()
                && LocketPatchesSettings.isApplied(LocketPatchFeature.SELFIE_SCREEN_FLASH);
        if (active) {
            flashRouteActive = true;
        }
        return active;
    }

    /** Reported by JavaScript when the flash button or the camera changes; arrives on any thread. */
    static void onRearFlashButton(boolean on) {
        rearFlashOn = on;
    }

    // ------------------------------------------------------------------------------------------- hooks

    /** Hooked where VisionCamera's photo output receives its CameraX {@code ImageCapture}. */
    public static void onPhotoOutputAttached(Object output) {
        photoOutput = new WeakReference<>(output);
    }

    /** Hooked at the start of VisionCamera's {@code PreviewView.takeSnapshot()} (JavaScript thread). */
    public static void onSnapshotRequested() {
        // Locket takes its photo as a picture of the viewfinder, so this is the moment of the press.
        lastSnapshotMs = SystemClock.uptimeMillis();
        // A finished photobooth picture was already felt and heard when its last photo was taken.
        if (!LocketBooth.isDelivering()) {
            LocketShutterHaptic.onShutterPressed();
            LocketMechanicalShutter.onShutterPressed();
        }
        try {
            if (routeActive && !LocketPatchesSettings.isActive(LocketPatchFeature.FAST_CAMERA)) {
                beginShot();
            }
        } catch (Throwable t) {
            LocketPatchesLogger.warn("InstantReview", "Kept viewfinder picture: " + describe(t));
        }
    }

    private static void beginShot() {
        // JavaScript left out the flash for this grab exactly when both are true.
        boolean flash = flashRouteActive && rearFlashOn;
        forgetUnsaved(last);
        Object output = photoOutput.get();
        String skip = LocketTextStatusRenderer.hasStagedNextReview() ? "a text card comes next"
                : output == null ? "no photo output"
                : capturing != null ? "the previous photo is still being taken" : null;
        if (skip != null) {
            last = null;
            LocketPatchesLogger.info("InstantReview", "Kept viewfinder picture: " + skip);
            return;
        }
        boolean waitForSensor = LocketShutterBoost.isLedOn()
                || LocketScreenFlash.isFlashOn()
                || LocketPhotoProcessor.isMultiShotArmed();
        Shot shot = new Shot(waitForSensor, LocketPhotoProcessor.needsUnmirrorCompensation(), flash);
        last = shot;
        capturing = shot;
        MAIN.postDelayed(() -> captureEnded(shot, null, "timed out"), shot.deadlineMs);
        try {
            startStill(output, shot);
        } catch (Throwable t) {
            captureEnded(shot, null, describe(t));
        }
    }

    /**
     * Hooked where VisionCamera decides whether its camera should run while the app is in front (main thread).
     * JavaScript closes the camera as soon as the review screen opens, which would cancel the sensor photo.
     */
    public static boolean keepCameraOpen(Object lifecycle, boolean wanted) {
        if (wanted) {
            if (openLifecycle.get() != lifecycle) {
                openLifecycle = new WeakReference<>(lifecycle);
            }
            return true;
        }
        if (capturing == null || openLifecycle.get() != lifecycle) {
            return false;
        }
        heldLifecycle = openLifecycle;
        return true;
    }

    /** {@code true} when a picture being saved now belongs to a shutter press (also without instant review). */
    static boolean snapshotJustRequested() {
        long at = lastSnapshotMs;
        return at >= 0L && SystemClock.uptimeMillis() - at < DEADLINE_MS;
    }

    /** {@code true} from the shutter press until the sensor photo is saved or given up. */
    static boolean isTakingPhoto() {
        return capturing != null;
    }

    /** {@code true} while a picture the user already sees waits for its sensor photo, so that must be quick. */
    static boolean isStillUrgent() {
        Shot shot = capturing;
        return shot != null && !shot.waitForSensor;
    }

    // ------------------------------------------------------------------------------------- sensor photo

    /**
     * Calls VisionCamera's own {@code capturePhotoToFile}: no shutter sound, current quality, size and capture
     * priority, and the flash only for a shot that asked for it. It returns at once with a Promise that also
     * reports "camera was closed".
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void startStill(Object output, Shot shot) throws ReflectiveOperationException {
        Class<?> settingsClass = Class.forName("com.margelo.nitro.camera.CapturePhotoSettings");
        Class<?> callbacksClass = Class.forName("com.margelo.nitro.camera.CapturePhotoCallbacks");
        Object settings = null;
        for (Constructor<?> constructor : settingsClass.getConstructors()) {
            Class<?>[] types = constructor.getParameterTypes();
            if (types.length == 8 && types[0].isEnum() && types[1] == Boolean.class) {
                // (flashMode, enableShutterSound, ...): a missing sound value would mean "play it".
                Object flashMode = shot.flash ? Enum.valueOf((Class<Enum>) types[0], "ON") : null;
                settings = constructor.newInstance(flashMode, Boolean.FALSE, null, null, null, null, null, null);
            }
        }
        Object callbacks = null;
        for (Constructor<?> constructor : callbacksClass.getConstructors()) {
            if (constructor.getParameterCount() == 4) {
                callbacks = constructor.newInstance(null, null, null, null);
                break;
            }
        }
        if (settings == null || callbacks == null) {
            throw new NoSuchMethodException("VisionCamera capture settings changed");
        }
        Class<?> outputClass = Class.forName("com.margelo.nitro.camera.HybridCameraPhotoOutputSpec");
        shot.hold = ((Enum<?>) outputClass.getMethod("getOutputOrientation").invoke(output)).ordinal();
        Object promise = outputClass.getMethod("capturePhotoToFile", settingsClass, callbacksClass)
                .invoke(output, settings, callbacks);
        Class<?> listenerType = Class.forName("kotlin.jvm.functions.Function1");
        Class<?> promiseClass = Class.forName("com.margelo.nitro.core.Promise");
        Object onSaved = listener(listenerType, photo -> captureEnded(shot, filePath(photo), null));
        Object onFailed = listener(listenerType, error -> captureEnded(shot, null, describe(error)));
        promiseClass.getMethod("then", listenerType).invoke(promise, onSaved);
        promiseClass.getMethod("catch", listenerType).invoke(promise, onFailed);
    }

    private static Object listener(Class<?> type, Consumer<Object> action) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "invoke":
                    action.accept(args[0]);
                    return null;
                case "equals":
                    return proxy == args[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                default:
                    return "LocketInstantReview listener";
            }
        });
    }

    private static String filePath(Object photoFile) {
        try {
            return (String) photoFile.getClass().getMethod("getFilePath").invoke(photoFile);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** First caller wins: photo saved, capture failed, or deadline. Releases the camera in every case. */
    private static void captureEnded(Shot shot, String jpegPath, String failure) {
        synchronized (shot) {
            if (shot.captureEnded) {
                deleteFile(jpegPath);
                return;
            }
            shot.captureEnded = true;
        }
        shot.jpegMs = shot.sincePress(SystemClock.uptimeMillis());
        shot.refocused = LocketShutterBoost.endShot();
        capturing = null;
        LocketFrontLight.refresh();
        MAIN.post(LocketInstantReview::releaseCamera);
        WORKER.execute(() -> finish(shot, jpegPath, failure));
    }

    /** {@code onHostResume()} only makes VisionCamera apply the state JavaScript asked for in the meantime. */
    private static void releaseCamera() {
        Object lifecycle = heldLifecycle.get();
        if (lifecycle == null) {
            return;
        }
        heldLifecycle = new WeakReference<>(null);
        try {
            Class.forName("com.facebook.react.bridge.LifecycleEventListener")
                    .getMethod("onHostResume").invoke(lifecycle);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LocketPatchesLogger.warn("InstantReview", "Could not release the camera: " + describe(e));
        }
    }

    // ------------------------------------------------------------------------------------------- worker

    private static void finish(Shot shot, String jpegPath, String failure) {
        String kept = failure;
        try {
            if (kept == null) {
                kept = jpegPath == null ? "photo has no file" : useStill(shot, new File(jpegPath));
            }
        } catch (Throwable t) {
            kept = describe(t);
        } finally {
            deleteFile(jpegPath);
            shot.finishedMs = SystemClock.uptimeMillis();
            shot.done.countDown();
        }
        logShot(shot, kept);
        // A waiting save archives its own result. Otherwise the draft is whatever the review file holds now.
        if (!shot.waitForSensor && LocketDraftsManager.isAutoArchiveActive() && awaitGrabFile(shot)) {
            LocketPhotoProcessor.archiveReviewFile(shot.file, shot.unmirror);
        }
    }

    /** Returns {@code null} when the sensor photo was used, otherwise why the grab stays. */
    private static String useStill(Shot shot, File jpeg) throws IOException {
        if (!await(shot.bound, shot)) {
            return "the viewfinder picture was never saved";
        }
        if (shot.grabLook == null) {
            return "the viewfinder picture is missing or not a readable square";
        }
        int uploadSide = LocketPatchesSettings.isApplied(LocketPatchFeature.HIGH_QUALITY_MEDIA)
                && LocketPatchesSettings.isActive(LocketPatchFeature.HIGH_QUALITY_MEDIA)
                ? LocketPatchesSettings.getOptionInt(LocketPatchOption.HQ_IMAGE_SIZE_PX) : 0;
        Bitmap square = LocketBitmapLoader.decodeCenterSquare(jpeg, targetSide(shot.grabSide, uploadSide));
        if (square == null || square.getWidth() < shot.grabSide) {
            return square == null ? "the sensor photo is unreadable" : "the sensor photo is smaller";
        }
        Look still = look(square);
        shot.match = pickMatch(shot.grabLook.luma, still.luma, shot.hold);
        shot.sharpness = still.edges / shot.grabLook.edges;
        if (!shot.waitForSensor && (shot.match.score < MIN_MATCH || shot.sharpness < MIN_SHARPNESS)) {
            square.recycle();
            return shot.match.score < MIN_MATCH ? "the scene changed" : "the sensor photo is out of focus";
        }
        if (!shot.waitForSensor && keepsGrab(shot.sharpness,
                LocketPatchesSettings.getOptionBoolean(LocketPatchOption.CAMERA_KEEP_SHARPER))) {
            square.recycle();
            return "the sensor photo is softer than the viewfinder picture";
        }
        square = orient(square, shot.match);
        if (shot.waitForSensor) {
            synchronized (shot) {
                if (!shot.saveGaveUp) {
                    shot.sensorSquare = square;
                    return null;
                }
            }
            square.recycle();
            return "the sensor photo came too late";
        }
        if (!awaitGrabFile(shot)) {
            return "the viewfinder picture is gone";
        }
        square = LocketSkinSmooth.apply(square, true, "sensor photo");
        square = LocketPhotoSharpen.apply(square, true, "sensor photo");
        Bitmap sharp = LocketPhotoProcessor.renderReviewPhoto(square, shot.unmirror);
        sharp.prepareToDraw();
        MAIN.post(() -> showOnReview(shot, sharp, REVIEW_RETRIES));
        LocketPhotoProcessor.replaceWithJpeg(shot.file, sharp);
        shot.sharp = true;
        return null;
    }

    /** A shot keeps what the viewfinder showed when the sensor photo is visibly softer and the user prefers sharpness. */
    static boolean keepsGrab(float sharpness, boolean keepSharper) {
        return keepSharper && sharpness < KEEP_SHARPER_SHARPNESS;
    }

    private static void logShot(Shot shot, String kept) {
        Match match = shot.match;
        String detail = " [" + (shot.flash ? "flash" : shot.waitForSensor ? "waited" : "instant") + ", jpeg " + shot.jpegMs + " ms, shown "
                + (shot.shownMs > 0L ? shot.shownMs + " ms" : "-") + ", file "
                + shot.sincePress(shot.finishedMs) + " ms, grab " + shot.grabSide + " px, refocused=" + shot.refocused
                + (match != null ? String.format(Locale.US, ", match=%.2f turns=%d mirror=%b sharpness=%.2f",
                        match.score, match.turns, match.mirror, shot.sharpness) : "") + "]";
        LocketPatchesLogger.info("InstantReview",
                (kept == null ? "Sharp photo ready" : "Kept viewfinder picture: " + kept) + detail);
    }

    // ------------------------------------------------------------------------------------- photo pipeline

    /**
     * Called before the grab is processed and saved. Returns the shot this save belongs to, or {@code null}
     * when the save has no sensor photo (plain grab, text card, other Nitro image saves).
     */
    static synchronized Shot bindGrab(Bitmap grab, String outputPath) {
        Shot shot = last;
        if (shot == null || outputPath == null || shot.bound.getCount() == 0L || shot.remainingMs() == 0L) {
            return null;
        }
        shot.file = new File(outputPath);
        shot.key = LocketPhotoProcessor.extractFileNameKey(outputPath);
        shot.grabSide = Math.min(grab.getWidth(), grab.getHeight());
        if (Math.abs(grab.getWidth() - grab.getHeight()) <= 2) {
            try {
                shot.grabLook = look(grab);
            } catch (RuntimeException | OutOfMemoryError e) {
                LocketPatchesLogger.warn("InstantReview", "Viewfinder picture unreadable: " + describe(e));
            }
        }
        if (RECENT.size() == RECENT_SHOTS) {
            RECENT.removeFirst();
        }
        RECENT.addLast(shot);
        shot.bound.countDown();
        return shot;
    }

    /** A grab that failed is never saved; its sensor photo must not keep the next one waiting. */
    private static synchronized void forgetUnsaved(Shot shot) {
        if (shot != null) {
            shot.bound.countDown();
        }
    }

    private static synchronized Shot findRecent(String key) {
        for (Shot shot : RECENT) {
            if (!shot.waitForSensor && !shot.key.isEmpty() && shot.key.equals(key)) {
                return shot;
            }
        }
        return null;
    }

    /** Blocks the grab's background save until the sensor square is there; {@code null} means use the grab. */
    static Bitmap awaitSensorSquare(Shot shot) {
        await(shot.done, shot);
        synchronized (shot) {
            Bitmap square = shot.sensorSquare;
            shot.sensorSquare = null;
            shot.saveGaveUp = true;
            return square;
        }
    }

    /**
     * Called in Expo's background crop step, the first thing Send does with the photo. Waits for a photo
     * that is still being taken and returns it when {@code loadStartedMs} was too early to have read it.
     */
    static Bitmap awaitSharper(String key, long loadStartedMs) {
        Shot shot = findRecent(key);
        if (shot == null) {
            return null;
        }
        long startMs = SystemClock.uptimeMillis();
        boolean finished = await(shot.done, shot);
        boolean sharp = finished && shot.sharp;
        LocketPatchesLogger.info("InstantReview", "Sending " + (sharp ? "sharp photo" : "viewfinder picture")
                + ", waited " + (SystemClock.uptimeMillis() - startMs) + " ms");
        return sharp && shot.finishedMs >= loadStartedMs
                ? LocketBitmapLoader.decodeCenterSquare(shot.file, LocketPhotoProcessor.MAX_CAMERA_CANVAS_PX)
                : null;
    }

    /** Waits until the shot's deadline at most, and never on the main thread. */
    private static boolean await(CountDownLatch latch, Shot shot) {
        if (latch.getCount() == 0L) {
            return true;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return false;
        }
        try {
            return latch.await(shot.remainingMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Waits until Nitro has finished writing the grab, so replacing or reading the file is safe. */
    private static boolean awaitGrabFile(Shot shot) {
        if (!await(shot.bound, shot) || shot.file == null) {
            return false;
        }
        while (!isCompleteJpeg(shot.file)) {
            if (shot.remainingMs() == 0L || !shot.file.exists()) {
                return false;
            }
            SystemClock.sleep(FILE_POLL_MS);
        }
        return true;
    }

    // ------------------------------------------------------------------------------------- review screen

    /** Fades the sharp photo in over the grab the review already shows; the image is never loaded again. */
    private static void showOnReview(Shot shot, Bitmap sharp, int retriesLeft) {
        if (last != shot) {
            return;
        }
        boolean shown = false;
        for (ImageView view : findReviewViews(shot.key)) {
            Drawable grab = view.getDrawable();
            if (grab == null || !view.isAttachedToWindow()) {
                continue;
            }
            TransitionDrawable fade = new TransitionDrawable(
                    new Drawable[]{grab, new BitmapDrawable(view.getResources(), sharp)});
            view.setImageDrawable(fade);
            fade.startTransition(FADE_MS);
            shown = true;
        }
        if (shown) {
            shot.shownMs = shot.sincePress(SystemClock.uptimeMillis());
        } else if (retriesLeft > 0) {
            MAIN.postDelayed(() -> showOnReview(shot, sharp, retriesLeft - 1), REVIEW_RETRY_MS);
        }
    }

    /** FastImage keeps its live views by source URL; the names are kept in Locket's build. */
    private static List<ImageView> findReviewViews(String key) {
        List<ImageView> found = new ArrayList<>();
        try {
            Field field = Class.forName("com.dylanvann.fastimage.FastImageViewManager")
                    .getDeclaredField("VIEWS_FOR_URLS");
            field.setAccessible(true);
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) field.get(null)).entrySet()) {
                if (!key.equals(LocketPhotoProcessor.extractFileNameKey(String.valueOf(entry.getKey())))) {
                    continue;
                }
                for (Object view : (Collection<?>) entry.getValue()) {
                    if (view instanceof ImageView) {
                        found.add((ImageView) view);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            LocketPatchesLogger.warn("InstantReview", "Review image not reachable: " + describe(e));
        }
        return found;
    }

    // ----------------------------------------------------------------------------- comparing two pictures

    /** How the sensor photo must be turned to look like the grab, and how similar the two then are (1 = same). */
    static final class Match {
        final int turns;
        final boolean mirror;
        final float score;

        Match(int turns, boolean mirror, float score) {
            this.turns = turns;
            this.mirror = mirror;
            this.score = score;
        }
    }

    /** The side of the replacement: enough for the upload, never below the grab or above the canvas limit. */
    static int targetSide(int grabSide, int uploadSide) {
        return Math.min(LocketPhotoProcessor.MAX_CAMERA_CANVAS_PX, Math.max(grabSide, uploadSide));
    }

    /** What is compared of a picture: the brightness of its cells and how strong its edges are. */
    static final class Look {
        final float[] luma;
        final float edges;

        Look(float[] pixels, int side, int grid) {
            luma = cellMeans(pixels, side, grid);
            edges = edgeStrength(pixels, side, grid);
        }
    }

    private static Look look(Bitmap square) {
        // One big bilinear step would skip most pixels, and fine text would turn into random values.
        Bitmap small = square;
        while (small.getWidth() / 2 >= COMPARE_SIDE) {
            small = shrink(small, small.getWidth() / 2, square);
        }
        small = shrink(small, COMPARE_SIDE, square);
        int[] argb = new int[COMPARE_SIDE * COMPARE_SIDE];
        small.getPixels(argb, 0, COMPARE_SIDE, 0, 0, COMPARE_SIDE, COMPARE_SIDE);
        if (small != square) {
            small.recycle();
        }
        return new Look(toLuma(argb), COMPARE_SIDE, GRID);
    }

    private static Bitmap shrink(Bitmap from, int side, Bitmap keep) {
        Bitmap to = Bitmap.createScaledBitmap(from, side, side, true);
        if (to != from && from != keep) {
            from.recycle();
        }
        return to;
    }

    /** Brightness (0-255) per pixel, ignoring alpha. */
    static float[] toLuma(int[] argb) {
        float[] luma = new float[argb.length];
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            luma[i] = 0.299f * ((p >> 16) & 0xff) + 0.587f * ((p >> 8) & 0xff) + 0.114f * (p & 0xff);
        }
        return luma;
    }

    /** Mean of every cell of a {@code grid x grid} raster over a square picture. */
    static float[] cellMeans(float[] values, int side, int grid) {
        int cell = side / grid;
        float[] means = new float[grid * grid];
        for (int y = 0; y < cell * grid; y++) {
            for (int x = 0; x < cell * grid; x++) {
                means[(y / cell) * grid + x / cell] += values[y * side + x] / (cell * cell);
            }
        }
        return means;
    }

    /**
     * How much stronger the edges of the most detailed cells are than those of the plainest ones, relative to the
     * picture's contrast. Noise raises both alike, so a grainy viewfinder picture does not count as sharp.
     */
    static float edgeStrength(float[] luma, int side, int grid) {
        float[] energy = new float[luma.length];
        float mean = 0f;
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                int i = y * side + x;
                float dx = x + 1 < side ? luma[i + 1] - luma[i] : 0f;
                float dy = y + 1 < side ? luma[i + side] - luma[i] : 0f;
                energy[i] = dx * dx + dy * dy;
                mean += luma[i] / luma.length;
            }
        }
        float variance = 0f;
        for (float value : luma) {
            variance += (value - mean) * (value - mean) / luma.length;
        }
        float[] cells = cellMeans(energy, side, grid);
        Arrays.sort(cells);
        return (cells[cells.length * 9 / 10] - cells[cells.length / 10] + 1f) / (variance + FLATNESS);
    }

    /** Mirrors left-right first if asked, then turns clockwise by {@code turns} quarters. */
    static float[] transform(float[] in, int n, int turns, boolean mirror) {
        float[] out = in.clone();
        if (mirror) {
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    out[y * n + x] = in[y * n + n - 1 - x];
                }
            }
        }
        for (int turn = 0; turn < turns; turn++) {
            float[] from = out;
            out = new float[n * n];
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    out[y * n + x] = from[(n - 1 - x) * n + y];
                }
            }
        }
        return out;
    }

    /** Structure similarity that ignores overall brightness: 1 for the same picture, about 0 for unrelated ones. */
    static float similarity(float[] a, float[] b) {
        float meanA = 0f;
        float meanB = 0f;
        for (int i = 0; i < a.length; i++) {
            meanA += a[i] / a.length;
            meanB += b[i] / b.length;
        }
        float varA = 0f;
        float varB = 0f;
        float cov = 0f;
        for (int i = 0; i < a.length; i++) {
            float da = a[i] - meanA;
            float db = b[i] - meanB;
            varA += da * da / a.length;
            varB += db * db / a.length;
            cov += da * db / a.length;
        }
        return (2f * cov + FLATNESS) / (varA + varB + FLATNESS);
    }

    /**
     * The sensor photo is upright for the way the phone is held, the viewfinder picture follows the portrait
     * screen, so {@code hold} tells the turn. Any other turn or a mirrored photo is only believed when it fits
     * far better.
     */
    static Match pickMatch(float[] grab, float[] still, int hold) {
        Match expected = null;
        Match best = null;
        for (int i = 0; i < 8; i++) {
            int turns = i % 4;
            boolean mirror = i >= 4;
            Match match = new Match(turns, mirror, similarity(grab, transform(still, GRID, turns, mirror)));
            if (best == null || match.score > best.score) {
                best = match;
            }
            if (!mirror && turns == hold) {
                expected = match;
            }
        }
        return best.score >= STRONG_MATCH && best.score - expected.score >= MATCH_MARGIN ? best : expected;
    }

    private static Bitmap orient(Bitmap square, Match match) {
        if (match.turns == 0 && !match.mirror) {
            return square;
        }
        Matrix matrix = new Matrix();
        if (match.mirror) {
            matrix.postScale(-1f, 1f);
        }
        matrix.postRotate(90f * match.turns);
        Bitmap turned = Bitmap.createBitmap(square, 0, 0, square.getWidth(), square.getHeight(), matrix, false);
        if (turned != square) {
            square.recycle();
        }
        return turned;
    }

    // --------------------------------------------------------------------------------------------- helpers

    /** JPEG data never contains its end marker earlier, so the last two bytes prove that writing is over. */
    static boolean isCompleteJpeg(File file) {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            long length = in.length();
            if (length < 4L) {
                return false;
            }
            in.seek(length - 2L);
            return in.readUnsignedShort() == 0xffd9;
        } catch (IOException e) {
            return false;
        }
    }

    private static void deleteFile(String path) {
        if (path != null) {
            new File(path).delete();
        }
    }

    private static String describe(Object error) {
        Object cause = error instanceof InvocationTargetException
                ? ((InvocationTargetException) error).getCause() : error;
        return String.valueOf(cause);
    }
}
