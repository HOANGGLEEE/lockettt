// patches/src/main/kotlin/app/zaxor/patches/locket/camera/FasterPhotoFallbackPatch.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Sensor capture priority + live JPEG quality control

package app.zaxor.patches.locket.camera

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.zaxor.patches.locket.network.spoofFirebaseCertPatch
import app.zaxor.patches.locket.settings.locketSettingsMenuPatch
import app.zaxor.patches.locket.shared.Constants.CATEGORY_CAMERA_MEDIA
import app.zaxor.patches.locket.shared.Constants.COMPATIBILITY_LOCKET
import app.zaxor.patches.locket.shared.LOCKET_CAMERA_WARMUP_CLASS
import app.zaxor.patches.locket.shared.LOCKET_INSTANT_REVIEW_CLASS
import app.zaxor.patches.locket.shared.LOCKET_PATCHES_SETTINGS_CLASS
import app.zaxor.patches.locket.shared.LOCKET_PHOTO_SIZE_CLASS
import app.zaxor.patches.locket.shared.LOCKET_SHUTTER_BOOST_CLASS
import app.zaxor.patches.locket.shared.PatchFeatureId
import app.zaxor.patches.locket.shared.PatchOptionId
import app.zaxor.patches.locket.shared.applyPatchDefaultInMainApplication
import app.zaxor.patches.locket.shared.ensurePhotoPipelineHooked
import app.zaxor.patches.locket.shared.indexAfterSuperCall
import app.zaxor.patches.locket.shared.localRegisterCount
import app.zaxor.patches.locket.shared.mainApplicationOnCreateFingerprint
import app.zaxor.patches.locket.shared.markFeatureAppliedInMainApplication
import app.zaxor.patches.locket.shared.smaliRegisterName
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val QUALITY_PRIORITIZATION_CLASS = "Lcom/margelo/nitro/camera/QualityPrioritization;"
private const val PHOTO_OUTPUT_OPTIONS_CLASS = "Lcom/margelo/nitro/camera/PhotoOutputOptions;"
private const val LIFECYCLE_LISTENER_CLASS = "Lcom/facebook/react/bridge/LifecycleEventListener;"
private const val MIRROR_MODE_CLASS = "Lcom/margelo/nitro/camera/MirrorMode;"
internal val VALID_CAPTURE_PRIORITIES = setOf("auto", "quality", "balanced", "speed")
internal val VALID_PHOTO_SIZES = setOf("auto", "max")
internal val VALID_PHOTO_SHARPEN = setOf("off", "light", "medium", "strong")
internal val VALID_SKIN_SMOOTH = setOf("off", "light", "medium", "strong")

private val photoOutputGetQualityFingerprint = Fingerprint(
    definingClass = "Lcom/margelo/nitro/camera/PhotoOutputOptions;",
    name = "getQuality",
    parameters = emptyList(),
    returnType = "D",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
)

private val photoOutputGetPriorityFingerprint = Fingerprint(
    definingClass = "Lcom/margelo/nitro/camera/PhotoOutputOptions;",
    name = "getQualityPrioritization",
    parameters = emptyList(),
    returnType = QUALITY_PRIORITIZATION_CLASS,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
)

/** Builds VisionCamera's CameraX `ImageCapture`; its size selector is skipped when no aspect ratio was set. */
private val photoOutputBuildFingerprint = Fingerprint(
    parameters = listOf("Lcom/margelo/nitro/camera/MirrorMode;", "L"),
    strings = listOf("Photo `quality` is not within 0.0 to 1.0 range! (Received: ", "16:9"),
)

private val visionCameraInitFingerprint = Fingerprint(
    definingClass = "Lcom/margelo/nitro/camera/VisionCamera;",
    name = "<init>",
    parameters = emptyList(),
    returnType = "V",
)

