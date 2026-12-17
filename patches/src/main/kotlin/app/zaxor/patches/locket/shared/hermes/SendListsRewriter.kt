// patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes/SendListsRewriter.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / Extra cell for saved recipient lists in the send screen's friend row

package app.zaxor.patches.locket.shared.hermes

import app.zaxor.patches.locket.shared.hermes.HbcDocument.Companion.FLAG_HAS_DEBUG_INFO
import app.zaxor.patches.locket.shared.hermes.HbcDocument.Companion.MAX_SMALL_FRAME_SIZE
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL_HEADER_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_CALL_BUILTIN
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_DEFINE_OWN_BY_INDEX
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_JMP_LONG
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_LOAD_CONST_UNDEFINED
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_MOV

/**
 * `HomeFriendsList` is the row of friends under a new photo.
 * - Row: its items are built as `[everyone, ...groups, ...friends]`. Behind that, the item that the extension made
 *   (`RNFBConfigModule[cell]`, JSON) goes to the front. The items and the latest props are kept on `globalThis`.
 * - Tap: the press handler gets the id of the cell. For the added one it sends the selection and the items to the
 *   extension and stops; every other cell runs Locket's own code.
 * - Answer: `CommandChannel` calls `setSelectedFriends` of the kept props, see [Wave5Stage1Rewriter].
 */
internal object SendListsRewriter {

    private const val CALL3_OUTGOING_SLOTS = CALL_HEADER_SLOTS + 3

    fun apply(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.SendLists,
    ): RelocationResult {
        val row = RNFBConfigGuardRewriter.findUniqueTarget(
            doc = doc,
            stringIds = stringIds,
            functionName = "HomeFriendsList",
            requiredStrings = listOf("selectedFriends", "setSelectedFriends", "setSelectedGroupId", "friendsMinusHidden"),
        )
        val code = doc.copySlice(row.codeOffset, row.codeSize)
        val pressIds = listOf("scrollToIndex", "viewPosition", "has").map(stringIds::getValue)
        val press = HbcDecoder.collectChildClosures(code, generatorsOnly = false)
            .distinct()
            .map(doc::readFunctionMeta)
            .filter { it.paramCount == 3 && HbcDecoder.containsAllStringRefs(doc, it, pressIds) }
        require(press.size == 1) { "Expected 1 press handler in HomeFriendsList fn#${row.index}, found ${press.size}." }

        val sites = ArrayList<AppliedSite>(2)
        sites.addAll(patchPress(doc, stringIds, press.single(), mutation).sites)
        sites.addAll(patchRow(doc, stringIds, row, code, mutation).sites)
        return RelocationResult(sites)
    }

    private fun patchPress(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        orig: FunctionMeta,
        mutation: HermesMutation.SendLists,
    ): RelocationResult {
        requirePlain(orig)
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        val frame = maxOf(orig.frameSize, 7 + CALL3_OUTGOING_SLOTS)
        // Calls that take their arguments from the end of the frame break when the frame grows.
        require(frame == orig.frameSize || !HbcDecoder.containsStackTopCallOp(origCode)) {
            "Press handler fn#${orig.index} has no room for the list cell."
        }
        require(frame <= MAX_SMALL_FRAME_SIZE) { "Press handler fn#${orig.index} frame $frame exceeds the small header." }
        val cache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(origCode))
        val asm = HbcAssembler(doc, initialReadCacheIndex = cache + 1, initialCapacity = origCode.size + 240)
        val stock = asm.createLabel("listCellStock")
        val done = asm.createLabel("listCellDone")

        asm.loadParam(0, 1)
        asm.loadConstString(1, stringIds.getValue(mutation.cell))
        asm.jStrictNotEqual(0, 1, stock)
        asm.getGlobalObject(3)
        asm.getProp(2, 3, 1, stringIds.getValue(mutation.channel))
        asm.jmpFalse(2, done)
        asm.getProp(2, 2, 1, stringIds.getValue("selectedFriends"))
        asm.getProp(4, 3, 1, stringIds.getValue("HomeFriendsList"))
        asm.newArray(5, 2)
        asm.putOwnByIndex(5, 2, 0)
        asm.putOwnByIndex(5, 4, 1)
        asm.getProp(2, 3, 1, stringIds.getValue("JSON"))
        asm.jmpFalse(2, done)
        asm.getProp(4, 2, 1, stringIds.getValue("stringify"))
        asm.jmpFalse(4, done)
        asm.call2(5, 4, 2, 5)
        asm.loadConstString(6, stringIds.getValue(mutation.channel))
        Wave5Stage1Rewriter.emitVolumeBridgeTaggedPayload(
            asm = asm,
            stringIds = stringIds,
            rTagStr = 6,
            rPayloadStr = 5,
            rMod = 0,
            rTmp0 = 1,
            rTmp1 = 2,
            rTmp2 = 3,
        )
        asm.bind(done)
        asm.loadConstOp(OP_LOAD_CONST_UNDEFINED, 0)
        asm.ret(0)

