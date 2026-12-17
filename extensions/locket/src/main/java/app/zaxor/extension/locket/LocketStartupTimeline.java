// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketStartupTimeline.java
// Java / Android API 26+ / Logs when each step of a cold app start is reached

package app.zaxor.extension.locket;

import android.os.Process;
import android.os.SystemClock;

import java.util.HashSet;
import java.util.Set;

/**
 * Writes one info line per step of the first app start of this process, with the time since the process
 * started, so slow starts can be read from the log without a trace. Later activity starts write nothing.
 */
final class LocketStartupTimeline {

    /** Steps after this are not part of opening the app any more. */
    private static final long WINDOW_MS = 20_000L;
    private static final Set<String> SEEN = new HashSet<>();

    private LocketStartupTimeline() {
    }

    static void mark(String step) {
        long sinceStart = SystemClock.uptimeMillis() - Process.getStartUptimeMillis();
        if (sinceStart > WINDOW_MS) {
            return;
        }
        synchronized (SEEN) {
            if (!SEEN.add(step)) {
                return;
            }
        }
        LocketPatchesLogger.info("Startup", step + " at " + sinceStart + " ms");
    }
}
