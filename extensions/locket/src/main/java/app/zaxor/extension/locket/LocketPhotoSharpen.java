// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketPhotoSharpen.java
// Java / Android API 26+ / Gives a camera photo the crispness the live viewfinder shows on the screen

package app.zaxor.extension.locket;

import android.graphics.Bitmap;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The live viewfinder is its own screen layer: the display hardware enlarges the 1200 px camera picture to the
 * 1440 px screen and sharpens it on the way. The photo is the same picture drawn as an ordinary image, so it
 * looks softer although its pixels match (measured 2026-12-09: screenshots of the viewfinder and of the review
 * show the same detail). This adds a small unsharp mask on brightness only. Differences of a few levels count
 * as noise and stay as they are, and every change is capped, so flat areas get no grain and edges no halos.
 */
public final class LocketPhotoSharpen {

    static final String LEVEL_OFF = "off";
    static final String LEVEL_LIGHT = "light";
    static final String LEVEL_MEDIUM = "medium";
    static final String LEVEL_STRONG = "strong";

    /** Brightness differences up to this many levels (of 255) are noise and left alone. */
    static final int CORING = 2;
    /** Largest brightness change of one pixel, so strong edges get no bright or dark rims. */
    static final int LIMIT = 48;
    /** The blur reaches two pixels each way, so a band needs two neighbouring rows on each side. */
    private static final int HALO = 2;
    private static final int BAND_ROWS = 256;
    private static final int THREADS = 4;

    private static final ExecutorService POOL = Executors.newFixedThreadPool(THREADS, task -> {
        Thread thread = new Thread(task, "LocketSharpen");
        thread.setDaemon(true);
        return thread;
    });

    private LocketPhotoSharpen() {
    }

    /** Strength in 1/256 for a level: light 0.6, medium 1.0, strong 1.5; 0 for off or an unknown value. */
    static int amountFor(String level) {
        if (LEVEL_LIGHT.equals(level)) {
            return 154;
        }
        if (LEVEL_MEDIUM.equals(level)) {
            return 256;
        }
        if (LEVEL_STRONG.equals(level)) {
            return 384;
        }
        return 0;
    }

    static int currentAmount() {
        if (!LocketPatchesSettings.isApplied(LocketPatchFeature.FASTER_PHOTO_FALLBACK)
                || !LocketPatchesSettings.isActive(LocketPatchFeature.FASTER_PHOTO_FALLBACK)) {
            return 0;
        }
        return amountFor(LocketPatchesSettings.getOptionString(LocketPatchOption.CAMERA_PHOTO_SHARPEN));
    }

    /**
     * Sharpens a camera photo with the chosen strength. Returns {@code photo}, changed in place when it is
     * mutable, or a sharpened copy; {@code ownsInput} allows recycling {@code photo} once a copy replaced it.
     * On any failure the photo comes back unchanged.
     */
    static Bitmap apply(Bitmap photo, boolean ownsInput, String what) {
        int amount = currentAmount();
        if (amount <= 0 || photo == null || photo.isRecycled()) {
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
            sharpenBitmap(target, amount);
            if (target != photo && ownsInput) {
                photo.recycle();
            }
            LocketPatchesLogger.info("PhotoSharpen", "Sharpened " + what + " " + target.getWidth() + "x"
                    + target.getHeight() + " at " + amount + "/256 in " + (SystemClock.uptimeMillis() - startMs) + " ms");
            return target;
        } catch (Throwable t) {
            if (target != photo && !target.isRecycled()) {
                target.recycle();
            }
            LocketPatchesLogger.warn("PhotoSharpen", "Kept " + what + " unsharpened: " + t);
            return photo;
        }
    }

    /** Works in bands of rows on a few threads, so the arrays stay small and the review is not held up. */
    private static void sharpenBitmap(Bitmap bitmap, int amount) throws Exception {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        List<Future<?>> bands = new ArrayList<>();
        for (int y0 = 0; y0 < h; y0 += BAND_ROWS) {
            int first = y0;
            int last = Math.min(h, y0 + BAND_ROWS);
            bands.add(POOL.submit(() -> {
                int from = Math.max(0, first - HALO);
                int to = Math.min(h, last + HALO);
                int rows = to - from;
                int[] px = new int[w * rows];
                // Reading needs no lock: the bitmap only changes after every band has read its rows.
                bitmap.getPixels(px, 0, w, 0, from, w, rows);
                sharpen(px, w, rows, amount);
                return px;
            }));
        }
        // All bands read before any writes back, because a band also reads its neighbours' edge rows.
        List<int[]> results = new ArrayList<>(bands.size());
        for (Future<?> band : bands) {
            results.add((int[]) band.get());
        }
        for (int i = 0; i < results.size(); i++) {
            int first = i * BAND_ROWS;
            int last = Math.min(h, first + BAND_ROWS);
            int from = Math.max(0, first - HALO);
            bitmap.setPixels(results.get(i), (first - from) * w, w, 0, first, w, last - first);
        }
    }

    /**
     * Unsharp mask on ARGB pixels in place: brightness minus its 5x5 blur ([1 4 6 4 1] both ways), with the
     * noise floor removed, times {@code amount}/256, capped, then added to red, green and blue alike. Rows and
     * columns past the edge repeat the edge.
     */
    static void sharpen(int[] px, int w, int h, int amount) {
        int n = w * h;
        int[] luma = new int[n];
        for (int i = 0; i < n; i++) {
            int c = px[i];
            luma[i] = (77 * ((c >> 16) & 0xFF) + 150 * ((c >> 8) & 0xFF) + 29 * (c & 0xFF)) >> 8;
        }
        int[] across = new int[n];
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                across[row + x] = luma[row + clamp(x - 2, w)] + 4 * luma[row + clamp(x - 1, w)]
                        + 6 * luma[row + x] + 4 * luma[row + clamp(x + 1, w)] + luma[row + clamp(x + 2, w)];
            }
        }
        for (int y = 0; y < h; y++) {
            int up2 = clamp(y - 2, h) * w;
            int up1 = clamp(y - 1, h) * w;
            int row = y * w;
            int down1 = clamp(y + 1, h) * w;
            int down2 = clamp(y + 2, h) * w;
            for (int x = 0; x < w; x++) {
                int blur = (across[up2 + x] + 4 * across[up1 + x] + 6 * across[row + x]
                        + 4 * across[down1 + x] + across[down2 + x] + 128) >> 8;
                int delta = boost(luma[row + x] - blur, amount);
                if (delta == 0) {
                    continue;
                }
                int c = px[row + x];
                int r = clampByte(((c >> 16) & 0xFF) + delta);
                int g = clampByte(((c >> 8) & 0xFF) + delta);
                int b = clampByte((c & 0xFF) + delta);
                px[row + x] = (c & 0xFF000000) | (r << 16) | (g << 8) | b;
            }
        }
    }

    /** The brightness change for a detail value: noise floor removed, scaled, rounded, capped. */
    static int boost(int detail, int amount) {
        int cored = detail > CORING ? detail - CORING : detail < -CORING ? detail + CORING : 0;
        if (cored == 0) {
            return 0;
        }
        int scaled = Math.round(cored * amount / 256f);
        return Math.max(-LIMIT, Math.min(LIMIT, scaled));
    }

    private static int clamp(int i, int size) {
        return i < 0 ? 0 : i >= size ? size - 1 : i;
    }

    private static int clampByte(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }
}
