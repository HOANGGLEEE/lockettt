// patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes/LinkCaptionRewriter.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / A link pasted into the caption is sent as a link caption

package app.zaxor.patches.locket.shared.hermes

import app.zaxor.patches.locket.shared.hermes.HbcDocument.Companion.FLAG_HAS_DEBUG_INFO
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL_HEADER_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_JMP_LONG
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_LOAD_CONST_UNDEFINED
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_START_GENERATOR

/**
 * Locket has a caption of the kind `link`: `{type: "link", text: <name>, payload: {url}}` with the overlay id
 * `caption:link`. This version of Locket shows one (`LinkCaptionOverlay`: the name underlined, a tap opens the
 * address) and the iPhone app shows a card that plays the linked video, but the Android app has no way to make
 * one.
 *
 * `_createAndPostMoment` posts every new photo or video. In front of the request this adds: when the caption is
 * a normal text caption and has an address in it (`http://...` or `https://...`), the caption that goes to the
 * server becomes a link caption. The address is the link, the rest of the text is its name; with no other text
 * the name is the host of the address. The plain `caption` of the request is left out, the way Locket leaves it
 * out for every caption that is not plain text.
 *
 * The objects that arrive here can be frozen (they come out of the upload queue), so nothing is changed in
 * place: the overlay is copied through JSON and the list is built anew.
 *
 * The extension switches it on through the config value [HermesMutation.LinkCaption.configKey].
 */
internal object LinkCaptionRewriter {

    private const val CALL3_OUTGOING_SLOTS = CALL_HEADER_SLOTS + 3
    private const val SCRATCH_REGISTERS = 5
    private const val SHORTEST_SCHEME_END = 4 // "http://".indexOf("://")

    /** Where the post function has read its arguments, and the registers of the two it changes. */
    private class Site(val insertOff: Int, val overlays: Int, val caption: Int)

    fun apply(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.LinkCaption,
    ): RelocationResult {
        val wrapper = RNFBConfigGuardRewriter.findUniqueTarget(
            doc = doc,
            stringIds = stringIds,
            functionName = "_createAndPostMoment",
            requiredStrings = listOf("apply"),
        )
        val orig = generatorBody(doc, wrapper)
        require(!orig.overflowed && (orig.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${orig.index} uses unsupported header or debug flags."
        }
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        val site = findSite(origCode, stringIds, orig.index)

        // Calls put their arguments at the end of the frame, so the frame keeps its size and the new code only
        // uses registers below that area which nobody reads any more: five of them, hence the copy through JSON
        // (three registers) instead of Object.assign (four).
        val limit = orig.frameSize - CALL3_OUTGOING_SLOTS
        val free = (0 until limit).filter {
            it != site.overlays && it != site.caption &&
                !HbcDecoder.canReadBeforeWrite(origCode, listOf(site.insertOff), it)
        }
        require(free.size >= SCRATCH_REGISTERS) {
            "Post function fn#${orig.index} has only ${free.size} free registers for the link caption."
        }
        require(site.overlays < limit && site.caption < limit) {
            "Post function fn#${orig.index} keeps its caption in the call area."
        }
        val (a, b, c, e, f) = free
        val overlays = site.overlays

        val inserted = HbcRelocator.insertAndAdjustJumpsWithMap(
            origCode = origCode,
            insertOff = site.insertOff,
            insertedBlock = byteArrayOf(OP_JMP_LONG, 0, 0, 0, 0),
            label = mutation.label,
        )
        val cache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(inserted.code))
        val asm = HbcAssembler(doc, initialReadCacheIndex = cache + 1, initialCapacity = inserted.code.size + 1024)
        val stub = inserted.insertedAtPc
        val resume = inserted.origToNewPc.getValue(site.insertOff)
        asm.emitRaw(inserted.code)

        val start = asm.pc
        val back = asm.createLabel("linkCaptionBack")
        fun id(name: String) = stringIds.getValue(name)

        // 1. Switched on?
        val config = asm.createLabel("linkCaptionConfig")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = config, onMissing = back,
        )
        asm.bind(config)
        asm.getProp(a, b, c, id(mutation.configKey))
        asm.jmpFalse(a, back)

        // 2. The first overlay is a plain text caption.
        asm.jmpFalse(overlays, back)
        asm.loadConstInt(c, 0)
        asm.getByVal(a, overlays, c)
        asm.jmpFalse(a, back)
        asm.getProp(b, a, c, id("data"))
        asm.jmpFalse(b, back)
        asm.getProp(a, b, c, id("type"))
        asm.loadConstString(c, id("standard"))
        asm.jStrictNotEqual(a, c, back)
        asm.getProp(e, b, c, id("text"))
        asm.jmpFalse(e, back) // e = text of the caption

        // 3. The address: from "http" to the end of that word.
        asm.getProp(f, e, c, id("indexOf"))
        asm.jmpFalse(f, back)
        asm.loadConstString(c, id("http"))
        asm.call2(a, f, e, c)
        asm.loadConstInt(c, 0)
        asm.jLess(a, c, back)
        asm.getProp(f, e, c, id("slice"))
        asm.jmpFalse(f, back)
        asm.call2(b, f, e, a)
        for (separator in listOf("\n", " ")) {
            val from = if (separator == "\n") b else a
            val to = if (separator == "\n") a else b
            asm.getProp(f, from, c, id("split"))
            asm.jmpFalse(f, back)
            asm.loadConstString(c, id(separator))
            asm.call2(to, f, from, c)
            asm.loadConstInt(c, 0)
            asm.getByVal(to, to, c)
            asm.jmpFalse(to, back)
        } // b = address
        asm.getProp(f, b, c, id("indexOf"))
        asm.jmpFalse(f, back)
        asm.loadConstString(c, id("://"))
        asm.call2(a, f, b, c)
        asm.loadConstInt(c, SHORTEST_SCHEME_END)
        asm.jLess(a, c, back)