/** camera-pipe's per-frame Camera2 callback; VisionCamera's own callback has different parameter names. */
private val cameraPipeCaptureCompletedFingerprint = Fingerprint(
    name = "onCaptureCompleted",
    parameters = listOf(
        "Landroid/hardware/camera2/CameraCaptureSession;",
        "Landroid/hardware/camera2/CaptureRequest;",
        "Landroid/hardware/camera2/TotalCaptureResult;",
    ),
    returnType = "V",
    strings = listOf("captureSession", "captureRequest", "captureResult"),
)

/** `CapturePipeline.defaultNoFlashCapture(config, captureMode, tasks, continuation)`. */
private val noFlashCaptureFingerprint = Fingerprint(
    parameters = listOf("L", "I", "Ljava/util/List;", "L"),
    returnType = "Ljava/lang/Object;",
    strings = listOf("CapturePipeline#defaultNoFlashCapture: Locking 3A"),
)

/** `CapturePipeline.invokeCaptureTasks(tasks, captureMode, flashMode, flashType, config, continuation)`. */
private val captureTasksFingerprint = Fingerprint(
    parameters = listOf("Ljava/util/List;", "I", "I", "I", "L", "L"),
    returnType = "Ljava/lang/Object;",
    strings = listOf("CapturePipeline#invokeCaptureTasks: tasks = "),
)

private const val TORCH_SETTLE_LOG = "CapturePipeline#torchApplyCapture: Awaiting 3A convergence"

/** `CapturePipeline.torchApplyCapture(config, captureMode, timeLimitNs, tasks, triggerAePrecapture, continuation)`. */
private val torchCaptureFingerprint = Fingerprint(
    parameters = listOf("L", "I", "J", "Ljava/util/List;", "Z", "L"),
    returnType = "Ljava/lang/Object;",
    strings = listOf(TORCH_SETTLE_LOG),
)

/** VisionCamera's viewfinder grab, the first native step of a shutter press on Locket's snapshot route. */
private val takeSnapshotFingerprint = Fingerprint(
    name = "takeSnapshot",
    parameters = emptyList(),
    returnType = "Lcom/margelo/nitro/core/Promise;",
    custom = { _, classDef -> classDef.superclass == "Lcom/margelo/nitro/camera/HybridPreviewViewSpec;" },
)

/** VisionCamera's `CustomLifecycle.setState(Lifecycle.State)`; its class decides when the camera runs. */
private val cameraLifecycleStateFingerprint = Fingerprint(
    parameters = listOf("L"),
    returnType = "V",
    strings = listOf("Switching lifecycle state from "),
)

/**
 * Hooks `PhotoOutputOptions.getQualityPrioritization()` and `getQuality()` so the CameraX capture mode
 * (auto / quality / balanced / ZSL speed, default auto) and JPEG quality (60–100%, default 95%) follow
 * Zaxor Locket Settings. With the feature off both getters return Locket's own values.
 *
 * Auto is quality mode without CameraX's pre-shot focus lock when the viewfinder is already settled.
 * The patch also requests CameraX's provider from `MainActivity.onCreate` so the camera starts sooner.
 * While it is active `captureButtonOnPress` takes sensor photos (see `BypassCaptureMethodTakePhoto`), sized
 * by `LocketPhotoSize` to just cover the upload square. With instant review (default) JavaScript takes the
 * viewfinder grab instead and `LocketInstantReview` replaces it with such a sensor photo. Photos with the flash
 * use the LED as a steady light (see [hookFastFlash]).
 *
 * Inspired by toidicakhia/morphe-app-patches (GPL-3.0), upgraded for single-pass HBC v96 + live Settings.
 */
