// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketUploadSizeGuard.java
// Java / Android API 26+ / Keeps the photo Locket uploads under the server's file size limit

package app.zaxor.extension.locket;

import android.graphics.Bitmap;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;

/**
 * Locket's storage refuses a photo above its size limit only at the very end of the upload, with "403 Permission
 * denied" and "Failed to send!" (measured 2026-12-10: two uploads of a 1920 px landscape full of leaves, both
 * rejected after more than 768 KB had gone through). High-quality uploads are 1920 px at 92%, so a detailed
 * scene can pass the limit. This replaces the {@code Bitmap.compress} call of expo-image-manipulator's save,
 * which writes the file Locket uploads. A photo within the budget is saved exactly as before. A heavier one is
 * first brought to the screen width (1440 px), which keeps the asked quality and looks the same on a phone;
 * only if that is still too heavy does the quality go down, in small steps and never below 80%.
 */
public final class LocketUploadSizeGuard {

    /** Below this JPEG quality the photo gets smaller instead, so fine detail is not smeared. */
    static final int MIN_QUALITY = 80;
    /** Width of the phone screens Locket is seen on; a larger photo is only shrunk for display. */
    static final int SCREEN_SIDE = 1440;
    static final int MIN_SIDE = 1020;
    private static final float SHRINK = 0.85f;

    private LocketUploadSizeGuard() {
    }

    /** Budget in bytes for a setting in KB; 0 means no limit. */
    static int budgetBytes(int kb) {
        return kb <= 0 ? 0 : kb * 1000;
    }

    static int currentBudget() {
        if (!LocketPatchesSettings.isApplied(LocketPatchFeature.HIGH_QUALITY_MEDIA)
                || !LocketPatchesSettings.isActive(LocketPatchFeature.HIGH_QUALITY_MEDIA)) {
            return 0;
        }
        return budgetBytes(LocketPatchesSettings.getOptionInt(LocketPatchOption.HQ_IMAGE_MAX_KB));
    }

    /** The next quality to try: bigger steps while far over budget, never below {@link #MIN_QUALITY}. */
    static int nextQuality(int quality, int size, int budget) {
        int step = size > budget + budget / 2 ? 6 : 3;
        return Math.max(MIN_QUALITY, quality - step);
    }

    private static Bitmap toLongSide(Bitmap source, int side) {
        float scale = side / (float) Math.max(source.getWidth(), source.getHeight());
        return Bitmap.createScaledBitmap(source, Math.max(1, Math.round(source.getWidth() * scale)),
                Math.max(1, Math.round(source.getHeight() * scale)), true);
    }

    /** Same signature as {@code Bitmap.compress}, so the patch only swaps the call. */
    public static boolean compress(Bitmap bitmap, Bitmap.CompressFormat format, int quality, OutputStream out) {
        int budget;
        try {
            budget = currentBudget();
        } catch (Throwable t) {
            budget = 0;
        }
        if (budget <= 0 || bitmap == null || out == null || format == Bitmap.CompressFormat.PNG) {
            return bitmap.compress(format, quality, out);
        }
        Bitmap scaled = null;
        boolean writing = false;
        try {
            long startMs = SystemClock.uptimeMillis();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(budget + budget / 4);
            int q = Math.max(0, Math.min(100, quality));
            Bitmap source = bitmap;
            if (!source.compress(format, q, buffer)) {
                return bitmap.compress(format, quality, out);
            }
            int firstSize = buffer.size();
            if (buffer.size() > budget && Math.max(source.getWidth(), source.getHeight()) > SCREEN_SIDE) {
                scaled = toLongSide(source, SCREEN_SIDE);
                source = scaled;
                buffer.reset();
                source.compress(format, q, buffer);
            }
            while (buffer.size() > budget && q > MIN_QUALITY) {
                q = nextQuality(q, buffer.size(), budget);
                buffer.reset();
                source.compress(format, q, buffer);
            }
            while (buffer.size() > budget && Math.min(source.getWidth(), source.getHeight()) * SHRINK >= MIN_SIDE) {
                Bitmap smaller = Bitmap.createScaledBitmap(source, Math.round(source.getWidth() * SHRINK),
                        Math.round(source.getHeight() * SHRINK), true);
                if (scaled != null) {
                    scaled.recycle();
                }
                scaled = smaller;
                source = smaller;
                buffer.reset();
                source.compress(format, q, buffer);
            }
            writing = true;
            buffer.writeTo(out);
            LocketPatchesLogger.info("UploadSize", "Photo " + source.getWidth() + "x" + source.getHeight() + " "
                    + buffer.size() / 1000 + " KB at " + q + "% (first " + firstSize / 1000 + " KB at " + quality
                    + "%, budget " + budget / 1000 + " KB) in " + (SystemClock.uptimeMillis() - startMs) + " ms");
            return true;
        } catch (Throwable t) {
            LocketPatchesLogger.warn("UploadSize", "Photo not resized for the upload: " + t);
            // A half-written file cannot be written again; Locket then reports the save as failed.
            return !writing && bitmap.compress(format, quality, out);
        } finally {
            if (scaled != null && !scaled.isRecycled()) {
                scaled.recycle();
            }
        }
    }
}
