// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketPhotoSize.java
// Java / Android API 26+ / Picks a sensor photo size that still fills Locket's upload square

package app.zaxor.extension.locket;

import android.util.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Locket's VisionCamera build only sends CameraX a size request when the app also asked for an aspect
 * ratio; otherwise CameraX opens the largest JPEG the sensor offers. This supplies the missing 4:3 ratio
 * and puts the smallest 4:3 size whose centre square covers the largest usual upload first.
 */
public final class LocketPhotoSize {

    static final String SIZE_AUTO = "auto";
    static final String RATIO_4_3 = "4:3";
    /** Default photo upload size; a smaller sensor photo would have to be enlarged to reach it. */
    static final int MIN_SQUARE_PX = 1920;

    private static volatile boolean forcedRatio;

    private LocketPhotoSize() {
    }

    /** Hooked where VisionCamera reads the requested ratio; {@code null} means CameraX picks the largest size. */
    public static String resolveAspectRatio(String stock) {
        boolean force = stock == null && isAutoActive();
        forcedRatio = force;
        return force ? RATIO_4_3 : stock;
    }

    /** Hooked before VisionCamera's resolution filter returns; only reorders the list CameraX supplied. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List preferPhotoSizes(List stock) {
        if (stock == null || stock.size() < 2 || !forcedRatio) {
            return stock;
        }
        try {
            List<int[]> dims = new ArrayList<>(stock.size());
            for (Object item : stock) {
                Size size = (Size) item;
                dims.add(new int[]{size.getWidth(), size.getHeight()});
            }
            List ordered = new ArrayList(stock.size());
            for (int index : order(dims, MIN_SQUARE_PX)) {
                ordered.add(stock.get(index));
            }
            return ordered;
        } catch (RuntimeException ex) {
            LocketPatchesLogger.warn("PhotoSize", "Kept stock photo size order: " + ex.getMessage());
            return stock;
        }
    }

    private static boolean isAutoActive() {
        return LocketPatchesSettings.isCameraFallbackJpegQualityOverridden()
                && SIZE_AUTO.equals(LocketPatchesSettings.getOptionString(LocketPatchOption.CAMERA_PHOTO_SIZE));
    }

    /** 4:3 sizes that cover the square (smallest first), then smaller 4:3 (largest first), then the rest. */
    static List<Integer> order(List<int[]> sizes, int minSquarePx) {
        List<Integer> indices = new ArrayList<>(sizes.size());
        for (int i = 0; i < sizes.size(); i++) {
            indices.add(i);
        }
        Collections.sort(indices, (a, b) -> {
            int groupA = group(sizes.get(a), minSquarePx);
            int groupB = group(sizes.get(b), minSquarePx);
            if (groupA != groupB) {
                return Integer.compare(groupA, groupB);
            }
            long areaA = area(sizes.get(a));
            long areaB = area(sizes.get(b));
            return groupA == 0 ? Long.compare(areaA, areaB) : groupA == 1 ? Long.compare(areaB, areaA) : 0;
        });
        return indices;
    }

    private static int group(int[] size, int minSquarePx) {
        int longSide = Math.max(size[0], size[1]);
        int shortSide = Math.min(size[0], size[1]);
        // 3280x2464 is 4:3 rounded to a multiple of 16, so allow one percent.
        boolean fourThree = shortSide > 0 && Math.abs(longSide * 3L - shortSide * 4L) * 100L <= longSide * 3L;
        if (!fourThree) {
            return 2;
        }
        return shortSide >= minSquarePx ? 0 : 1;
    }

    private static long area(int[] size) {
        return (long) size[0] * size[1];
    }
}
