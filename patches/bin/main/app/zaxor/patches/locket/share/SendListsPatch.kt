// patches/src/main/kotlin/app/zaxor/patches/locket/share/SendListsPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Saved lists of friends on the send screen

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
 * Attachment: HBC (`HomeFriendsList` and its press handler, `MainNavigator` command channel).
 * Mechanism: the friend row gets one more cell, made by `LocketSendLists.cellJson`. Its tap opens
 * `LocketSendListsSheet`; a list chosen there goes into Locket's own selection, so sending is unchanged.
 * Constraint: the cell is read at startup (`Restart`); the lists themselves change at once.
 */
@Suppress("unused")
val sendListsPatch = patch(
    name = "Custom recipient lists",
    description = "Adds a Lists cell to the friends you send to: save groups of friends and select a whole group with one tap. [Toggle in Settings: Restart]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_FEED_PRIVACY)

    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.SEND_LISTS)

        queueBundleMutations(
            "Custom recipient lists",
            HermesMutation.CommandChannel,
            HermesMutation.FriendDirectorySync,
            HermesMutation.SendLists(),
        )
    }
}