        // 4. A copy of the overlay that may be changed: JSON.parse(JSON.stringify(overlays[0])).
        asm.getGlobalObject(a)
        asm.getProp(a, a, c, id("JSON"))
        asm.jmpFalse(a, back)
        asm.getProp(e, a, c, id("stringify"))
        asm.jmpFalse(e, back)
        asm.loadConstInt(c, 0)
        asm.getByVal(f, overlays, c)
        asm.call2(f, e, a, f)
        asm.jmpFalse(f, back)
        asm.getProp(e, a, c, id("parse"))
        asm.jmpFalse(e, back)
        asm.call2(e, e, a, f)
        asm.jmpFalse(e, back) // e = the copy

        // 5. The name: the text without the address, or the host when nothing else was written.
        val haveName = asm.createLabel("linkCaptionHaveName")
        asm.getProp(f, e, c, id("data"))
        asm.jmpFalse(f, back)
        asm.getProp(a, f, c, id("text"))
        asm.jmpFalse(a, back)
        asm.getProp(f, a, c, id("replace"))
        asm.jmpFalse(f, back)
        asm.loadConstString(c, id(""))
        asm.call3(a, f, a, b, c)
        asm.getProp(f, a, c, id("trim"))
        asm.jmpFalse(f, back)
        asm.call1(a, f, a)
        asm.jmpTrue(a, haveName)
        asm.getProp(f, b, c, id("split"))
        asm.jmpFalse(f, back)
        asm.loadConstString(c, id("/"))
        asm.call2(f, f, b, c)
        asm.loadConstInt(c, 2)
        asm.getByVal(a, f, c)
        asm.jmpTrue(a, haveName)
        asm.mov(a, b)
        asm.bind(haveName) // a = name

        // 6. The copy becomes a link caption: name, payload {url}, type "link", id "caption:link".
        asm.getProp(f, e, c, id("data"))
        asm.loadConstString(c, id("text"))
        asm.putByVal(f, c, a)
        asm.loadConstString(c, id("alt_text"))
        asm.putByVal(e, c, a)
        asm.newObject(a)
        asm.putNewOwnById(a, b, id("url"))
        asm.loadConstString(c, id("payload"))
        asm.putByVal(f, c, a)
        asm.loadConstString(a, id("link"))
        asm.loadConstString(c, id("type"))
        asm.putByVal(f, c, a)
        asm.loadConstString(a, id("caption"))
        asm.loadConstString(b, id(":"))
        asm.add(a, a, b)
        asm.loadConstString(b, id("link"))
        asm.add(a, a, b)
        asm.loadConstString(c, id("overlay_id"))
        asm.putByVal(e, c, a)

        // 7. overlays = [copy].concat(overlays.slice(1)); no plain caption next to a link caption.
        asm.getProp(a, overlays, c, id("slice"))
        asm.jmpFalse(a, back)
        asm.loadConstInt(c, 1)
        asm.call2(a, a, overlays, c)
        asm.newArray(b, 1)
        asm.putOwnByIndex(b, e, 0)
        asm.getProp(f, b, c, id("concat"))
        asm.jmpFalse(f, back)
        asm.call2(overlays, f, b, a)
        asm.loadConstOp(OP_LOAD_CONST_UNDEFINED, site.caption)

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
            siteLabel = mutation.label,
            exceptionHandlerMap = inserted.origToNewPc,
        )
    }

    /** `_createAndPostMoment` wraps an async function: wrapper -> generator function -> generator body. */
    private fun generatorBody(doc: HbcDocument, wrapper: FunctionMeta): FunctionMeta {
        var fn = wrapper
        repeat(2) {
            val children = HbcDecoder.collectChildClosures(doc.copySlice(fn.codeOffset, fn.codeSize), generatorsOnly = null)
                .distinct()
            require(children.size == 1) { "Expected 1 closure in fn#${fn.index}, found ${children.size}." }
            fn = doc.readFunctionMeta(children.single())
        }
        return fn
    }

    /**
     * The body starts by reading its arguments (`thumbnailUrl`, `md5`, ..., `caption`, `overlays`, `group_id`)
     * into registers. The new code goes behind the last of those reads.
     */
    private fun findSite(code: ByteArray, stringIds: Map<String, Int>, index: Int): Site {
        require(code.isNotEmpty() && code[0] == OP_START_GENERATOR) { "fn#$index is not a generator body." }
        val overlaysId = stringIds.getValue("overlays")
        val captionId = stringIds.getValue("caption")

        var overlays = -1
        var caption = -1
        var source = -1
        var insertOff = -1
        var pos = 0
        while (pos < code.size && insertOff < 0) {
            val len = HbcOpcodes.stepInstruction(code, pos, code.size)
            val get = HbcDecoder.decodeGetById(code, pos)
            when {
                get != null && get.stringId == captionId && overlays < 0 -> {
                    caption = get.dstReg
                    source = get.objReg
                }
                get != null && get.stringId == overlaysId && caption >= 0 && get.objReg == source -> overlays = get.dstReg
                // The first instruction behind the reads from the argument.
                overlays >= 0 && (get == null || get.objReg != source) -> insertOff = pos
            }
            pos += len
        }
        require(insertOff in 1 until code.size && overlays >= 0 && caption >= 0 && overlays != caption) {
            "fn#$index does not read its caption and overlays as expected."
        }
        return Site(insertOff, overlays, caption)
    }
}
