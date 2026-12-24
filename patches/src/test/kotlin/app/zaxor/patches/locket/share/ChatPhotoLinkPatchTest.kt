// patches/src/test/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for ChatPhotoLinkPatch

package app.zaxor.patches.locket.share

import app.zaxor.patches.locket.shared.hermes.HermesMutation
import app.zaxor.patches.locket.shared.hermes.Wave5Stage1Rewriter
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

    @Test
    fun `a direct chat gets its camera button from the command channel`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").isFile }
        val hermes = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes")
        val patch = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").readText()
        // Entering a chat, the answer to "route" and the setter of the friends row come from these.
        for (needed in listOf("CommandChannel", "AppChatLock", "FriendDirectorySync", "SendLists()", "ChatPhotoLink()")) {
            assertTrue("HermesMutation.$needed," in patch, needed)
        }
        val mutations = File(hermes, "HbcMutations.kt").readText()
        // Two patches ask for the friends row's mutation now: it must still be applied once.
        assertTrue("m is HermesMutation.SendLists ||" in mutations)
        assertTrue("add(\"route\"); add(\"getCurrentRoute\"); add(\"params\"); add(\"name\"); add(\"uid\")" in mutations)
        val handler = File(hermes, "Wave5Stage1Rewriter.kt").readText()
        val branch = handler.substringAfter("// 5d. { type: \"route\", key }").substringBefore("// 6. Extensible Stage 3+ fallback")
        // Only asked for by this feature, so that the branch is not there without it.
        assertTrue("val currentRouteId = stringIds[\"getCurrentRoute\"]" in handler)
        assertTrue("if (routeId != null && currentRouteId != null && paramsId != null && nameId != null)" in branch)
        // The navigation has to be ready, and only strings and the list of ids go into the answer.
        assertTrue("asm.getProp(3, 2, 4, isReadyId)" in branch)
        assertEquals(4, Regex("asm\\.jStrictNotEqual\\(5, 6, ").findAll(branch).count())
        // Send is pressed only for exactly one selected friend, the one that was asked for, while the round button
        // is the send button and Locket allows sending.
        val press = branch.substringBefore("asm.bind(lblReport)")
        assertTrue("asm.loadConstInt(5, 1)" in press && "asm.jStrictNotEqual(4, 5, lblReport)" in press)
        assertTrue("asm.jStrictNotEqual(4, 10, lblReport)" in press)
        assertTrue("asm.loadConstString(5, sendWordId!!)" in press)
        assertTrue("asm.jmpTrue(4, lblReport)" in press)
        assertEquals(1, Regex("asm\\.call1\\(4, 4, 5\\)").findAll(press).count())
        val rewriter = File(hermes, "ChatPhotoLinkRewriter.kt").readText()
        assertTrue("const val SEND_BUTTON_KEY = \"onSendPress\"" in rewriter)
        assertTrue("asm.putByVal(1, 2, 0)" in rewriter.substringAfter("private fun keepSendButton("))
        assertTrue("add(\"\"); add(\"onSendPress\"); add(\"isSendDisabled\"); add(\"useImperativeHandle\"); add(\"onCapture\")" in mutations)
        assertTrue("emitVolumeBridgeTaggedPayload(" in branch)
        // The lists command hands on to it instead of ending the chain.
        assertTrue("asm.jStrictNotEqual(1, 2, lblCheckRoute)" in handler)
        val button = extensionSource("LocketChatButton")
        assertEquals("route", constant(button, "CHANNEL"))
        assertEquals("__ALL_FRIENDS__", constant(button, "ALL_FRIENDS"))
        val dispatcher = extensionSource("LocketBridgeDispatcher")
        assertTrue("LocketChatButton.onChat(true);" in dispatcher)
        assertTrue("LocketChatButton.onChat(false);" in dispatcher)
        assertTrue("LocketChatButton.onRoute(raw.substring(TAG_ROUTE.length()));" in dispatcher)
        assertTrue("LocketChatButton.onPost(LocketChatButton.recipients((Map<?, ?>) raw));" in extensionSource("LocketChatPhotoLink"))
    }

    @Test
    fun `the chat's own camera hands its photo straight to Locket's upload function`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").isFile }
        val hermes = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes")
        val handler = File(hermes, "Wave5Stage1Rewriter.kt").readText()
        val button = extensionSource("LocketChatButton")
        assertEquals(constant(button, "UPLOAD_CHANNEL"), Wave5Stage1Rewriter.UPLOAD_COMMAND)
        val block = handler.substringAfter("asm.bind(lblCheckUpload)").substringBefore("// 6. Extensible Stage 3+ fallback")
        // The module is asked for by Metro's number, found in the bundle and not written down here.
        assertTrue("metroModuleOf(doc, stringIds, UPLOAD_COMMAND)" in handler)
        assertTrue("asm.loadConstInt(4, uploadModule)" in block)
        // Nothing may throw inside the event handler: what is called is checked to be a function first.
        assertTrue(block.indexOf("asm.jStrictNotEqual(4, 5, lblNoUpload)") < block.indexOf("asm.call2(3, 3, 12, 4)"))
        assertTrue(block.indexOf("asm.getProp(14, 3, 2, uploadId)") < block.indexOf("asm.call2(6, 14, 12, 6)"))
        // An empty key is only a question; the answer is the word "function".
        assertTrue("asm.mov(13, 5) // only a question: \"function\"" in block)
        assertEquals("function", constant(button, "UPLOAD_READY"))
        // The outcome comes back whether the promise is kept or broken.
        assertTrue("asm.call3(6, 3, 6, 10, 11) // .then(JSON.stringify, String)" in block)
        val mutations = File(hermes, "HbcMutations.kt").readText()
        assertTrue("add(Wave5Stage1Rewriter.UPLOAD_COMMAND); add(\"__r\")" in mutations)
        val dispatcher = extensionSource("LocketBridgeDispatcher")
        assertTrue("LocketChatButton.onUpload(raw.substring(TAG_UPLOAD.length()));" in dispatcher)
        // The direct way is tried first and only when Locket said its function is there; else the long way.
        val taken = button.substringAfter("private static void ownTaken(").substringBefore("private static boolean sendDirect(")
        assertTrue(taken.indexOf("if (sendDirect(uid, square)) {") in 0 until taken.indexOf("stageNextCameraReview(square)"))
        assertTrue("if (!directReady || directUid != null || uid == null || square == null) {" in button)
        // A post that comes again goes without the token.
        assertTrue("if (!firstPost(md5Of((Map<?, ?>) raw))) {" in extensionSource("LocketChatPhotoLink"))
    }

    @Test
    fun `a post the server does not take is heard with the server's own words`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").isFile }
        val rewriter = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes/ChatPhotoLinkRewriter.kt").readText()
        val post = rewriter.substringAfter("fun apply(").substringBefore("private class BubbleSite(")
        // An answer without a new Locket goes to the report, a post to a group does not.
        assertTrue("asm.jmpFalse(d, refused) // d = id of the Locket" in post)
        assertTrue("asm.jmpTrue(e, back)" in post)
        val report = post.substringAfter("asm.bind(refused)")
        // Only while the feature is on, and with the name of the function as the tag.
        assertTrue(report.indexOf("asm.getProp(f, b, c, id(mutation.textKey))") < report.indexOf("asm.call2(g, e, d, site.response)"))
        assertTrue("asm.loadConstString(f, id(\"postMomentV2\"))" in report)
        val dispatcher = extensionSource("LocketBridgeDispatcher")
        assertTrue("LocketChatPhotoLink.onPostRefused(raw.substring(TAG_POST.length()));" in dispatcher)
        val link = extensionSource("LocketChatPhotoLink")
        assertTrue("static final String[] POST_WHERE_FIELDS = {\"sent_to_all\", \"sent_to_self_only\"};" in link)
        assertTrue("if (refusals >= REFUSALS_BEFORE_OFF) {" in link)
    }

    @Test
    fun `a chat photo without a caption shows as the photo alone`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").isFile }
        val hermes = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes")
        val rewriter = File(hermes, "ChatPhotoLinkRewriter.kt").readText()
        val part = rewriter.substringAfter("private fun hideDefaultTextBubble(").substringBefore("private fun findBubbleSite(")
        // Only the bubble whose text is exactly the published default text, so nothing changes while the feature
        // is off, and a caption of the user's own is always shown.
        assertTrue("asm.getProp(d, b, c, id(mutation.textKey))" in part)
        assertTrue("asm.jStrictNotEqual(e, d, back)" in part)
        assertTrue(part.indexOf("asm.jStrictNotEqual(e, d, back)") < part.indexOf("asm.call3(site.bubble, d, a, e, b)"))
        // A reaction hangs on the bubble: with one, the bubble stays.
        assertTrue("asm.getProp(d, d, c, id(\"reactions\"))" in part)
        assertTrue("asm.jmpTrue(d, back)" in part)
        // The bubble stays in the tree and is only not displayed.
        assertTrue("asm.loadConstString(c, id(\"display\"))" in part)
        assertTrue("asm.loadConstString(b, id(\"none\"))" in part)
        assertTrue("asm.putByVal(b, c, site.bubble)" in part)
        // The new code goes where no jump lands and where the bubble is not written again.
        val site = rewriter.substringAfter("private fun findBubbleSite(")
        assertTrue("HbcDecoder.hasBranchIntoRange(code, insertOff, insertOff + 1)" in site)
        assertTrue("require(bubble !in access.writes)" in site)
        assertTrue("hideDefaultTextBubble(doc, stringIds, mutation).sites" in rewriter)
        val mutations = File(hermes, "HbcMutations.kt").readText()
        assertTrue("add(stringIds.getValue(ChatPhotoLinkRewriter.PHOTO_MESSAGE_FUNCTION))" in mutations)
        assertTrue("add(\"jsx\"); add(\"body\"); add(\"reactions\"); add(\"display\"); add(\"none\"); add(\"style\")" in mutations)
        // The text of a photo message is the one newer Lockets use and hide.
        assertEquals("Sent a Locket", constant(extensionSource("LocketChatPhotoLink"), "DEFAULT_TEXT"))
        // The chat comes back as soon as Locket has taken the photo, the upload goes on behind it.
        val button = extensionSource("LocketChatButton")
        val again = button.substringAfter("case CHOOSE_AGAIN:").substringBefore("case LET_GO:")
        assertTrue(again.indexOf("boolean accepted = leftAtSend(ownPicture, sendAsked);") in 0 until again.indexOf("shutterSeen(report);"))
    }

    @Test
    fun `the chat's own camera hands its photo over the way the photobooth does`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").isFile }
        val patch = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").readText()
        // The staged photo is taken up by the photo pipeline, and Locket's shutter is pressed through the timer.
        assertTrue("dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch, liveCameraFiltersPatch, volumeZoomAndTimerPatch)" in patch)
        val button = extensionSource("LocketChatButton")
        assertTrue("LocketTextStatusRenderer.stageNextCameraReview(square);" in button)
        assertTrue("LocketJsChannel.emit(\"timer\", \"fire\", 0d)" in button)
        // While the staged photo is still waiting, nothing on the review screen is sent.
        val shutter = button.substringAfter("private static void shutter(").substringBefore("private static void shutterSeen(")
        assertTrue(shutter.indexOf("if (staged) {") in 0 until shutter.indexOf("sendNow("))
        val camera = extensionSource("LocketChatCamera")
        // A layer inside Locket's activity, not a screen of its own: Locket's JavaScript must keep running.
        assertTrue("root.addView(layer," in camera)
        assertTrue("extends Activity" !in camera)
        assertTrue("static boolean hasLiveViewfinder()" in extensionSource("LocketGridDrawable"))
    }
}