@Suppress("unused")
val fasterPhotoFallbackPatch = patch(
    name = "Faster photo fallback",
    description = "Chooses automatic (default), quality-first, balanced or speed-first ZSL sensor capture, prepares the camera library during app start and adds a live JPEG quality control (60–100%) on VisionCamera's PhotoOutputOptions. [Toggle in Settings: Live]",
    default = true,
) {
    compatibleWith(COMPATIBILITY_LOCKET)
    category(CATEGORY_CAMERA_MEDIA)

    dependsOn(spoofFirebaseCertPatch, locketSettingsMenuPatch)

    val defaultCameraJpegQuality by intOption(
        key = "defaultCameraJpegQuality",
        default = 95,
        values = mapOf(
            "75% (Fastest / smallest)" to 75,
            "85% (Balanced)" to 85,
            "92% (High quality)" to 92,
            "95% (Default)" to 95,
            "100% (Maximum)" to 100,
        ),
        title = "Default camera JPEG quality (%)",
        description = "Initial live JPEG quality returned by PhotoOutputOptions.getQuality() (60–100%).",
        required = false,
    ) { value -> value != null && value in 60..100 }

    val defaultCapturePriority by stringOption(
        key = "defaultCapturePriority",
        default = "auto",
        values = mapOf(
            "Automatic (Default)" to "auto",
            "Quality (always refocus first)" to "quality",
            "Balanced (Stock)" to "balanced",
            "Speed (zero shutter lag)" to "speed",
        ),
        title = "Default capture priority",
        description = "Initial CameraX capture mode for sensor photos (also customizable in Locket Patches settings).",
        required = false,
    ) { value -> value in VALID_CAPTURE_PRIORITIES }

    val defaultPhotoSize by stringOption(
        key = "defaultPhotoSize",
        default = "auto",
        values = mapOf(
            "Automatic (Default)" to "auto",
            "Largest the sensor offers (Stock)" to "max",
        ),
        title = "Default sensor photo size",
        description = "Automatic uses the smallest 4:3 photo that still fills the upload square (also customizable in Locket Patches settings).",
        required = false,
    ) { value -> value in VALID_PHOTO_SIZES }

    val prepareCameraEarly by booleanOption(
        key = "prepareCameraEarly",
        default = true,
        title = "Prepare camera during app start",
        description = "Starts the CameraX library while Locket is still loading (also customizable in Locket Patches settings).",
        required = false,
    )

    val fastRearFlash by booleanOption(
        key = "fastRearFlash",
        default = true,
        title = "Fast flash on the back camera",
        description = "Lights the LED as soon as the shutter is pressed and takes the photo in its light, instead of the slower metering flash and main flash (also customizable in Locket Patches settings).",
        required = false,
    )

    val photoSharpen by stringOption(
        key = "photoSharpen",
        default = "medium",
        values = mapOf(
            "Off (Stock)" to "off",
            "Light" to "light",
            "Medium (Default)" to "medium",
            "Strong" to "strong",
        ),
        title = "Sharpen photos",
        description = "Gives the photo the crispness the live viewfinder has on the screen (also customizable in Locket Patches settings).",
        required = false,
    ) { value -> value in VALID_PHOTO_SHARPEN }

    val skinSmooth by stringOption(
        key = "skinSmooth",
        default = "off",
        values = mapOf(
            "Off (Default)" to "off",
            "Light" to "light",
            "Medium" to "medium",
            "Strong" to "strong",
        ),
        title = "Smooth skin in selfies",
        description = "Evens out blotchy skin in photos of the front camera and keeps fine detail (also customizable in Locket Patches settings).",
        required = false,
    ) { value -> value in VALID_SKIN_SMOOTH }

    val shutterHaptic by booleanOption(
        key = "shutterHaptic",
        default = true,
        title = "Vibrate at the shutter",
        description = "A short click of the vibration motor when you take a photo (also customizable in Locket Patches settings).",
        required = false,
    )

    val keepSharper by booleanOption(
        key = "keepSharper",
        default = true,
        title = "Keep the sharper picture",
        description = "Swaps in the sensor photo only when it is about as sharp as the viewfinder picture.",
        required = false,
    )

    val instantReview by booleanOption(
        key = "instantReview",
        default = true,
        title = "Show the photo instantly",
        description = "Opens the review with the viewfinder picture and swaps in the sharp sensor photo a moment later; needs the Faster camera shutter patch (also customizable in Locket Patches settings).",
        required = false,
    )

    execute {
        // First, so that a missing hook stops the patch before the feature is marked as applied.
        hookInstantReview()
        hookFastFlash()
        markFeatureAppliedInMainApplication(PatchFeatureId.FASTER_PHOTO_FALLBACK)

        val qualityPct = (defaultCameraJpegQuality ?: 95).coerceIn(60, 100)
        applyPatchDefaultInMainApplication(PatchOptionId.CAMERA_JPEG_QUALITY_PCT, qualityPct.toString())
        applyPatchDefaultInMainApplication(
            PatchOptionId.CAMERA_CAPTURE_PRIORITY,
            defaultCapturePriority?.takeIf { it in VALID_CAPTURE_PRIORITIES } ?: "auto",
        )
        applyPatchDefaultInMainApplication(
            PatchOptionId.CAMERA_PHOTO_SIZE,
            defaultPhotoSize?.takeIf { it in VALID_PHOTO_SIZES } ?: "auto",
        )
        applyPatchDefaultInMainApplication(PatchOptionId.CAMERA_PREWARM, (prepareCameraEarly ?: true).toString())
        applyPatchDefaultInMainApplication(PatchOptionId.CAMERA_INSTANT_REVIEW, (instantReview ?: true).toString())
        applyPatchDefaultInMainApplication(PatchOptionId.CAMERA_KEEP_SHARPER, (keepSharper ?: true).toString())
        applyPatchDefaultInMainApplication(PatchOptionId.CAMERA_SHUTTER_HAPTIC, (shutterHaptic ?: true).toString())
        applyPatchDefaultInMainApplication(
            PatchOptionId.CAMERA_PHOTO_SHARPEN,
            photoSharpen?.takeIf { it in VALID_PHOTO_SHARPEN } ?: "medium",
        )
        applyPatchDefaultInMainApplication(
            PatchOptionId.CAMERA_SKIN_SMOOTH,
            skinSmooth?.takeIf { it in VALID_SKIN_SMOOTH } ?: "off",
        )
        applyPatchDefaultInMainApplication(PatchOptionId.REAR_FLASH_FAST, (fastRearFlash ?: true).toString())

        val getQualityMethod = photoOutputGetQualityFingerprint.method
        if (getQualityMethod.localRegisterCount() < 2) {
            throw PatchException(
                "PhotoOutputOptions.getQuality() needs >= 2 local registers for live JPEG quality hook.",
            )
        }
        getQualityMethod.addInstructionsWithLabels(
            0,
            """
                invoke-static {}, $LOCKET_PATCHES_SETTINGS_CLASS->isCameraFallbackJpegQualityOverridden()Z
                move-result v0
                if-eqz v0, :zaxor_stock_photo_quality
                invoke-static {}, $LOCKET_PATCHES_SETTINGS_CLASS->getCameraFallbackJpegQuality()D
                move-result-wide v0
                return-wide v0
                :zaxor_stock_photo_quality
            """.trimIndent(),
        )

        val getPriorityMethod = photoOutputGetPriorityFingerprint.method
        val returnIndex = getPriorityMethod.instructions.withIndex()
            .singleOrNull { it.value.opcode == Opcode.RETURN_OBJECT }?.index
            ?: throw PatchException("Expected one return-object in PhotoOutputOptions.getQualityPrioritization().")
        val register = getPriorityMethod.smaliRegisterName(
            (getPriorityMethod.instructions[returnIndex] as OneRegisterInstruction).registerA,
        )
        getPriorityMethod.addInstructions(
            returnIndex,
            """
                invoke-static { $register }, $LOCKET_PATCHES_SETTINGS_CLASS->resolveCapturePriority(Ljava/lang/Object;)Ljava/lang/Object;
                move-result-object $register
                check-cast $register, $QUALITY_PRIORITIZATION_CLASS
            """.trimIndent(),
        )

        hookEarlyCameraStart()
        hookAutomaticCapture()
        hookPhotoSize()
    }
}