        asm.bind(stock)
        val prefix = asm.pc
        asm.emitRaw(origCode)
        return HbcRelocator.relocateSmallFunction(
            doc = doc,
            orig = orig,
            newCode = asm.finish(),
            newFrameSize = frame,
            newHighestReadCacheIndex = maxOf(orig.highestReadCacheIndex, asm.highestReadCacheIndex),
            siteLabel = "${mutation.label}:press",
            exceptionHandlerDelta = prefix,
        )
    }

    private fun patchRow(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        orig: FunctionMeta,
        origCode: ByteArray,
        mutation: HermesMutation.SendLists,
    ): RelocationResult {
        requirePlain(orig)
        val (items, behind) = findItems(origCode, orig.index)

        // The spread calls take their arguments from the end of the frame, so the frame keeps its size and the new
        // code uses registers that nobody reads any more at this point.
        val limit = orig.frameSize - CALL3_OUTGOING_SLOTS
        val free = (0 until limit).filter {
            it != items && !HbcDecoder.canReadBeforeWrite(origCode, listOf(behind), it)
        }
        require(free.size >= 5) { "HomeFriendsList fn#${orig.index} has only ${free.size} free registers." }
        val (a, b, c, d, e) = free.takeLast(5)

        val inserted = HbcRelocator.insertAndAdjustJumpsWithMap(
            origCode = origCode,
            insertOff = behind,
            insertedBlock = byteArrayOf(OP_JMP_LONG, 0, 0, 0, 0),
            label = "${mutation.label}:row",
        )
        val cache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(inserted.code))
        val asm = HbcAssembler(doc, initialReadCacheIndex = cache + 1, initialCapacity = inserted.code.size + 280)
        // Every render leaves its props: React keeps the first press handler, which only knows the first selection.
        asm.loadParam(0, 1)
        asm.getGlobalObject(1)
        asm.loadConstString(2, stringIds.getValue(mutation.channel))
        asm.putByVal(1, 2, 0)
        val prefix = asm.pc
        val stub = prefix + inserted.insertedAtPc
        val resume = prefix + inserted.origToNewPc.getValue(behind)
        asm.emitRaw(inserted.code)

        val start = asm.pc
        val config = asm.createLabel("listRowConfig")
        val back = asm.createLabel("listRowBack")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = config, onMissing = back,
        )
        asm.bind(config)
        asm.getProp(d, b, c, stringIds.getValue(mutation.cell)) // the item as JSON; missing while the feature is off
        asm.jmpFalse(d, back)
        asm.getGlobalObject(a)
        asm.getProp(b, a, c, stringIds.getValue("JSON"))
        asm.jmpFalse(b, back)
        asm.getProp(e, b, c, stringIds.getValue("parse"))
        asm.jmpFalse(e, back)
        asm.call2(d, e, b, d)
        asm.jmpFalse(d, back)
        asm.getProp(e, items, c, stringIds.getValue("unshift"))
        asm.jmpFalse(e, back)
        asm.call2(e, e, items, d)
        asm.loadConstString(c, stringIds.getValue("HomeFriendsList"))
        asm.putByVal(a, c, items)
        asm.bind(back)
        val end = asm.pc
        asm.emitByte(OP_JMP_LONG)
        asm.emitI32Le(resume - end)

        val code = asm.finish()
        HbcOpcodes.writeU32Le(code, stub + 1, (start - stub).toLong() and 0xffffffffL)
        return HbcRelocator.relocateSmallFunction(
            doc = doc,
            orig = orig,
            newCode = code,
            newFrameSize = orig.frameSize,
            newHighestReadCacheIndex = maxOf(orig.highestReadCacheIndex, asm.highestReadCacheIndex),
            siteLabel = "${mutation.label}:row",
            exceptionHandlerMap = HbcRelocator.composePcMap(inserted.origToNewPc, delta = prefix),
        )
    }

    /** The register of `[everyone, ...groups, ...friends]` and the place behind its second spread. */
    private fun findItems(code: ByteArray, index: Int): Pair<Int, Int> {
        val spreads = ArrayList<Int>()
        val arrays = HashSet<Int>()
        var items = -1
        var pos = 0
        while (pos < code.size) {
            when (code[pos]) {
                OP_CALL_BUILTIN -> spreads.add(pos)
                OP_DEFINE_OWN_BY_INDEX -> arrays.add(code[pos + 1].toInt() and 0xff)
                // The first argument of the second spread is the array again.
                OP_MOV -> if (spreads.size == 1 && items < 0) items = code[pos + 2].toInt() and 0xff
            }
            pos += HbcOpcodes.stepInstruction(code, pos, code.size)
        }
        require(spreads.size == 2 && items in arrays) {
            "HomeFriendsList fn#$index does not build its items as expected (${spreads.size} spreads)."
        }
        return items to spreads[1] + HbcOpcodes.stepInstruction(code, spreads[1], code.size)
    }

    private fun requirePlain(fn: FunctionMeta) {
        require(!fn.overflowed && (fn.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${fn.index} uses unsupported header or debug flags."
        }
    }
}
