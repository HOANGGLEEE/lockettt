// patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes/LinkCaptionSeenRewriter.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Shows the extension every link caption that Locket draws

package app.zaxor.patches.locket.shared.hermes

import app.zaxor.patches.locket.shared.hermes.HbcDocument.Companion.FLAG_HAS_DEBUG_INFO
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL2_OUTGOING_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_JMP_LONG
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_STORE_TO_ENVIRONMENT

/**
 * Only the iPhone app can make a link caption, and the server refused the ones this project made
 * ("Malformed request", 2026-12-23). To learn what a real one looks like, `SentOverlayItem` (the component that
 * draws the caption of a Locket somebody sent) hands every caption of the kind `link` to the extension as it
 * is: `"locket:<tag>:" + JSON.stringify(item)`.
 *
 * The extension switches it on through the config value [HermesMutation.LinkCaptionSeen.configKey].
 */
internal object LinkCaptionSeenRewriter {

    private const val SCRATCH_REGISTERS = 5
    private const val MARKER = "Exhaustive check failed for SentOverlayItem item.data.type "

    /** Where the component has read its `item`, and the register that holds it. */
    private class Site(val insertOff: Int, val item: Int)

    fun apply(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.LinkCaptionSeen,
    ): RelocationResult {
        // The component has no name of its own; its error message is what marks it.
        val markerId = stringIds.getValue(MARKER)
        val candidates = doc.functionsNamed(stringIds.getValue(""))
            .filter { HbcDecoder.containsAllStringRefs(doc, it, listOf(markerId)) }
        require(candidates.size == 1) { "Expected 1 SentOverlayItem component, found ${candidates.size}." }
        val orig = candidates.single()
        require(!orig.overflowed && (orig.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${orig.index} uses unsupported header or debug flags."
        }
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        val site = findSite(origCode, stringIds, orig.index)

        // The frame keeps its size; the new code uses registers below the call area that nobody reads any more.
        val limit = orig.frameSize - CALL2_OUTGOING_SLOTS
        val free = (0 until limit).filter {
            it != site.item && !HbcDecoder.canReadBeforeWrite(origCode, listOf(site.insertOff), it)
        }
        require(free.size >= SCRATCH_REGISTERS && site.item < limit) {
            "SentOverlayItem fn#${orig.index} has only ${free.size} free registers."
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
        val back = asm.createLabel("linkSeenBack")
        fun id(name: String) = stringIds.getValue(name)

        val config = asm.createLabel("linkSeenConfig")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = config, onMissing = back,
        )
        asm.bind(config)
        asm.getProp(a, b, c, id(mutation.configKey))
        asm.jmpFalse(a, back)

        // item.data.type === "link"
        asm.jmpFalse(site.item, back)
        asm.getProp(a, site.item, c, id("data"))
        asm.jmpFalse(a, back)
        asm.getProp(a, a, c, id("type"))
        asm.loadConstString(b, id("link"))
        asm.jStrictNotEqual(a, b, back)

        // "locket:<tag>:" + JSON.stringify(item)
        asm.getGlobalObject(a)
        asm.getProp(a, a, c, id("JSON"))
        asm.jmpFalse(a, back)
        asm.getProp(b, a, c, id("stringify"))
        asm.jmpFalse(b, back)
        asm.call2(d, b, a, site.item)
        asm.jmpFalse(d, back)
        asm.loadConstString(a, id("locket"))
        asm.loadConstString(b, id(":"))
        asm.add(a, a, b)
        asm.loadConstString(c, id(mutation.tag))
        asm.add(a, a, c)
        asm.add(a, a, b)
        asm.add(a, a, d)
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
        val tryTurbo = asm.createLabel("linkSeenTurbo")
        val tryLegacy = asm.createLabel("linkSeenLegacy")
        val found = asm.createLabel("linkSeenModule")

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

    /** The component reads `item` from its properties first and keeps it in its environment. */
    private fun findSite(code: ByteArray, stringIds: Map<String, Int>, index: Int): Site {
        val itemId = stringIds.getValue("item")
        var pos = 0
        while (pos < code.size) {
            val len = HbcOpcodes.stepInstruction(code, pos, code.size)
            val get = HbcDecoder.decodeGetById(code, pos)
            if (get != null && get.stringId == itemId) {
                var insertOff = pos + len
                if (insertOff < code.size && code[insertOff] == OP_STORE_TO_ENVIRONMENT &&
                    (code[insertOff + 3].toInt() and 0xff) == get.dstReg) {
                    insertOff += HbcOpcodes.stepInstruction(code, insertOff, code.size)
                }
                require(insertOff < code.size) { "SentOverlayItem fn#$index ends behind its item." }
                return Site(insertOff, get.dstReg)
            }
            pos += len
        }
        throw IllegalArgumentException("SentOverlayItem fn#$index does not read its item.")
    }
}
