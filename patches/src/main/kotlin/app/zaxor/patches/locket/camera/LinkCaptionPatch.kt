// patches/src/main/kotlin/app/zaxor/patches/locket/camera/LinkCaptionPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / A link pasted into the caption is sent as a link caption

package app.zaxor.patches.locket.camera

import app.morphe.patcher.patch.patch
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_CAMERA_MEDIA
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.shared.hermes.HermesMutation
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication
import app.zaxor.patches.locket.shared.queueBundleMutations

/**
 * Attachment: HBC (`_createAndPostMoment`, in front of the request for a new photo or video).
 * Mechanism: Locket knows a caption of the kind `link` and shows it, but the Android app cannot make one. A text
 * caption that holds an address (`http://...`, `https://...`) is sent as a link caption: the address is the link,
 * the rest of the text its name. The iPhone app shows such a link as a card that plays the linked video.
 * Constraint: off until switched on in the settings (`Restart`). This version of Locket shows a link caption as
 * underlined text that opens the address; it does not play it.
 */
@Suppress("unused")
val linkCaptionPatch = patch(
    name = "Link captions",
    description = "Paste a link (TikTok, YouTube, ...) into the caption and the photo is sent with that link attached. Off until switched on in the settings. [Toggle in Settings: Restart]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_CAMERA_MEDIA)

    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.LINK_CAPTION)

        queueBundleMutations(
            "Link captions",
            HermesMutation.LinkCaption(configKey = "linkCaptionData"),
        )
    }
}
