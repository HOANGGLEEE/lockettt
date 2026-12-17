// patches/src/main/kotlin/app/zaxor/patches/locket/widget/WidgetStylePatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Clock, weather, corners, night, friend colors and frame of the widget

package app.zaxor.patches.locket.widget

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourceXml
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_SYSTEM_TOOLS
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.LOCKET_WIDGET_ACTION_RECEIVER_NAME
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.shared.PatchOptionId
import app.zaxor.patches.locket.shared.applyPatchDefaultInMainApplication
import app.zaxor.patches.locket.shared.ensureReceiverWithAction
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication

/** The files of `resources/locket/widget` and where they go in the app. */
internal val WIDGET_RESOURCES = mapOf(
    "zaxor_widget.xml" to "res/layout/zaxor_widget.xml",
    "zaxor_widget_shade.xml" to "res/drawable/zaxor_widget_shade.xml",
)

private object WidgetResourceAnchor

internal fun widgetResource(name: String) =
    WidgetResourceAnchor::class.java.getResourceAsStream("/locket/widget/$name")

/**
 * Adds the layout that `LocketWidgetStyle` wraps around Locket's widget. A clock that runs by itself (`TextClock`)
 * can only come from a layout of the app; a picture of the time would stand still between two widget updates.
 */
internal val widgetLayoutPatch = patch(
    description = "Adds the layout with the clock, the border and the frame around Locket's home-screen widget.",
) {
    execute {
        for ((name, path) in WIDGET_RESOURCES) {
            val source = widgetResource(name) ?: throw PatchException("Missing bundled widget file: $name")
            val target = resourceFile(path)
            target.parentFile?.mkdirs()
            source.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        }
    }
}

/**
 * Attachment: shares the hook of [cleanMinimalWidgetPatch] before `AppWidgetManager.updateAppWidget`
 * (`LocketWidgetStyle.wrap`). Mechanism: Locket's finished widget goes into the layout of [widgetLayoutPatch], where
 * the launcher draws the clock, the border and the corners; the receiver redraws it when the night begins or ends.
 */
@Suppress("unused")
val widgetStylePatch = patch(
    name = "Widget clock, weather, corners, night & friend colors",
    description = "Puts a running clock, the real weather, round corners, a night dimmer, a border color for each friend and your own frame on the home-screen widget. [Toggle in Settings: Live]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_SYSTEM_TOOLS)

    dependsOn(
        spoofFirebaseCertPatch,
        locketSettingsMenuPatch,
        cleanMinimalWidgetPatch,
        vipWidgetStudioPatch,
        widgetLayoutPatch,
    )

    val widgetClock by booleanOption(
        key = "widgetClock",
        default = true,
        title = "Clock and weather on the widget",
        description = "Shows the time, the date and the temperature on the widget (also customizable in Locket Patches settings).",
        required = false,
    )

    val widgetCorner by intOption(
        key = "widgetCorner",
        default = 28,
        values = mapOf("Like the phone's widgets" to 0, "16 dp" to 16, "28 dp (Default)" to 28, "48 dp" to 48),
        title = "Widget corners (dp)",
        description = "How round the widget is, on Android 12 and newer (also customizable in Locket Patches settings).",
        required = false,
    ) { value -> value == null || value in 0..60 }

    execute {
        markFeatureAppliedInMainApplication(PatchFeatureId.WIDGET_STYLE)
        val clock = (widgetClock ?: true).toString()
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_CLOCK, clock)
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_DATE, clock)
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_WEATHER, clock)
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_CORNER_DP, (widgetCorner ?: 28).coerceIn(0, 60).toString())
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_CLOCK_PLACE, "start")
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_NIGHT, "hours")
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_NIGHT_FROM, "22")
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_NIGHT_TO, "6")
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_NIGHT_LEVEL, "45")
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_FRIEND_BORDER, "true")
        applyPatchDefaultInMainApplication(PatchOptionId.WIDGET_BORDER_DP, "4")

        resourceXml("AndroidManifest.xml").use { manifest ->
            val application = manifest.elements("application").firstOrNull()
                ?: throw PatchException("AndroidManifest.xml does not contain an <application> element.")
            application.ensureReceiverWithAction(
                receiverName = LOCKET_WIDGET_ACTION_RECEIVER_NAME,
                actionName = "app.zaxor.extension.locket.WIDGET_RESTYLE",
                exported = false,
            )
        }
    }
}
