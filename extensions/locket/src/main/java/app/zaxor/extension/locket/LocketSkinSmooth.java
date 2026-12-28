// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketSkinSmooth.java
// Java / Android API 26+ / Evens out skin in photos of the front camera, before the filters and the sharpening

package app.zaxor.extension.locket;

import android.graphics.Bitmap;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Applies {@link LocketSkinSmoothMath} to a photo of the front camera when
 * {@link LocketPatchOption#CAMERA_SKIN_SMOOTH} is on. It runs first, on the colours the camera delivered: a filter
 * afterwards may turn skin into something the skin test no longer knows. The viewfinder itself is not smoothed,
 * only the picture that is shown for review and sent. Off by default.
 */
public final class LocketSkinSmooth {

    private static final int THREADS = 4;
    private static final int BAND_ROWS = 256;

    private static final ExecutorService POOL = Executors.newFixedThreadPool(THREADS, task -> {
        Thread thread = new Thread(task, "LocketSkinSmooth");
        thread.setDaemon(true);
        return thread;
    });

    private LocketSkinSmooth() {
    }

    /** The chosen strength, or {@code null} while the option is off or the back camera is in use. */
    static LocketSkinSmoothMath.Level currentLevel() {
        if (!LocketPatchesSettings.isApplied(LocketPatchFeature.FASTER_PHOTO_FALLBACK)
                || !LocketPatchesSettings.isActive(LocketPatchFeature.FASTER_PHOTO_FALLBACK)) {
            return null;
        }
        LocketSkinSmoothMath.Level level = LocketSkinSmoothMath.levelFor(
                LocketPatchesSettings.getOptionString(LocketPatchOption.CAMERA_SKIN_SMOOTH));
        return level != null && LocketCameraProController.isFrontCameraActive() ? level : null;
    }

    static boolean isOn() {
        return currentLevel() != null;
    }

    /**
     * Smooths the skin of a camera photo with the chosen strength. Returns {@code photo}, changed in place when
     * it is mutable, or a smoothed copy; {@code ownsInput} allows recycling {@code photo} once a copy replaced
     * it. On any failure, and while the option is off, the photo comes back unchanged.
     */
    static Bitmap apply(Bitmap photo, boolean ownsInput, String what) {
        LocketSkinSmoothMath.Level level = currentLevel();
        if (level == null || photo == null || photo.isRecycled()) {
            return photo;
        }
        long startMs = SystemClock.uptimeMillis();
        Bitmap target = photo;
        try {
            if (!photo.isMutable() || photo.getConfig() != Bitmap.Config.ARGB_8888) {
                target = photo.copy(Bitmap.Config.ARGB_8888, true);
                if (target == null) {
                    return photo;
                }
            }
            float coverage = smoothBitmap(target, level);
            if (target != photo && ownsInput) {
                photo.recycle();
            }
            LocketPatchesLogger.info("SkinSmooth", (coverage < LocketSkinSmoothMath.MIN_COVERAGE
                    ? "No skin in " : "Smoothed " + Math.round(coverage * 100f) + "% of ") + what + " "
                    + target.getWidth() + "x" + target.getHeight() + " at " + level.name + " in "
                    + (SystemClock.uptimeMillis() - startMs) + " ms");
            return target;
        } catch (Throwable t) {
            if (target != photo && !target.isRecycled()) {
                target.recycle();
            }
            LocketPatchesLogger.warn("SkinSmooth", "Kept " + what + " as it was: " + t);
            return photo;
        }
    }

    /**
     * Reads the photo in bands of rows on a few threads, twice: once to average it down, once to add the
     * correction. Returns the share of skin; below {@link LocketSkinSmoothMath#MIN_COVERAGE} nothing is changed.
     */
    private static float smoothBitmap(Bitmap bitmap, LocketSkinSmoothMath.Level level) throws Exception {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int k = LocketSkinSmoothMath.scaleFor(w, h, level);
        int lw = LocketSkinSmoothMath.small(w, k);
        int lh = LocketSkinSmoothMath.small(h, k);
        float[] r = new float[lw * lh];
        float[] g = new float[lw * lh];
        float[] b = new float[lw * lh];
        // A multiple of k, so no two bands add to the same row of the small picture.
        int bandRows = k * Math.max(1, BAND_ROWS / k);
        List<Future<?>> reading = new ArrayList<>();
        for (int y0 = 0; y0 < h; y0 += bandRows) {
            int first = y0;
            int rows = Math.min(h, y0 + bandRows) - y0;
            reading.add(POOL.submit(() -> {
                int[] px = new int[w * rows];
                bitmap.getPixels(px, 0, w, 0, first, w, rows);
                LocketSkinSmoothMath.addToAverage(px, w, rows, first, k, r, g, b, lw);
            }));
        }
        for (Future<?> band : reading) {
            band.get();
        }
        LocketSkinSmoothMath.finishAverage(r, g, b, w, h, k, lw, lh);
        LocketSkinSmoothMath.Plan plan = LocketSkinSmoothMath.plan(r, g, b, lw, lh, k, Math.max(w, h), level);
        if (plan.red == null) {
            return plan.coverage;
        }
        List<Future<int[]>> changing = new ArrayList<>();
        for (int y0 = 0; y0 < h; y0 += bandRows) {
            int first = y0;
            int rows = Math.min(h, y0 + bandRows) - y0;
            changing.add(POOL.submit(() -> {
                int[] px = new int[w * rows];
                bitmap.getPixels(px, 0, w, 0, first, w, rows);
                LocketSkinSmoothMath.add(px, w, rows, first, plan);
                return px;
            }));
        }
        // As in LocketPhotoSharpen: every band has read its rows before the first one is written back.
        List<int[]> results = new ArrayList<>(changing.size());
        for (Future<int[]> band : changing) {
            results.add(band.get());
        }
        for (int i = 0; i < results.size(); i++) {
            int first = i * bandRows;
            int rows = Math.min(h, first + bandRows) - first;
            bitmap.setPixels(results.get(i), 0, w, 0, first, w, rows);
        }
        return plan.coverage;
    }
}
