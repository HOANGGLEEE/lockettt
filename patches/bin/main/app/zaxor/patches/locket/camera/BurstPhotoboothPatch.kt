// patches/src/main/kotlin/app/zaxor/patches/locket/camera/BurstPhotoboothPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Live 4-Shot Burst-to-Photobooth Camera Pipeline

package app.zaxor.patches.locket.camera

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.stringOption
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_CAMERA_MEDIA
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.shared.PatchOptionId
import app.zaxor.patches.locket.shared.applyPatchDefaultInMainApplication
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication

internal val VALID_BURST_PHOTOBOOTH_LAYOUTS = setOf("grid_2x2", "strip_4", "polaroid_duo")
internal val VALID_BURST_PHOTOBOOTH_THEMES = setOf("white", "black", "cream", "pink")

/** The painted frames of `LocketBoothPictures`, from `resources/locket/booth` to the app's assets. */
internal val BOOTH_PICTURES = listOf("sinh_nhat", "tot_nghiep", "ban_than", "thu_cung", "di_bien")

/**
 * The handwritings of `LocketBoothArt`: Playwrite VN, Mansalva, Mynerve and Sedgwick Ave from Google Fonts, all under
 * the SIL Open Font License 1.1.
 */
internal val BOOTH_HANDS = listOf("school", "marker", "pen", "brush")
internal const val BOOTH_PICTURE_FOLDER = "assets/zaxor/booth"

private object BoothPictureAnchor

internal fun boothFile(name: String) = BoothPictureAnchor::class.java.getResourceAsStream("/locket/booth/$name")

/**
 * Enables the photobooth on the viewfinder (`LocketBooth`): frames with one to four cells that fill one after
 * the other. Locket's shutter reaches it through the JavaScript self-timer hook of [volumeZoomAndTimerPatch].
 * Also keeps the older collage mode started from the settings, `LocketBurstPhotoboothEngine`, which collects
 * Locket's own photos (mutually exclusive with Dual-Cam PiP & 35mm Half-Frame).
 */
@Suppress("unused")
val burstPhotoboothPatch = patch(
    name = "Live 4-Shot Burst Photobooth Camera",
    description = "Photobooth on the viewfinder: choose one of 30 frames or add your own, press once, and a countdown fills every cell before the finished 1440×1440 photo opens on the review screen. [Toggle in Settings: Live]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_CAMERA_MEDIA)

    dependsOn(
        spoofFirebaseCertPatch,
        locketSettingsMenuPatch,
        liveCameraFiltersPatch,
        proCameraStudioPatch,
        volumeZoomAndTimerPatch,
    )

    val boothButton by booleanOption(
        key = "boothButton",
        default = true,
        title = "Show the photobooth button",
        description = "A button in the lower left corner of the viewfinder that opens the frames (also customizable in Locket Patches settings).",
        required = false,
    )

    val boothTimerSec by intOption(
        key = "boothTimerSec",
        default = 3,
        values = mapOf("Off" to 0, "3 s (Default)" to 3, "5 s" to 5, "10 s" to 10),
        title = "Photobooth countdown (seconds)",
        description = "Seconds before each photo; 0 takes one photo per press (also customizable in Locket Patches settings).",
        required = false,
    ) { value -> value == null || value in 0..10 }

    val defaultLayout by stringOption(
        key = "defaultLayout",
        default = "grid_2x2",
        values = mapOf(
            "2×2 Grid (4 shots — Default)" to "grid_2x2",
            "4-Photo Film Strip (4 shots)" to "strip_4",
            "Polaroid Duo (2 shots)" to "polaroid_duo",
        ),
        title = "Default Live Burst layout",
        description = "Collage layout auto-composed when armed live burst completes.",
        required = false,
    ) { value -> value in VALID_BURST_PHOTOBOOTH_LAYOUTS }

    val defaultTheme by stringOption(
        key = "defaultTheme",
        default = "white",
        values = mapOf(
            "Classic White (Default)" to "white",
            "Darkroom Black" to "black",
            "Cream Film" to "cream",
            "Pastel Pink" to "pink",
        ),
        title = "Default Live Burst frame palette",
        description = "Border color used for auto-composed live Photobooth collages.",
        required = false,
    ) { value -> value in VALID_BURST_PHOTOBOOTH_THEMES }

    execute {
        val resolvedLayout = defaultLayout ?: "grid_2x2"
        if (resolvedLayout !in VALID_BURST_PHOTOBOOTH_LAYOUTS) {
            throw PatchException("defaultLayout must be one of $VALID_BURST_PHOTOBOOTH_LAYOUTS (got '$resolvedLayout').")
        }
        val resolvedTheme = defaultTheme ?: "white"
        if (resolvedTheme !in VALID_BURST_PHOTOBOOTH_THEMES) {
            throw PatchException("defaultTheme must be one of $VALID_BURST_PHOTOBOOTH_THEMES (got '$resolvedTheme').")
        }

        for (name in BOOTH_PICTURES.map { "$it.webp" } + BOOTH_HANDS.map { "$it.ttf" }) {
            val source = boothFile(name) ?: throw PatchException("Missing bundled photobooth file: $name")
            val target = resourceFile("$BOOTH_PICTURE_FOLDER/$name")
            target.parentFile?.mkdirs()
            source.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        }

        markFeatureAppliedInMainApplication(PatchFeatureId.BURST_PHOTOBOOTH_LIVE)
        applyPatchDefaultInMainApplication(PatchOptionId.BURST_PHOTOBOOTH_LAYOUT, resolvedLayout)
        applyPatchDefaultInMainApplication(PatchOptionId.BURST_PHOTOBOOTH_THEME, resolvedTheme)
        applyPatchDefaultInMainApplication(PatchOptionId.BOOTH_QUICK_BUTTON, (boothButton ?: true).toString())
        applyPatchDefaultInMainApplication(PatchOptionId.BOOTH_TIMER_SEC, (boothTimerSec ?: 3).coerceIn(0, 10).toString())
    }
}