/** Supplies the missing aspect ratio so VisionCamera's size filter runs, then reorders what it returns. */
internal fun hookPhotoSize() {
    val buildMethod = photoOutputBuildFingerprint.method
    val insns = buildMethod.instructions
    val ratioResultIndex = (0 until insns.size - 2).firstOrNull { i ->
        val ref = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
        val moved = insns[i + 1]
        val branch = insns[i + 2]
        ref != null && ref.returnType == "Ljava/lang/String;" && ref.parameterTypes.isEmpty() &&
            moved.opcode == Opcode.MOVE_RESULT_OBJECT && branch.opcode == Opcode.IF_EQZ &&
            (moved as OneRegisterInstruction).registerA == (branch as OneRegisterInstruction).registerA
    }?.plus(1) ?: throw PatchException("Could not find the aspect ratio check in VisionCamera's photo output.")
    val ratioRegister = buildMethod.smaliRegisterName((insns[ratioResultIndex] as OneRegisterInstruction).registerA)

    val photoOutputClass = mutableClassDefBy(buildMethod.definingClass)
    val filterMethod = photoOutputClass.methods.singleOrNull { method ->
        method.returnType == "Ljava/util/List;" && method.implementation != null &&
            method.instructions.any { insn ->
                val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
                ref != null && ref.definingClass == PHOTO_OUTPUT_OPTIONS_CLASS && ref.name == "getTargetResolution"
            }
    } ?: throw PatchException("Could not find the photo size filter in ${buildMethod.definingClass}.")
    val returnIndex = filterMethod.instructions.withIndex()
        .singleOrNull { it.value.opcode == Opcode.RETURN_OBJECT }?.index
        ?: throw PatchException("Expected one return-object in VisionCamera's photo size filter.")
    val listRegister = filterMethod.smaliRegisterName(
        (filterMethod.instructions[returnIndex] as OneRegisterInstruction).registerA,
    )

    buildMethod.addInstructions(
        ratioResultIndex + 1,
        """
            invoke-static/range { $ratioRegister .. $ratioRegister }, $LOCKET_PHOTO_SIZE_CLASS->resolveAspectRatio(Ljava/lang/String;)Ljava/lang/String;
            move-result-object $ratioRegister
        """.trimIndent(),
    )
    filterMethod.addInstructions(
        returnIndex,
        """
            invoke-static/range { $listRegister .. $listRegister }, $LOCKET_PHOTO_SIZE_CLASS->preferPhotoSizes(Ljava/util/List;)Ljava/util/List;
            move-result-object $listRegister
        """.trimIndent(),
    )
}

