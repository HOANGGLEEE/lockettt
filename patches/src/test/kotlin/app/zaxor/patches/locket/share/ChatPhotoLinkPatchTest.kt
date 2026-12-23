// patches/src/test/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for ChatPhotoLinkPatch

package app.zaxor.patches.locket.share

import app.zaxor.patches.locket.shared.hermes.HermesMutation
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChatPhotoLinkPatchTest {

    private fun extensionSource(name: String): String {
        val path = "extensions/locket/src/main/java/app/zaxor/extension/locket/$name.java"
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.firstOrNull { it.isFile }
        return assertNotNull(file, "Missing $path").readText()
    }

    private fun constant(source: String, name: String): String =
        assertNotNull(Regex("""String $name = "([^"]+)";""").find(source), "Missing $name").groupValues[1]

    @Test
    fun `JavaScript and the extension use the same names`() {
        val source = extensionSource("LocketChatPhotoLink")
        val mutation = HermesMutation.ChatPhotoLink()
        assertEquals(constant(source, "TEXT_KEY"), mutation.textKey)
        assertEquals(constant(source, "TOKEN_KEY"), mutation.tokenKey)
        assertEquals(constant(source, "TAG"), mutation.tag)
        assertEquals(constant(source, "DELAY_KEY"), mutation.delayKey)
        assertTrue("\"locket:\" + LocketChatPhotoLink.TAG + \":\"" in extensionSource("LocketBridgeDispatcher"))
    }

    @Test
    fun `text, token and wait are published only while the feature is on`() {
        val runtime = extensionSource("LocketPatchesRuntime")
        val start = runtime.indexOf("if (feature == LocketPatchFeature.CHAT_PHOTO_LINK)")
        assertTrue(start > runtime.indexOf("if (!active)"), "The values must come behind the check for an active feature.")
        val block = runtime.substring(start, runtime.indexOf("}", start))
        assertTrue("values.put(LocketChatPhotoLink.TEXT_KEY, LocketChatPhotoLink.DEFAULT_TEXT)" in block)
        assertTrue("values.put(LocketChatPhotoLink.TOKEN_KEY, LocketChatPhotoLink.tokenStart())" in block)
        assertTrue("values.put(LocketChatPhotoLink.DELAY_KEY, Integer.valueOf(LocketChatPhotoLink.DELAY_MS))" in block)
    }

    @Test
    fun `the feature is off until the user switches it on`() {
        val feature = extensionSource("LocketPatchFeature")
        val entry = feature.substring(feature.indexOf("CHAT_PHOTO_LINK("), feature.indexOf("CHAT_EXPORT("))
        assertTrue(Regex("""null,\s+false,\s+Section""").containsMatchIn(entry), "CHAT_PHOTO_LINK must default to off.")
    }

    @Test
    fun `the post of the photo gets the token of its message on the native side`() {
        val source = extensionSource("LocketChatPhotoLink")
        assertEquals("postMomentV2", constant(source, "POST_FUNCTION"))
        assertEquals("message_client_token", constant(source, "POST_TOKEN_FIELD"))
        assertTrue("public static Object rewriteCallable(String nameOrUrl, Object wrapper)" in source)
        // The JavaScript side takes as many characters of the md5 as the native side.
        assertTrue("static final int TOKEN_TAIL_LENGTH = 12;" in source)
        val patch = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt") }
            .first { it.isFile }.readText()
        assertTrue("->rewriteCallable(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;" in patch)
        assertTrue("chatPhotoCallableFingerprint, chatPhotoCallableFromUrlFingerprint" in patch)
    }
}
