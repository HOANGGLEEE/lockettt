// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketUploadSizeGuardTest.java
// Java / JUnit 4 / Photo upload size limit: steps and defaults

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocketUploadSizeGuardTest {

    @Test
    public void budgetIsInThousandsOfBytesAndZeroIsOff() {
        assertEquals(0, LocketUploadSizeGuard.budgetBytes(0));
        assertEquals(0, LocketUploadSizeGuard.budgetBytes(-5));
        assertEquals(950_000, LocketUploadSizeGuard.budgetBytes(950));
    }

    @Test
    public void qualityStepsDownFasterWhenFarOverBudget() {
        assertEquals(86, LocketUploadSizeGuard.nextQuality(92, 1_600_000, 950_000));
        assertEquals(89, LocketUploadSizeGuard.nextQuality(92, 1_100_000, 950_000));
    }

    @Test
    public void qualityNeverDropsBelowTheFloor() {
        assertEquals(80, LocketUploadSizeGuard.MIN_QUALITY);
        assertEquals(LocketUploadSizeGuard.MIN_QUALITY, LocketUploadSizeGuard.nextQuality(83, 3_000_000, 950_000));
        assertEquals(LocketUploadSizeGuard.MIN_QUALITY,
                LocketUploadSizeGuard.nextQuality(LocketUploadSizeGuard.MIN_QUALITY, 2_000_000, 950_000));
    }

    @Test
    public void defaultStaysUnderTheRejectedUpload() {
        // The uploads rejected on 2026-12-10 were about 1.5-1.8 MB; the default stays below 1 MB.
        int kb = Integer.parseInt(LocketPatchOption.HQ_IMAGE_MAX_KB.defaultValue);
        assertEquals(950, kb);
        assertTrue(LocketUploadSizeGuard.budgetBytes(kb) < 1_000_000);
    }
}
