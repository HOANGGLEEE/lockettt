// patches/src/test/kotlin/app/zaxor/patches/locket/camera/LinkCaptionPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for LinkCaptionPatch

package app.zaxor.patches.locket.camera

import app.zaxor.patches.locket.shared.hermes.HermesMutation
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LinkCaptionPatchTest {

    private fun featureEntry(): String {
        val path = "extensions/locket/src/main/java/app/zaxor/extension/locket/LocketPatchFeature.java"
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.firstOrNull { it.isFile }
        val source = assertNotNull(file, "Missing $path").readText()
        val start = source.indexOf("LINK_CAPTION(")
        assertTrue(start >= 0, "Missing LINK_CAPTION in LocketPatchFeature.java.")
        return source.substring(start, source.indexOf("),", start))
    }

    @Test
    fun `JavaScript reads the switch that the extension publishes`() {
        val strings = Regex("\"([^\"]*)\"").findAll(featureEntry()).map { it.groupValues[1] }.toList()
        // id, patch id, preference key, runtime config key
        assertEquals(HermesMutation.LinkCaption().configKey, strings[3])
    }

    @Test
    fun `the feature is off until the user switches it on`() {
        assertTrue(
            Regex(""""linkCaptionData",\s+false,\s+Section""").containsMatchIn(featureEntry()),
            "LINK_CAPTION must default to off.",
        )
    }
}
