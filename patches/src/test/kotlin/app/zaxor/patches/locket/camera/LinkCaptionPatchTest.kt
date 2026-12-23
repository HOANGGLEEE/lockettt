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

    private fun source(path: String): String {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.firstOrNull { it.isFile }
        return assertNotNull(file, "Missing $path").readText()
    }

    @Test
    fun `the request hook calls a method the extension has`() {
        val patch = source("patches/src/main/kotlin/app/zaxor/patches/locket/camera/LinkCaptionPatch.kt")
        val extension = source("extensions/locket/src/main/java/app/zaxor/extension/locket/LocketLinkCaption.java")
        assertTrue("rewriteCallable(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;" in patch)
        assertTrue("public static Object rewriteCallable(String nameOrUrl, Object wrapper)" in extension)
        // The request is the sixth parameter of httpsCallable; the hook has to put its answer back there.
        assertTrue("move-object/from16 p6, v0" in patch)
        assertTrue("check-cast v0, Lcom/facebook/react/bridge/ReadableMap;" in patch)
        // The promise is the eighth parameter; its stand-in reports how the post ended.
        assertTrue("watchPromise(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;" in patch)
        assertTrue("public static Object watchPromise(Object request, Object promise)" in extension)
        assertTrue("check-cast v0, Lcom/facebook/react/bridge/Promise;" in patch)
        assertTrue("move-object/from16 p8, v0" in patch)
    }

    @Test
    fun `taps reach the link caption and the chip is part of the caption list`() {
        assertTrue("LocketLinkCaption.onActivityTouch(activity, event);" in
            source("extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBridgeDispatcher.java"))
        assertTrue("linkActive ? LocketLinkCaption.chipLabel() : null" in
            source("extensions/locket/src/main/java/app/zaxor/extension/locket/LocketPatchesRuntime.java"))
    }

    @Test
    fun `the feature is off until the user switches it on`() {
        assertTrue(
            Regex(""""linkCaptionData",\s+false,\s+Section""").containsMatchIn(featureEntry()),
            "LINK_CAPTION must default to off.",
        )
    }
}
