// patches/src/main/kotlin/app/zaxor/patches/locket/history/LinkPlayerPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Plays the TikTok behind a link caption on the photo

package app.zaxor.patches.locket.history

import app.morphe.patcher.patch.patch
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_FEED_PRIVACY
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.shared.hermes.HermesMutation
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication
import app.zaxor.patches.locket.shared.queueBundleMutations

/**
 * Attachment: HBC (`LinkCaptionOverlay` and the clean-up of its effect) + extension (`LocketLinkPlayer`).
 * Mechanism: a link caption reports its address and whether its photo is the current one. For a TikTok address
 * the extension puts a small card with TikTok's embedded player on the photo, the way the iPhone app shows such
 * a link, and takes it away when the photo is no longer the current one.
 * Constraint: off until switched on in the settings (`Restart`). Only tiktok.com is loaded, and only while a
 * photo with such a link is on screen as a large picture.
 */
@Suppress("unused")
val linkPlayerPatch = patch(
    name = "TikTok links play on the photo",
    description = "A Locket with a TikTok link shows a small card on the photo that plays the video with its sound. Off until switched on in the settings. [Toggle in Settings: Restart]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_FEED_PRIVACY)

    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.LINK_PLAYER)

        queueBundleMutations(
            "TikTok links play on the photo",
            HermesMutation.LinkPlayer(configKey = "LinkCaptionOverlay"),
        )
    }
}
