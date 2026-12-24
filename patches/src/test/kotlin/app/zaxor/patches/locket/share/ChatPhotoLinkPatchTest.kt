// patches/src/test/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for ChatPhotoLinkPatch

package app.zaxor.patches.locket.share

import app.zaxor.patches.locket.shared.hermes.ChatPhotoLinkRewriter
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
        // A refusal is written down and changes nothing: the answer does not say whether the post had a token.
        assertTrue("REFUSALS_BEFORE_OFF" !in link)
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
    }

    @Test
    fun `a direct chat gets its camera button from the command channel`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").isFile }
        val hermes = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes")
        val handler = File(hermes, "Wave5Stage1Rewriter.kt").readText()
        val route = handler.substringAfter("asm.bind(lblCheckRoute)").substringBefore("asm.bind(lblCheckUpload)")
        // The route answer names the screen and the friend of a direct chat, nothing else, and presses nothing.
        assertTrue("asm.putNewOwnById(13, 4, nameId)" in route)
        assertTrue("asm.putNewOwnById(13, 4, uidId)" in route)
        // The friend, not the conversation: `params.uid` is the conversation's id, and a photo sent to it was
        // refused by the server. The friend is what the chat's own screen left under that id.
        assertEquals("receiverUid", ChatPhotoLinkRewriter.FRIEND_MAP_KEY)
        assertTrue(route.indexOf("asm.loadConstString(5, friendMapId)") in 0 until route.indexOf("asm.putNewOwnById(13, 4, uidId)"))
        assertTrue(route.indexOf("asm.getByVal(4, 10, 4) // r4 = the friend that conversation is with") in 0 until route.indexOf("asm.putNewOwnById(13, 4, uidId)"))
        val rewriter = File(hermes, "ChatPhotoLinkRewriter.kt").readText()
        val friend = rewriter.substringAfter("private fun keepChatFriend(").substringBefore("private fun findFriendSite(")
        assertTrue("asm.putByVal(c, site.conversation, site.friend)" in friend)
        assertTrue("redirectTargetsAtInsertOff = true" in friend)
        assertTrue("keepChatFriend(doc, stringIds, mutation).sites" in rewriter)
        val site = rewriter.substringAfter("private fun findFriendSite(").substringBefore("/** `_createAndPostMoment` wraps")
        assertTrue("uid.objReg == params.dstReg" in site)
        assertTrue("members.dstReg == find.objReg" in site)
        assertTrue("require(conversation !in access.writes)" in site)
        assertTrue("emitVolumeBridgeTaggedPayload(" in route)
        assertTrue("onSendPress" !in handler)
        val button = extensionSource("LocketChatButton")
        assertEquals("route", constant(button, "CHANNEL"))
        assertEquals("Conversation", constant(button, "DM_ROUTE"))
        val dispatcher = extensionSource("LocketBridgeDispatcher")
        assertTrue("LocketChatButton.onChat(true);" in dispatcher)
        assertTrue("LocketChatButton.onChat(false);" in dispatcher)
        assertTrue("LocketChatButton.onRoute(raw.substring(TAG_ROUTE.length()));" in dispatcher)
        val patch = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").readText()
        assertTrue("HermesMutation.CommandChannel," in patch)
        assertTrue("HermesMutation.AppChatLock," in patch)
    }

    @Test
    fun `the shutter of the chat's own camera puts the photo into Locket's own upload queue`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").isFile }
        val hermes = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes")
        val handler = File(hermes, "Wave5Stage1Rewriter.kt").readText()
        val rewriter = File(hermes, "ChatPhotoLinkRewriter.kt").readText()
        val button = extensionSource("LocketChatButton")
        // The command, the function it calls and the hook that returns it carry Locket's own names.
        assertEquals(constant(button, "QUEUE_CHANNEL"), Wave5Stage1Rewriter.QUEUE_COMMAND)
        assertEquals("useUploadQueueManager", Wave5Stage1Rewriter.QUEUE_HOOK)
        assertEquals(listOf("addToUploadQueue", "retryUpload", "cancelUpload"), ChatPhotoLinkRewriter.QUEUE_ANCHORS)
        // The hook leaves what it returns on globalThis, on both of its ways to the return.
        val keep = rewriter.substringAfter("private fun keepUploadQueue(").substringBefore("/** `_createAndPostMoment` wraps")
        assertTrue("block.putByVal(a, b, result)" in keep)
        assertTrue("redirectTargetsAtInsertOff = true" in keep)
        assertTrue("origCode[last] == OP_RET && returns == 1" in keep)
        assertTrue("keepUploadQueue(doc, stringIds, mutation).sites" in rewriter)
        // The command takes the function from there and checks it before the call: nothing throws in the handler.
        val block = handler.substringAfter("asm.bind(lblCheckUpload)").substringBefore("// 6. Extensible Stage 3+ fallback")
        assertTrue("asm.loadConstString(2, queueHookId)" in block)
        assertTrue(block.indexOf("asm.jStrictNotEqual(4, 5, lblNoQueue)") in 0 until block.indexOf("asm.call2(6, 14, 12, 6)"))
        // What comes of it goes back, kept or broken.
        assertTrue("asm.call3(6, 3, 6, 10, 11) // .then(JSON.stringify, String)" in block)
        val dispatcher = extensionSource("LocketBridgeDispatcher")
        assertTrue("LocketChatButton.onQueue(raw.substring(TAG_QUEUE.length()));" in dispatcher)
        // The camera is a layer inside Locket's activity, and the chat is never left: no navigation, no staging.
        val camera = extensionSource("LocketChatCamera")
        assertTrue("root.addView(layer," in camera)
        assertTrue("extends Activity" !in camera)
        assertTrue("\"navigate\"" !in button)
        assertTrue("stageNextCameraReview" !in button)
        assertTrue("LocketChatCamera.close();" in button.substringAfter("public void onPicture(Bitmap square) {").substringBefore("public void onLibrary() {"))
        // Nothing of the old way is left: no send button kept, no upload module looked up, no other patch needed.
        assertTrue("keepSendButton" !in rewriter)
        assertTrue("metroModuleOf" !in handler)
        val patch = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt").readText()
        assertTrue("dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)" in patch)
        val mutations = File(hermes, "HbcMutations.kt").readText()
        assertTrue("add(Wave5Stage1Rewriter.QUEUE_COMMAND); add(Wave5Stage1Rewriter.QUEUE_HOOK)" in mutations)
        assertTrue("add(stringIds.getValue(Wave5Stage1Rewriter.QUEUE_HOOK))" in mutations)
        // A post that comes again goes without the token.
        assertTrue("if (!firstPost(md5Of((Map<?, ?>) raw))) {" in extensionSource("LocketChatPhotoLink"))
    }
}
