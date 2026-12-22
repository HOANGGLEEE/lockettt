// patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes/LinkPlayerRewriter.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Link captions tell the extension when their photo is current

package app.zaxor.patches.locket.shared.hermes

import app.zaxor.patches.locket.shared.hermes.HbcDocument.Companion.FLAG_HAS_DEBUG_INFO
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL2_OUTGOING_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_JMP_LONG
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_MOV
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_STORE_TO_ENVIRONMENT

/**
 * `LinkCaptionOverlay` draws a link caption: the name underlined, a tap opens the address. Its `playing` property
 * says whether its photo is the one being looked at (`isFocused` of a History page, `isActive` of a catch-up
 * card). The extension plays a TikTok link in a small card on the photo (`LocketLinkPlayer`), so it has to know
 * both things. Two places report them through the bridge:
 *
 * 1. Every time the caption is drawn: `"locket:<tag>:" + (playing ? "1" : "0") + url`.
 * 2. When the caption leaves the screen (the clean-up of its effect): `"locket:<tag>:0" + url`. Without this a
 *    photo that is closed while it is the current one would never say that it is gone.
 *
 * The extension switches both on through the config value [HermesMutation.LinkPlayer.configKey].
 */
internal object LinkPlayerRewriter {

    private const val SCRATCH_REGISTERS = 5
    private const val CLEANUP_MAX_BYTES = 20
    private const val OP_STORE_NP_TO_ENVIRONMENT: Byte = 0x2c

    /** Where the caption knows its address, and the registers and the environment slot that hold what we need. */
    private class Site(val insertOff: Int, val playing: Int, val url: Int, val urlSlot: Int)

    fun apply(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.LinkPlayer,
    ): RelocationResult {
        val component = RNFBConfigGuardRewriter.findUniqueTarget(
            doc = doc,
            stringIds = stringIds,
            functionName = "LinkCaptionOverlay",
            requiredStrings = listOf("linkCaptionData", "onTappedOverlay", "playing", "url"),
        )
        require(!component.overflowed && (component.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${component.index} uses unsupported header or debug flags."
        }
        val code = doc.copySlice(component.codeOffset, component.codeSize)
        val site = findSite(code, stringIds, component.index)
        // Found before anything moves: the clean-up is a closure of the effect, which is a closure of the caption.
        val cleanupIndex = findCleanup(doc, code, component.index)

        val drawn = reportWhenDrawn(doc, stringIds, mutation, component, code, site)
        val gone = reportWhenGone(doc, stringIds, mutation, doc.readFunctionMeta(cleanupIndex), site.urlSlot)
        return RelocationResult(sites = drawn.sites + gone.sites)
    }

    private fun reportWhenDrawn(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.LinkPlayer,
        orig: FunctionMeta,
        origCode: ByteArray,
        site: Site,
    ): RelocationResult {
        // The frame keeps its size; the new code uses registers below the call area that nobody reads any more.
        val limit = orig.frameSize - CALL2_OUTGOING_SLOTS
        val free = (0 until limit).filter {
            it != site.playing && it != site.url &&
                !HbcDecoder.canReadBeforeWrite(origCode, listOf(site.insertOff), it)
        }
        require(free.size >= SCRATCH_REGISTERS) {
            "LinkCaptionOverlay fn#${orig.index} has only ${free.size} free registers."
        }
        require(site.playing < limit && site.url < limit) {
            "LinkCaptionOverlay fn#${orig.index} keeps its values in the call area."
        }
        val (a, b, c, d, e) = free

        val inserted = HbcRelocator.insertAndAdjustJumpsWithMap(
            origCode = origCode,
            insertOff = site.insertOff,
            insertedBlock = byteArrayOf(OP_JMP_LONG, 0, 0, 0, 0),
            label = mutation.label,
        )
        val cache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(inserted.code))
        val asm = HbcAssembler(doc, initialReadCacheIndex = cache + 1, initialCapacity = inserted.code.size + 512)
        val stub = inserted.insertedAtPc
        val resume = inserted.origToNewPc.getValue(site.insertOff)
        asm.emitRaw(inserted.code)

        val start = asm.pc
        val back = asm.createLabel("linkPlayerBack")
        fun id(name: String) = stringIds.getValue(name)

        val config = asm.createLabel("linkPlayerConfig")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = config, onMissing = back,
        )
        asm.bind(config)
        asm.getProp(a, b, c, id(mutation.configKey))
        asm.jmpFalse(a, back)
        asm.jmpFalse(site.url, back)