/** Passes the obfuscated `ProcessCameraProvider.getInstance(Context)` that VisionCamera calls to the extension. */
internal fun hookEarlyCameraStart() {
    val getInstanceCall = visionCameraInitFingerprint.method.instructions.firstNotNullOfOrNull { insn ->
        ((insn as? ReferenceInstruction)?.reference as? MethodReference)?.takeIf {
            insn.opcode == Opcode.INVOKE_VIRTUAL &&
                it.parameterTypes.map(CharSequence::toString) == listOf("Landroid/content/Context;")
        }
    } ?: throw PatchException("Could not find the CameraX provider request in VisionCamera.<init>.")
    val companionField = visionCameraInitFingerprint.method.instructions.firstNotNullOfOrNull { insn ->
        ((insn as? ReferenceInstruction)?.reference as? FieldReference)?.takeIf {
            insn.opcode == Opcode.SGET_OBJECT && it.type == getInstanceCall.definingClass
        }
    } ?: throw PatchException("Could not find the CameraX provider companion in VisionCamera.<init>.")
    val providerSpec = listOf(
        companionField.definingClass.removePrefix("L").removeSuffix(";").replace('/', '.'),
        companionField.name,
        getInstanceCall.name,
    ).joinToString("|")
    val appOnCreate = mainApplicationOnCreateFingerprint.method
    if (appOnCreate.localRegisterCount() < 1) {
        throw PatchException("MainApplication.onCreate has no spare local register for the camera warm-up config.")
    }
    appOnCreate.addInstructions(
        appOnCreate.indexAfterSuperCall("onCreate"),
        """
            const-string v0, "$providerSpec"
            invoke-static { v0 }, $LOCKET_CAMERA_WARMUP_CLASS->configure(Ljava/lang/String;)V
        """.trimIndent(),
    )
}

