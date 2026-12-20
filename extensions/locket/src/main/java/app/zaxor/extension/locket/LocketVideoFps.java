// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketVideoFps.java
// Java / Android API 26+ / 60 fps for the camera, where the camera offers it

package app.zaxor.extension.locket;

import android.util.Range;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;

/**
 * Locket asks the camera for no frame rate and gets 30 fps. VisionCamera can be given a frame rate as a "constraint":
 * it first settles all streams and then asks the camera which rates they can run at, so a camera that cannot do 60
 * keeps working as before. Viewfinder, photos and video share one session, so the rate applies to all of them, and
 * at 60 fps all of them lose quality: the main camera of the Find X8 Ultra has seven sensor modes for the whole 4:3
 * frame at 30 fps and a single one at 60, and a sent video has half the bits for each frame.
 */
public final class LocketVideoFps {

    static final String STOCK = "30";
    /** 60 in good light, slower in the dark, so that photos taken from the viewfinder stay bright. */
    static final String AUTO = "60auto";
    static final String FIXED = "60";

    private static final int WANTED = 60;
    private static final String CAMERA = "com.margelo.nitro.camera.";

    private LocketVideoFps() {
    }

    private static String mode() {
        return LocketPatchesSettings.isApplied(LocketPatchFeature.HIGH_QUALITY_MEDIA)
                && LocketPatchesSettings.isActive(LocketPatchFeature.HIGH_QUALITY_MEDIA)
                ? LocketPatchesSettings.getOptionString(LocketPatchOption.HQ_VIDEO_FPS) : STOCK;
    }

    static boolean isOn() {
        String mode = mode();
        return AUTO.equals(mode) || FIXED.equals(mode);
    }

    /** Hooked at the start of VisionCamera's constraint resolver: the list with a frame rate at its end. */
    public static Object[] addConstraint(Object[] constraints) {
        try {
            if (constraints == null || !isOn()) {
                return constraints;
            }
            Class<?> any = constraints.getClass().getComponentType();
            ClassLoader loader = any.getClassLoader();
            Class<?> rate = Class.forName(CAMERA + "FPSConstraint", true, loader);
            Class<?> wrapper = Class.forName(CAMERA + "Constraint$First", true, loader);
            for (Object constraint : constraints) {
                if (wrapper.isInstance(constraint)) {
                    // Locket asked for a rate itself.
                    return constraints;
                }
            }
            Object[] more = (Object[]) Array.newInstance(any, constraints.length + 1);
            System.arraycopy(constraints, 0, more, 0, constraints.length);
            more[constraints.length] = wrapper.getConstructor(rate)
                    .newInstance(rate.getConstructor(double.class).newInstance((double) WANTED));
            return more;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LocketPatchesLogger.warn("Video", "Kept the stock frame rate: " + e);
            return constraints;
        }
    }

    /**
     * Hooked where VisionCamera has chosen a rate among those the camera offers for exactly these streams.
     * {@code null} leaves the rate open, as Locket does.
     */
    public static Range<Integer> pick(Iterable<?> offered, Range<Integer> chosen) {
        if (!isOn()) {
            return chosen;
        }
        try {
            List<Range<?>> ranges = new ArrayList<>();
            for (Object range : offered) {
                ranges.add((Range<?>) range);
            }
            int[][] pairs = new int[ranges.size()][];
            for (int i = 0; i < pairs.length; i++) {
                pairs[i] = new int[]{(Integer) ranges.get(i).getLower(), (Integer) ranges.get(i).getUpper()};
            }
            int best = choose(pairs, FIXED.equals(mode()));
            LocketPatchesLogger.info("Video", "Camera frame rate " + (best < 0 ? "left open" : ranges.get(best))
                    + ", offered " + ranges);
            return best < 0 ? null : Range.create(pairs[best][0], pairs[best][1]);
        } catch (RuntimeException e) {
            LocketPatchesLogger.warn("Video", "Left the frame rate open: " + e);
            return null;
        }
    }

    /**
     * Index of the range to use, or -1 when nothing above 30 fps up to 60 is offered. {@code fixed} wants a range that
     * stays at its top; otherwise the lower end has to leave room for the dark, as close to 30 as there is.
     */
    static int choose(int[][] offered, boolean fixed) {
        int best = -1;
        for (int i = 0; i < offered.length; i++) {
            int low = offered[i][0];
            int high = offered[i][1];
            if (high <= 30 || high > WANTED) {
                continue;
            }
            if (best < 0 || high > offered[best][1]
                    || high == offered[best][1] && rank(low, fixed) > rank(offered[best][0], fixed)) {
                best = i;
            }
        }
        return best;
    }

    private static int rank(int low, boolean fixed) {
        return fixed || low <= 30 ? low : -low;
    }
}
