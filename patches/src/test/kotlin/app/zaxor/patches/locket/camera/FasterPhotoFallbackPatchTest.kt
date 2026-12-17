// patches/src/test/kotlin/app/zaxor/patches/locket/camera/FasterPhotoFallbackPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for FasterPhotoFallbackPatch

package app.zaxor.patches.locket.camera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FasterPhotoFallbackPatchTest {
    @Test
    fun `sensor capture defaults are automatic and every preset is valid`() {
        assertTrue(fasterPhotoFallbackPatch.default)
        assertEquals(95, fasterPhotoFallbackPatch.options["defaultCameraJpegQuality"]?.default)

        val priority = fasterPhotoFallbackPatch.options["defaultCapturePriority"]
        assertEquals("auto", priority?.default)
        assertEquals(VALID_CAPTURE_PRIORITIES, priority?.values?.values?.toSet())

        assertEquals(true, fasterPhotoFallbackPatch.options["prepareCameraEarly"]?.default)
        assertEquals(true, fasterPhotoFallbackPatch.options["instantReview"]?.default)
        assertEquals(true, fasterPhotoFallbackPatch.options["shutterHaptic"]?.default)
        val viewfinder = liveCameraFiltersPatch.options["viewfinderRenderMode"]
        assertEquals("auto", viewfinder?.default)
        assertEquals(VALID_VIEWFINDER_MODES, viewfinder?.values?.values?.toSet())
    }
}