/** Watches focus, exposure and white balance on every frame, then picks the capture mode per shot. */
internal fun hookAutomaticCapture() {
    cameraPipeCaptureCompletedFingerprint.method.addInstructions(
        0,
        "invoke-static/range { p3 .. p3 }, $LOCKET_SHUTTER_BOOST_CLASS->onFrameResult(Landroid/hardware/camera2/TotalCaptureResult;)V",
    )
    val noFlashCaptureMethod = noFlashCaptureFingerprint.method
    if (AccessFlags.STATIC.isSet(noFlashCaptureMethod.accessFlags) || noFlashCaptureMethod.localRegisterCount() < 1) {
        throw PatchException("Unexpected shape of CapturePipeline.defaultNoFlashCapture.")
    }
    // Index 0 also runs when the coroutine resumes; the mode is only read on the first pass.
    noFlashCaptureMethod.addInstructions(
        0,
        """
            invoke-static/range { p2 .. p2 }, $LOCKET_SHUTTER_BOOST_CLASS->resolveShotMode(I)I
            move-result v0
            move/from16 p2, v0
        """.trimIndent(),
    )
}

private val Instruction.methodReference
    get() = (this as? ReferenceInstruction)?.reference as? MethodReference

private val Instruction.fieldReference
    get() = (this as? ReferenceInstruction)?.reference as? FieldReference

private val Instruction.stringConstant
    get() = ((this as? ReferenceInstruction)?.reference as? StringReference)?.string

private fun MutableMethod.calls(target: MethodReference) = instructions.withIndex().filter { (_, insn) ->
    insn.methodReference?.let { it.definingClass == target.definingClass && it.name == target.name &&
        it.parameterTypes.map(CharSequence::toString) == target.parameterTypes.map(CharSequence::toString) } == true
}

/**
 * Takes a sensor photo along with the viewfinder grab (see `LocketInstantReview`). Every place is located before
 * the first edit, so an app update that moves one of them leaves the app untouched.
 */
internal fun hookInstantReview() {
    val takeSnapshot = takeSnapshotFingerprint.method

    // The photo output learns its CameraX ImageCapture in a static (self, imageCapture, mirrorMode) lambda body.
    val attachMethod = mutableClassDefBy(photoOutputBuildFingerprint.method.definingClass).methods.singleOrNull { m ->
        AccessFlags.STATIC.isSet(m.accessFlags) && m.returnType == "Lkotlin/Unit;" &&
            m.parameterTypes.size == 3 && m.parameterTypes[0].toString() == m.definingClass &&
            m.parameterTypes[2].toString() == MIRROR_MODE_CLASS &&
            m.instructions.any { it.opcode == Opcode.IPUT_OBJECT }
    } ?: throw PatchException("Could not find where VisionCamera's photo output is attached.")

    val (updateMethod, wantedIndex) = findCameraWantedCheck()
    val wantedRegister = updateMethod.smaliRegisterName(
        (updateMethod.instructions[wantedIndex] as TwoRegisterInstruction).registerA,
    )
    val (captureMethod, modeCheckIndex, modeRegister) = findCaptureModeCheck()

    ensurePhotoPipelineHooked()
    takeSnapshot.addInstructions(0, "invoke-static {}, $LOCKET_INSTANT_REVIEW_CLASS->onSnapshotRequested()V")
    attachMethod.addInstructions(
        0,
        "invoke-static/range { p0 .. p0 }, $LOCKET_INSTANT_REVIEW_CLASS->onPhotoOutputAttached(Ljava/lang/Object;)V",
    )
    updateMethod.addInstructions(
        wantedIndex + 1,
        """
            invoke-static { p0, $wantedRegister }, $LOCKET_INSTANT_REVIEW_CLASS->keepCameraOpen(Ljava/lang/Object;Z)Z
            move-result $wantedRegister
        """.trimIndent(),
    )
    captureMethod.addInstructions(
        modeCheckIndex,
        """
            invoke-static/range { $modeRegister .. $modeRegister }, $LOCKET_SHUTTER_BOOST_CLASS->resolveShotMode(I)I
            move-result $modeRegister
        """.trimIndent(),
    )
}

