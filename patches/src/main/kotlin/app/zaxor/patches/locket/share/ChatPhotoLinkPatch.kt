// patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Photos sent to one friend also show in the chat with them

package app.zaxor.patches.locket.share

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_FEED_PRIVACY
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.camera.liveCameraFiltersPatch
import app.zaxor.patches.locket.camera.volumeZoomAndTimerPatch
import app.zaxor.patches.locket.shared.hermes.HermesMutation
import app.zaxor.patches.locket.shared.localRegisterCount
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication
import app.zaxor.patches.locket.shared.queueBundleMutations

private const val CHAT_PHOTO_CLASS = "Lapp/zaxor/extension/locket/LocketChatPhotoLink;"
private const val FUNCTIONS_MODULE_CLASS = "Lio/invertase/firebase/functions/ReactNativeFirebaseFunctionsModule;"

// (appName, region, host, port, name or url, request, options, promise)
private val FUNCTIONS_PARAMS = listOf(
    "Ljava/lang/String;",
    "Ljava/lang/String;",
    "Ljava/lang/String;",
    "Ljava/lang/Integer;",
    "Ljava/lang/String;",
    "Lcom/facebook/react/bridge/ReadableMap;",
    "Lcom/facebook/react/bridge/ReadableMap;",
    "Lcom/facebook/react/bridge/Promise;",
)

private val chatPhotoCallableFingerprint = Fingerprint(
    definingClass = FUNCTIONS_MODULE_CLASS,
    name = "httpsCallable",
    parameters = FUNCTIONS_PARAMS,
    returnType = "V",
)

private val chatPhotoCallableFromUrlFingerprint = Fingerprint(
    definingClass = FUNCTIONS_MODULE_CLASS,
    name = "httpsCallableFromUrl",
    parameters = FUNCTIONS_PARAMS,
    returnType = "V",
)

/**
 * Attachment:
 * 1. DEX (`ReactNativeFirebaseFunctionsModule.httpsCallable` and `httpsCallableFromUrl`): the request of
 *    `postMomentV2` passes `LocketChatPhotoLink.rewriteCallable`, which gives a post to exactly one friend the
 *    token of the chat message that will point at it (`message_client_token`).
 * 2. HBC (`_createAndPostMoment`, behind the server's answer to a new photo or video): that message is sent, with
 *    the same token.
 * Mechanism: Locket's chat carries text plus the id of a Locket, never a picture. The server takes a message that
 * points at the sender's own new Locket only when the post of that Locket named the message's token; that is how
 * the app Forket puts a photo into a conversation, and how the 2.6.2 line of this project does it (works on the
 * user's phone since 2026-12-23). Versions 1.65.47 and 1.65.48 sent the message without the token in the post, and
 * the server refused it. `LocketChatPhotoLink` publishes the text, the token start and the wait, and shows what
 * the server answered.
 * 3. HBC (command channel, see `Wave5Stage1Rewriter`): the command "route" answers with the focused route, the
 *    friend of an open direct chat and the selection of the friends row. `LocketChatButton` draws a camera button
 *    on the chat's message bar from it; a press chooses that friend for the next photo and shows Locket's camera.
 * 4. HBC (the capture and send button, see `ChatPhotoLinkRewriter.keepSendButton`): its props are kept, the answer
 *    to "route" says whether it is the shutter or the send button, and "route" with the friend's id presses send
 *    for a photo on the review screen. That makes the shutter send, as on the 2.6.2 line.
 * 5. Extension (`LocketChatCamera`): the button opens the mod's own camera as a layer over the chat. Its photo is
 *    staged as Locket's next capture (`LocketTextStatusRenderer.stageNextCameraReview`, taken up by the photo
 *    pipeline of the camera filters patch), Locket's shutter is pressed for it through the timer patch's "fire",
 *    and step 4 sends it. Locket's own review screen stays hidden under the layer. The chat comes back as soon as
 *    Locket has taken the photo for sending; the upload goes on behind it.
 * 6. HBC (`ChatPhotoLinkRewriter.hideDefaultTextBubble`): in a direct chat a message that points at a Locket is
 *    drawn as that Locket's picture with the text in a bubble below. The bubble of the default text, which only
 *    marks a photo message, is not displayed, so the photo stands alone as on the 2.6.2 line.
 * Constraint: off until switched on in the settings (`Restart`).
 */
@Suppress("unused")
val chatPhotoLinkPatch = patch(
    name = "Photo replies in chat",
    description = "A photo or video sent to exactly one friend also appears in your chat with them, as a photo message, and a direct chat gets a camera button on its message bar: press it, take the photo, and it is sent to that friend. Off until switched on in the settings. [Toggle in Settings: Restart]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_FEED_PRIVACY)

    // The chat's own camera hands its photo over the way the photobooth does: staged as the next capture
    // (the photo pipeline of the camera filters patch) and taken by a press of Locket's shutter (the timer patch).
    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch, liveCameraFiltersPatch, volumeZoomAndTimerPatch)

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.CHAT_PHOTO_LINK)
        // request = LocketChatPhotoLink.rewriteCallable(nameOrUrl, request)
        val rewriteSmali = """
            move-object/from16 v0, p5
            move-object/from16 v1, p6
            invoke-static {v0, v1}, $CHAT_PHOTO_CLASS->rewriteCallable(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v0
            check-cast v0, Lcom/facebook/react/bridge/ReadableMap;
            move-object/from16 p6, v0
        """.trimIndent()
        for (fingerprint in listOf(chatPhotoCallableFingerprint, chatPhotoCallableFromUrlFingerprint)) {
            val method = fingerprint.method
            if (method.localRegisterCount() < 2) {
                throw PatchException("$FUNCTIONS_MODULE_CLASS.${method.name} requires >= 2 local registers.")
            }
            method.addInstructions(0, rewriteSmali)
        }

        // The camera button in a direct chat: `AppChatLock` says when a chat is entered and left, the command
        // channel answers "route" with the friend of that chat, and `SendLists` keeps the setter of the friends row,
        // so that this friend can be chosen for the next photo. All of them are applied once, whoever asks.
        queueBundleMutations(
            "Photo replies in chat",
            HermesMutation.CommandChannel,
            HermesMutation.AppChatLock,
            HermesMutation.FriendDirectorySync,
            HermesMutation.SendLists(),
            HermesMutation.ChatPhotoLink(),
        )
    }
}
