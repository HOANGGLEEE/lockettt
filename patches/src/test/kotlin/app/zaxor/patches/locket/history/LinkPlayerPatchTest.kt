// patches/src/test/kotlin/app/zaxor/patches/locket/history/LinkPlayerPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for LinkPlayerPatch

package app.zaxor.patches.locket.history

import app.zaxor.patches.locket.shared.hermes.HermesMutation
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LinkPlayerPatchTest {

    private fun extensionSource(name: String): String {
        val path = "extensions/locket/src/main/java/app/zaxor/extension/locket/$name.java"
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.firstOrNull { it.isFile }
        return assertNotNull(file, "Missing $path").readText()
    }

    private fun featureEntry(): String {
        val source = extensionSource("LocketPatchFeature")
        val start = source.indexOf("LINK_PLAYER(")
        assertTrue(start >= 0, "Missing LINK_PLAYER in LocketPatchFeature.java.")
        return source.substring(start, source.indexOf("),", start))
    }

    @Test
    fun `JavaScript and the extension use the same names`() {
        val mutation = HermesMutation.LinkPlayer()
        val strings = Regex("\"([^\"]*)\"").findAll(featureEntry()).map { it.groupValues[1] }.toList()
        // id, patch id, preference key, runtime config key
        assertEquals(mutation.configKey, strings[3])
        val tag = assertNotNull(
            Regex("""String TAG = "([^"]+)";""").find(extensionSource("LocketLinkPlayer")),
            "Missing TAG",
        ).groupValues[1]
        assertEquals(tag, mutation.tag)
        assertTrue("\"locket:\" + LocketLinkPlayer.TAG + \":\"" in extensionSource("LocketBridgeDispatcher"))
    }

    @Test
    fun `the feature is off until the user switches it on`() {
        assertTrue(
            Regex(""""LinkCaptionOverlay",\s+false,\s+Section""").containsMatchIn(featureEntry()),
            "LINK_PLAYER must default to off.",
        )
    }

    @Test
    fun `leaving Locket and closing the screen stop the player`() {
        val lifecycle = extensionSource("LocketLifecycle")
        assertTrue("LocketLinkPlayer.onActivityPaused()" in lifecycle)
        assertTrue("LocketLinkPlayer.onActivityResumed()" in lifecycle)
        assertTrue("LocketLinkPlayer.onActivityDestroyed(activity)" in lifecycle)
    }
}
