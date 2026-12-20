// patches/src/main/kotlin/app/zaxor/patches/locket/share/ChatPhotoLinkPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Photos sent to one friend also show in the chat with them

package app.zaxor.patches.locket.share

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
 * Attachment: HBC (`_createAndPostMoment`, behind the server's answer to a new photo or video).
 * Mechanism: Locket's chat carries text plus the id of a Locket, never a picture. When a post went to exactly one
 * friend, a message that points at the new Locket is sent to that friend, with the caption as its text;
 * `LocketChatPhotoLink` publishes the default text and shows what the server answered.
 * Constraint: off until switched on in the settings (`Restart`). Whether the server takes a message that points
 * at the sender's own Locket is only known once it has been tried.
 */
@Suppress("unused")
val chatPhotoLinkPatch = patch(
    name = "Photo replies in chat",
    description = "A photo or video sent to exactly one friend also appears in your chat with them, with its caption as the message. Off until switched on in the settings. [Toggle in Settings: Restart]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_FEED_PRIVACY)

    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.CHAT_PHOTO_LINK)

        queueBundleMutations(
            "Photo replies in chat",
            HermesMutation.ChatPhotoLink(),
        )
    }
}