        emitPrefix(asm, stringIds, mutation, dst = a, tmp1 = b, tmp2 = c)
        val current = asm.createLabel("linkPlayerCurrent")
        asm.loadConstString(c, id("1"))
        asm.jmpTrue(site.playing, current)
        asm.loadConstString(c, id("0"))
        asm.bind(current)
        asm.add(a, a, c)
        asm.add(a, a, site.url) // a = "locket:<tag>:" + flag + url
        emitSend(asm, stringIds, message = a, module = b, global = c, tmp = d, key = e, onMissing = back)

        asm.bind(back)
        val end = asm.pc
        asm.emitByte(OP_JMP_LONG)
        asm.emitI32Le(resume - end)

        val newCode = asm.finish()
        HbcOpcodes.writeU32Le(newCode, stub + 1, (start - stub).toLong() and 0xffffffffL)
        return HbcRelocator.relocateSmallFunction(
            doc = doc,
            orig = orig,
            newCode = newCode,
            newFrameSize = orig.frameSize,
            newHighestReadCacheIndex = maxOf(orig.highestReadCacheIndex, asm.highestReadCacheIndex),
            siteLabel = mutation.label,
            exceptionHandlerMap = inserted.origToNewPc,
        )
    }

    /** The clean-up only sets a flag; the report goes in front of it. It makes no calls, so its frame may grow. */
    private fun reportWhenGone(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.LinkPlayer,
        orig: FunctionMeta,
        urlSlot: Int,
    ): RelocationResult {
        require(!orig.overflowed && (orig.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${orig.index} uses unsupported header or debug flags."
        }
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        val first = orig.frameSize // registers of its own, above the ones the clean-up uses
        val (a, b, c, d, e) = List(SCRATCH_REGISTERS) { first + it }
        val newFrameSize = first + SCRATCH_REGISTERS + CALL2_OUTGOING_SLOTS

        val asm = HbcAssembler(
            doc,
            initialReadCacheIndex = orig.highestReadCacheIndex + 1,
            initialCapacity = origCode.size + 512,
        )
        val rest = asm.createLabel("linkPlayerRest")
        fun id(name: String) = stringIds.getValue(name)

        val config = asm.createLabel("linkPlayerGoneConfig")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = config, onMissing = rest,
        )
        asm.bind(config)
        asm.getProp(a, b, c, id(mutation.configKey))
        asm.jmpFalse(a, rest)
        // Environment 0 belongs to the effect, environment 1 to the caption, which keeps its address there.
        asm.getEnvironment(d, 1)
        asm.loadFromEnv(d, d, urlSlot)
        asm.jmpFalse(d, rest)
        emitPrefix(asm, stringIds, mutation, dst = a, tmp1 = b, tmp2 = c)
        asm.loadConstString(c, id("0"))
        asm.add(a, a, c)
        asm.add(a, a, d)
        emitSend(asm, stringIds, message = a, module = b, global = c, tmp = d, key = e, onMissing = rest)
        asm.bind(rest)
        asm.emitRaw(origCode)

        return HbcRelocator.relocateSmallFunction(
            doc = doc,
            orig = orig,
            newCode = asm.finish(),
            newFrameSize = newFrameSize,
            newHighestReadCacheIndex = maxOf(orig.highestReadCacheIndex, asm.highestReadCacheIndex),
            siteLabel = mutation.label,
        )
    }

    /** Leaves `"locket:<tag>:"` in [dst]. */
    private fun emitPrefix(
        asm: HbcAssembler,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.LinkPlayer,
        dst: Int,
        tmp1: Int,
        tmp2: Int,
    ) {
        asm.loadConstString(dst, stringIds.getValue("locket"))
        asm.loadConstString(tmp1, stringIds.getValue(":"))
        asm.add(dst, dst, tmp1)
        asm.loadConstString(tmp2, stringIds.getValue(mutation.tag))
        asm.add(dst, dst, tmp2)
        asm.add(dst, dst, tmp1)
    }

    /** `VolumeKeyModule.addListener(message)`, or on to [onMissing] when the module is not there. */
    private fun emitSend(
        asm: HbcAssembler,
        stringIds: Map<String, Int>,
        message: Int,
        module: Int,
        global: Int,
        tmp: Int,
        key: Int,
        onMissing: HbcAssembler.Label,
    ) {
        val moduleId = stringIds.getValue("VolumeKeyModule")
        val tryTurbo = asm.createLabel("linkPlayerTurbo")
        val tryLegacy = asm.createLabel("linkPlayerLegacy")
        val found = asm.createLabel("linkPlayerModule")

        asm.getGlobalObject(global)
        stringIds["NativeModules"]?.let {
            asm.getProp(tmp, global, key, it)
            asm.jmpFalse(tmp, tryTurbo)
            asm.getProp(module, tmp, key, moduleId)
            asm.jmpTrue(module, found)
        }
        asm.bind(tryTurbo)
        stringIds["__turboModuleProxy"]?.let {
            asm.getProp(tmp, global, key, it)
            asm.jmpFalse(tmp, tryLegacy)
            asm.loadConstString(key, moduleId)
            asm.call2(module, tmp, global, key)
            asm.jmpTrue(module, found)
        }
        asm.bind(tryLegacy)
        stringIds["nativeModuleProxy"]?.let {
            asm.getProp(tmp, global, key, it)
            asm.jmpFalse(tmp, onMissing)
            asm.getProp(module, tmp, key, moduleId)
            asm.jmpTrue(module, found)
        }
        asm.jmp(onMissing)
        asm.bind(found)
        asm.getProp(tmp, module, key, stringIds.getValue("addListener"))
        asm.jmpFalse(tmp, onMissing)
        asm.call2(tmp, tmp, module, message)
    }

    /**
     * The caption reads `playing` (a missing value counts as true: `LoadConstTrue x; JStrictEqual; Mov x, raw`),
     * then `url`, and stores the address in its environment for the effect. The report goes behind that store.
     */
    private fun findSite(code: ByteArray, stringIds: Map<String, Int>, index: Int): Site {
        val playingId = stringIds.getValue("playing")
        val urlId = stringIds.getValue("url")
        var raw = -1
        var playing = -1
        var url = -1
        var slot = -1
        var insertOff = -1
        var pos = 0
        while (pos < code.size && insertOff < 0) {
            val len = HbcOpcodes.stepInstruction(code, pos, code.size)
            val get = HbcDecoder.decodeGetById(code, pos)
            when {
                get != null && get.stringId == playingId && raw < 0 -> raw = get.dstReg
                raw >= 0 && playing < 0 && code[pos] == OP_MOV && (code[pos + 2].toInt() and 0xff) == raw ->
                    playing = code[pos + 1].toInt() and 0xff
                get != null && get.stringId == urlId && playing >= 0 && url < 0 -> url = get.dstReg
                url >= 0 && code[pos] == OP_STORE_TO_ENVIRONMENT && (code[pos + 3].toInt() and 0xff) == url -> {
                    slot = code[pos + 2].toInt() and 0xff
                    insertOff = pos + len
                }
            }
            pos += len
        }
        require(insertOff in 1 until code.size && playing >= 0 && url >= 0 && slot >= 0 && playing != url) {
            "LinkCaptionOverlay fn#$index does not read playing and url as expected."
        }
        return Site(insertOff, playing, url, slot)
    }

    private fun findCleanup(doc: HbcDocument, componentCode: ByteArray, index: Int): Int {
        val found = HbcDecoder.collectChildClosures(componentCode, generatorsOnly = null).distinct()
            .flatMap { child ->
                val meta = doc.readFunctionMeta(child)
                HbcDecoder.collectChildClosures(doc.copySlice(meta.codeOffset, meta.codeSize), generatorsOnly = false)
            }
            .distinct()
            .filter { candidate ->
                val meta = doc.readFunctionMeta(candidate)
                val body = doc.copySlice(meta.codeOffset, meta.codeSize)
                meta.codeSize <= CLEANUP_MAX_BYTES && storesToEnvironment(body) &&
                    HbcDecoder.collectChildClosures(body, generatorsOnly = null).isEmpty()
            }
        require(found.size == 1) { "Expected 1 clean-up of the effect in fn#$index, found ${found.size}." }
        return found.single()
    }

    private fun storesToEnvironment(code: ByteArray): Boolean {
        var pos = 0
        while (pos < code.size) {
            if (code[pos] == OP_STORE_TO_ENVIRONMENT || code[pos] == OP_STORE_NP_TO_ENVIRONMENT) return true
            pos += HbcOpcodes.stepInstruction(code, pos, code.size)
        }
        return false
    }
}
