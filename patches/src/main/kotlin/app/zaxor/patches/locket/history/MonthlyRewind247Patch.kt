// patches/src/main/kotlin/app/zaxor/patches/locket/history/MonthlyRewind247Patch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Unlock Monthly Rewind video recap 24/7

package app.zaxor.patches.locket.history

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_FEED_PRIVACY
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.shared.PatchOptionId
import app.zaxor.patches.locket.shared.applyPatchDefaultInMainApplication
import app.zaxor.patches.locket.shared.hermes.HermesMutation
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication
import app.zaxor.patches.locket.shared.queueBundleMutations

/**
 * Unlocks Locket's time-gated Monthly Rewind video recap 24/7/365 by feeding a schema-validated
 * dynamic monthly schedule into `androidWidgetRewindMonthlySchedule` (`RewindScheduleJsonCodec`)
 * whose active window spans the entire current calendar month with zero boundary overlap.
 *
 * The Rewind of a whole year: Locket has one kind of Rewind and decides by an event's dates what goes into it. Its
 * twin function `androidWidgetRewindEvent` (`RewindEventJsonCodec`) is guarded the same way, and when the user
 * chooses "the whole year" the extension publishes an event from 1 January to now that stands in for the month's
 * own (`LocketCaptionPresets.buildYearlyRewindEventJson`). Off unless chosen.
 */
private val ALLOWED_REWIND_SPANS = setOf("month", "year")

@Suppress("unused")
val monthlyRewind247Patch = patch(
    name = "Monthly Rewind 24/7",
    description = "Unlocks Locket's Monthly Rewind video recap generator and Journal banner every day of the month instead of only during the brief end-of-month window. [Toggle in Settings: Restart]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_FEED_PRIVACY)

    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)

    val rewindSpan by stringOption(
        key = "rewindSpan",
        default = "month",
        values = mapOf(
            "Last month (Default)" to "month",
            "The whole year" to "year",
        ),
        title = "Rewind of",
        description = "The month that just ended, or the whole year so far.",
        required = false,
    ) { value -> value in ALLOWED_REWIND_SPANS }

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.MONTHLY_REWIND_247)
        applyPatchDefaultInMainApplication(
            PatchOptionId.REWIND_SPAN,
            (rewindSpan ?: "month").takeIf { it in ALLOWED_REWIND_SPANS } ?: "month",
        )

        queueBundleMutations(
            "Monthly Rewind 24/7",
            HermesMutation.UnlockMonthlyRewind247(
                configKey = "widget_rewind_monthly_schedule",
            ),
        )
    }
}