/**
 * For a photo with the flash CameraX fires a metering flash, waits for it and then fires the real one.
 * `LocketShutterBoost` makes it light the LED steadily instead and take the photo as soon as the exposure has
 * settled in that light. Every place is located before the first edit.
 */
internal fun hookFastFlash() {
    val tasksMethod = captureTasksFingerprint.method
    val torchMethod = torchCaptureFingerprint.method
    if (AccessFlags.STATIC.isSet(tasksMethod.accessFlags) || tasksMethod.localRegisterCount() < 1 ||
        AccessFlags.STATIC.isSet(torchMethod.accessFlags) || torchMethod.localRegisterCount() < 2
    ) {
        throw PatchException("Unexpected shape of CapturePipeline's flash methods.")
    }

    // The settle test is the lambda loaded right behind the log line of the wait.
    val torchInsns = torchMethod.instructions.toList()
    val settleClass = torchInsns.drop(torchInsns.indexOfFirst { it.stringConstant == TORCH_SETTLE_LOG } + 1)
        .firstOrNull { it.opcode == Opcode.SGET_OBJECT }?.fieldReference?.type
        ?: throw PatchException("Could not find CapturePipeline's settle test for the torch.")
    val settleMethod = mutableClassDefBy(settleClass).methods.singleOrNull { m ->
        m.returnType == "Ljava/lang/Boolean;" && m.parameterTypes.size == 1 && m.implementation != null
    } ?: throw PatchException("Unexpected shape of $settleClass.")
    val settleInsns = settleMethod.instructions.toList()
    val resultIndex = (0 until settleInsns.size - 1).singleOrNull { i ->
        settleInsns[i].opcode == Opcode.INVOKE_STATIC && settleInsns[i].methodReference?.returnType == "Z" &&
            settleInsns[i + 1].opcode == Opcode.MOVE_RESULT
    }?.plus(1) ?: throw PatchException("Could not find the settled check in $settleClass.")
    val resultRegister = settleMethod.smaliRegisterName(
        (settleInsns[resultIndex] as OneRegisterInstruction).registerA,
    )

    // Index 0 also runs when these coroutines resume; they then go on with the values they stored before.
    tasksMethod.addInstructions(
        0,
        """
            invoke-static/range { p3 .. p4 }, $LOCKET_SHUTTER_BOOST_CLASS->resolveFlashType(II)I
            move-result v0
            move/from16 p4, v0
        """.trimIndent(),
    )
    torchMethod.addInstructions(
        0,
        """
            invoke-static/range { p2 .. p2 }, $LOCKET_SHUTTER_BOOST_CLASS->resolveTorchShotMode(I)I
            move-result v0
            move/from16 p2, v0
            invoke-static/range { p3 .. p4 }, $LOCKET_SHUTTER_BOOST_CLASS->resolveTorchSettleLimit(J)J
            move-result-wide v0
            move-wide/from16 p3, v0
            invoke-static/range { p6 .. p6 }, $LOCKET_SHUTTER_BOOST_CLASS->resolveTorchPrecapture(Z)Z
            move-result v0
            move/from16 p6, v0
        """.trimIndent(),
    )
    settleMethod.addInstructions(
        resultIndex + 1,
        """
            invoke-static/range { $resultRegister .. $resultRegister }, $LOCKET_SHUTTER_BOOST_CLASS->confirmTorchSettled(Z)Z
            move-result $resultRegister
        """.trimIndent(),
    )
}

