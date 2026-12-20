// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketVideoFps.java
// Java / Android API 26+ / 60 fps while a video is being recorded, where the camera offers it

package app.zaxor.extension.locket;

import android.hardware.camera2.CaptureRequest;
import android.os.SystemClock;
import android.util.Range;

import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;

/**
 * Locket asks the camera for no frame rate and gets 30 fps. Viewfinder, photos and video share one session, and at
 * 60 fps all of them lose quality: the main camera of the Find X8 Ultra has seven sensor modes for the whole 4:3 frame
 * at 30 fps and a single one at 60. So the session is opened as Locket wants it, and only the requests sent while a
 * video is being recorded ask for 60 fps. CameraX sends a new request when the video stream is added at the start and
 * again when it is taken away at the end, so viewfinder and photos are back to normal after the recording.
 */
public final class LocketVideoFps {

    static final String STOCK = "30";
    /** 60 in good light, slower in the dark, so that the video stays bright. */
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

    /** Set between {@link #addConstraint} and {@link #pick}, which run on one thread. */
    private static final ThreadLocal<Boolean> ASKED = new ThreadLocal<>();
    /** The time CameraX gets to start the recording before {@code isRecording()} counts. */
    private static final long START_MS = 2000L;

    /** What the running session can do above 30 fps, or {@code null}. */
    private static volatile Range<Integer> fast;
    private static volatile WeakReference<Object> recorder = new WeakReference<>(null);
    private static volatile long startedAt;
    private static volatile boolean applied;

    /**
     * Hooked at the start of VisionCamera's constraint resolver. With a frame rate in the list, it asks the camera
     * which rates these streams can run at, and {@link #pick} gets to see the answer.
     */
    public static Object[] addConstraint(Object[] constraints) {
        ASKED.remove();
        fast = null;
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
            ASKED.set(Boolean.TRUE);
            return more;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LocketPatchesLogger.warn("Video", "Frame rates not asked for: " + e);
            return constraints;
        }
    }

    /**
     * Hooked where VisionCamera has chosen a rate among those the camera offers for exactly these streams. Remembers
     * the one for recordings and answers {@code null}, which opens the session without a rate, as Locket does.
     */
    public static Range<Integer> pick(Iterable<?> offered, Range<Integer> chosen) {
        if (!Boolean.TRUE.equals(ASKED.get())) {
            return chosen;
        }
        ASKED.remove();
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
            fast = best < 0 ? null : Range.create(pairs[best][0], pairs[best][1]);
            LocketPatchesLogger.info("Video", "Recordings at " + (fast == null ? "the stock rate" : fast + " fps")
                    + ", offered " + ranges);
        } catch (RuntimeException e) {
            LocketPatchesLogger.warn("Video", "Frame rates not readable: " + e);
        }
        return null;
    }

    /** Hooked at the start of VisionCamera's {@code startRecording()}, before CameraX adds the video stream. */
    public static void onRecordingStart(Object videoRecorder) {
        recorder = new WeakReference<>(videoRecorder);
        startedAt = SystemClock.uptimeMillis();
    }

    /** Hooked at the start of {@code stopRecording()} and {@code cancelRecording()}. */
    public static void onRecordingStop() {
        recorder = new WeakReference<>(null);
    }

    /** Hooked where CameraX has filled in a request for the camera and is about to send it. */
    public static void onRequest(CaptureRequest.Builder request) {
        Range<Integer> rate = fast;
        boolean wanted = rate != null && isRecording();
        if (wanted) {
            try {
                request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, rate);
            } catch (RuntimeException e) {
                LocketPatchesLogger.warn("Video", "Recording keeps the stock frame rate: " + e);
                return;
            }
        }
        if (wanted != applied) {
            applied = wanted;
            LocketPatchesLogger.info("Video", wanted ? "Recording asks for " + rate + " fps" : "Back to the stock frame rate");
        }
    }

    private static boolean isRecording() {
        Object current = recorder.get();
        if (current == null) {
            return false;
        }
        if (SystemClock.uptimeMillis() - startedAt < START_MS) {
            return true;
        }
        try {
            // A recording can also end by itself, without stopRecording().
            return Boolean.TRUE.equals(current.getClass().getMethod("isRecording").invoke(current));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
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
