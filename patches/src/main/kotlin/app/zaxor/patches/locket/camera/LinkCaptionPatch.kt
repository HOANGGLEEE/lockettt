// patches/src/main/kotlin/app/zaxor/patches/locket/camera/LinkCaptionPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / A link pasted into the caption is sent as a link caption

package app.zaxor.patches.locket.camera

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_CAMERA_MEDIA
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.shared.hermes.HermesMutation
import app.zaxor.patches.locket.shared.localRegisterCount
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication
import app.zaxor.patches.locket.shared.queueBundleMutations

private const val LINK_CAPTION_CLASS = "Lapp/zaxor/extension/locket/LocketLinkCaption;"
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

private val linkCallableFingerprint = Fingerprint(
    definingClass = FUNCTIONS_MODULE_CLASS,
    name = "httpsCallable",
    parameters = FUNCTIONS_PARAMS,
    returnType = "V",
)

private val linkCallableFromUrlFingerprint = Fingerprint(
    definingClass = FUNCTIONS_MODULE_CLASS,
    name = "httpsCallableFromUrl",
    parameters = FUNCTIONS_PARAMS,
    returnType = "V",
)

/**
 * Attachment:
 * 1. Extension only: `LocketCaptionPresets` adds the chip "Add a link" to the caption row, and
 *    `LocketLinkCaption` opens a dialog when it is tapped.
 * 2. DEX (`ReactNativeFirebaseFunctionsModule.httpsCallable` and `httpsCallableFromUrl`): the request of
 *    `postMomentV2` passes `LocketLinkCaption.rewriteCallable`, which turns the chip into a link caption, and
 *    its promise passes `watchPromise`, which shows a refusal in the server's words.
 * 3. HBC (`_createAndPostMoment`, in front of the request for a new photo or video): a text caption that holds
 *    an address is sent as a link caption too.
 * 4. HBC (`SentOverlayItem`): every link caption that is drawn is handed to `LocketLinkCaption.onSeen`, to see
 *    what one made by an iPhone looks like.
 * Mechanism: Locket knows a caption of the kind `link` (`{type: "link", text, payload: {url}}`) and shows it,
 * but the Android app cannot make one. The iPhone app shows such a link as a card that plays the linked video.
 * Constraint: off until switched on in the settings (`Restart`).
 */
@Suppress("unused")
val linkCaptionPatch = patch(
    name = "Link captions",
    description = "Adds \"Add a link\" to the caption row: tap it, enter a link (TikTok, YouTube, ...) and the photo is sent with that link attached. Off until switched on in the settings. [Toggle in Settings: Restart]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_CAMERA_MEDIA)

    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.LINK_CAPTION)

        // request = LocketLinkCaption.rewriteCallable(nameOrUrl, request)
        // promise = LocketLinkCaption.watchPromise(request, promise)
        val rewriteSmali = """
            move-object/from16 v0, p5
            move-object/from16 v1, p6
            invoke-static {v0, v1}, $LINK_CAPTION_CLASS->rewriteCallable(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v0
            check-cast v0, Lcom/facebook/react/bridge/ReadableMap;
            move-object/from16 p6, v0
            move-object/from16 v1, p8
            invoke-static {v0, v1}, $LINK_CAPTION_CLASS->watchPromise(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v0
            check-cast v0, Lcom/facebook/react/bridge/Promise;
            move-object/from16 p8, v0
        """.trimIndent()
        for (fingerprint in listOf(linkCallableFingerprint, linkCallableFromUrlFingerprint)) {
            val method = fingerprint.method
            if (method.localRegisterCount() < 2) {
                throw PatchException("$FUNCTIONS_MODULE_CLASS.${method.name} requires >= 2 local registers.")
            }
            method.addInstructions(0, rewriteSmali)
        }

        queueBundleMutations(
            "Link captions",
            HermesMutation.LinkCaption(configKey = "linkCaptionData"),
            HermesMutation.LinkCaptionSeen(configKey = "linkCaptionData"),
        )
    }
}