/** Finds `if (isActive) RESUMED else CREATED`, the branch for "app in front", and the index of its field read. */
private fun findCameraWantedCheck(): Pair<MutableMethod, Int> {
    val setState = cameraLifecycleStateFingerprint.method
    val lifecycleClass = mutableClassDefBy(setState.definingClass)
    if (LIFECYCLE_LISTENER_CLASS !in lifecycleClass.interfaces) {
        throw PatchException("${lifecycleClass.type} is not VisionCamera's lifecycle.")
    }
    val updateRef = lifecycleClass.methods.firstOrNull { it.name == "onHostResume" && it.parameterTypes.isEmpty() }
        ?.instructions?.mapNotNull { it.methodReference }
        ?.singleOrNull { it.definingClass == lifecycleClass.type && it.parameterTypes.isEmpty() }
        ?: throw PatchException("onHostResume() of VisionCamera's lifecycle no longer only updates its state.")
    val update = lifecycleClass.methods.single { it.name == updateRef.name && it.parameterTypes.isEmpty() }

    val stateInit = mutableClassDefBy(setState.parameterTypes[0].toString()).methods.first { it.name == "<clinit>" }
        .instructions.toList()
    val resumedField = stateInit.drop(stateInit.indexOfFirst { it.stringConstant == "RESUMED" } + 1)
        .firstOrNull { it.opcode == Opcode.SPUT_OBJECT }?.fieldReference?.name
        ?: throw PatchException("Could not find Lifecycle.State.RESUMED.")

    val insns = update.instructions.toList()
    val index = (0 until insns.size - 2).singleOrNull { i ->
        insns[i].opcode == Opcode.IGET_BOOLEAN && insns[i + 1].opcode == Opcode.IF_EQZ &&
            (insns[i] as TwoRegisterInstruction).registerA == (insns[i + 1] as OneRegisterInstruction).registerA &&
            insns[i + 2].opcode == Opcode.SGET_OBJECT && insns[i + 2].fieldReference?.name == resumedField
    } ?: throw PatchException("Could not find where VisionCamera decides to run its camera.")
    return update to index
}

/**
 * `CapturePipeline.defaultCapture` locks focus itself for cameras with an LED and only passes other shots on to
 * `defaultNoFlashCapture`, where [hookAutomaticCapture] sits. Returns the method, the index of its capture mode
 * check for shots without flash and the mode's register. Shots that fire the flash never reach that check.
 */
private fun findCaptureModeCheck(): Triple<MutableMethod, Int, String> {
    val noFlash = noFlashCaptureFingerprint.method
    val capture = mutableClassDefBy(noFlash.definingClass).methods.singleOrNull { m ->
        m.implementation != null && !AccessFlags.STATIC.isSet(m.accessFlags) && m.calls(noFlash).size == 2
    } ?: throw PatchException("Could not find CapturePipeline.defaultCapture.")
    val insns = capture.instructions.toList()
    // if (!flashRequired) { if (captureMode == 0) lock here else defaultNoFlashCapture(config, captureMode, ...) }
    val (modeCheck, mode) = capture.calls(noFlash).mapNotNull { (call, insn) ->
        val register = (insn as? FiveRegisterInstruction)?.registerE ?: return@mapNotNull null
        (call - 1 downTo 1).firstOrNull { i ->
            insns[i].opcode == Opcode.IF_NEZ && (insns[i] as OneRegisterInstruction).registerA == register
        }?.let { it to register }
    }.singleOrNull()?.takeIf { (i, _) ->
        insns[i - 1].opcode == Opcode.IF_NEZ && insns[i + 1].opcode == Opcode.GOTO
    } ?: throw PatchException("Could not find the capture mode check in CapturePipeline.defaultCapture.")
    return Triple(capture, modeCheck, capture.smaliRegisterName(mode))
}
