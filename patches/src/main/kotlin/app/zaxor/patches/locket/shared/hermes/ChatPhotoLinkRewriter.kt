// patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes/ChatPhotoLinkRewriter.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / A photo sent to exactly one friend also becomes a chat message

package app.zaxor.patches.locket.shared.hermes

import app.zaxor.patches.locket.shared.hermes.HbcDocument.Companion.FLAG_HAS_DEBUG_INFO
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL2_OUTGOING_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL_HEADER_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_CALL2
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_JMP_LONG
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_LOAD_FROM_ENVIRONMENT
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_RESUME_GENERATOR
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_START_GENERATOR

/**
 * Locket's chat has no picture messages: a message is text plus, at most, the id of the Locket it answers
 * (`sendChatMessageV2({msg, receiver_uid, moment_uid, client_token})`). So the closest thing to a picture in a
 * conversation is a message that points at a Locket of one's own.
 *
 * `_createAndPostMoment` posts every new photo or video. Behind the server's answer this adds: when the post went
 * to exactly one friend and not to a group, send that friend a message that points at the new Locket, with the
 * caption as its text. The server's answer to that message goes to the extension, which tells the user.
 *
 * The message is not sent at once: version 1.65.47 did that and the server refused it, so the request now waits
 * ([HermesMutation.ChatPhotoLink.delayKey], milliseconds, published by the extension) until the new Locket has had
 * time to reach the friend. Nothing in the bundle can be added as a new function, so the waiting part is built from
 * functions that exist: a timer runs `steps.reduce(apply.bind(then), Promise.resolve(request))`, which is
 * `Promise.resolve(request).then(send).then(JSON.stringify, String).then(tag.concat).then(report)`.
 *
 * The extension switches it on by publishing the default text ([HermesMutation.ChatPhotoLink.textKey]) and the
 * start of the message token ([HermesMutation.ChatPhotoLink.tokenKey]) as config values.
 */
internal object ChatPhotoLinkRewriter {

    private const val CALL3_OUTGOING_SLOTS = CALL_HEADER_SLOTS + 3
    private const val SCRATCH_REGISTERS = 7
    private const val TOKEN_TAIL_LENGTH = 12
    private const val SEND_BUTTON_REGISTERS = 3

    /** The global that holds the latest props of the capture and send button; also the name of its send handler. */
    const val SEND_BUTTON_KEY = "onSendPress"
    val SEND_BUTTON_ANCHORS = listOf("onSendPress", "isSendDisabled", "useImperativeHandle", "onCapture")

    /** What the post function keeps in its registers at the place where the answer has arrived. */
    private class Site(
        val insertOff: Int,
        val recipients: Int,
        val caption: Int,
        val response: Int,
        val env: Int,
        val clientSlot: Int,
        val undefined: Int,
    )

    fun apply(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.ChatPhotoLink,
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
        // uses registers below that area which nobody reads any more.
        val limit = orig.frameSize - CALL3_OUTGOING_SLOTS
        val taken = setOf(site.recipients, site.caption, site.response, site.env, site.undefined)
        val free = (0 until limit).filter {
            it !in taken && !HbcDecoder.canReadBeforeWrite(origCode, listOf(site.insertOff), it)
        }
        require(free.size >= SCRATCH_REGISTERS) {
            "Post function fn#${orig.index} has only ${free.size} free registers."
        }
        require(taken.all { it < limit }) { "Post function fn#${orig.index} keeps its values in the call area." }
        val (a, b, c, d, e) = free
        val f = free[5]
        val g = free[6]
        // Once the request is built, the registers of the caption and of the friends are free as well.
        val h = site.caption
        val i = site.recipients
        require(listOf(h, i).none { HbcDecoder.canReadBeforeWrite(origCode, listOf(site.insertOff), it) }) {
            "Post function fn#${orig.index} still reads the caption or the friends after the answer."
        }
        // The first argument of the last call, `postMomentV2(request)`, still sits in its slot.
        val request = orig.frameSize - CALL2_OUTGOING_SLOTS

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
        val back = asm.createLabel("chatPhotoBack")
        fun id(name: String) = stringIds.getValue(name)

        // 1. Exactly one friend, and not a group.
        val noRequest = asm.createLabel("chatPhotoNoRequest")
        asm.jmpFalse(site.recipients, back)
        asm.getProp(d, site.recipients, c, id("length"))
        asm.loadConstInt(c, 1)
        asm.jStrictNotEqual(d, c, back)
        asm.jmpFalse(request, noRequest)
        asm.getProp(d, request, c, id("group"))
        asm.jmpTrue(d, back)
        asm.bind(noRequest)

        // 2. The new Locket in the answer: {data: {data: {canonical_uid, md5, group_id}}}.
        asm.jmpFalse(site.response, back)
        asm.getProp(d, site.response, c, id("data"))
        asm.jmpFalse(d, back)
        asm.getProp(d, d, c, id("data"))
        asm.jmpFalse(d, back)
        asm.getProp(e, d, c, id("group_id"))
        asm.jmpTrue(e, back)
        asm.getProp(e, d, c, id("md5"))
        asm.getProp(d, d, c, id("canonical_uid"))
        asm.jmpFalse(d, back) // d = id of the Locket
        val haveTail = asm.createLabel("chatPhotoHaveTail")
        asm.jmpTrue(e, haveTail)
        asm.mov(e, d)
        asm.bind(haveTail) // e = where the end of the token comes from

        // 3. Switched on? The extension publishes the text and the start of the token.
        val config = asm.createLabel("chatPhotoConfig")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = config, onMissing = back,
        )
        asm.bind(config)
        asm.getProp(f, b, c, id(mutation.textKey))
        asm.jmpFalse(f, back)
        asm.getProp(g, b, c, id(mutation.tokenKey))
        asm.jmpFalse(g, back)
        val haveText = asm.createLabel("chatPhotoHaveText")
        asm.jmpTrue(site.caption, haveText)
        asm.mov(site.caption, f)
        asm.bind(haveText) // caption = text of the message

        // 4. Token: the published start plus twelve characters that belong to this photo.
        asm.getProp(a, e, c, id("slice"))
        asm.jmpFalse(a, back)
        asm.loadConstInt(c, 0)
        asm.loadConstInt(f, TOKEN_TAIL_LENGTH)
        asm.call3(e, a, e, c, f)
        asm.add(g, g, e) // g = token

        // 5. The request {msg, receiver_uid, moment_uid, client_token} and how long it has to wait.
        asm.loadConstInt(c, 0)
        asm.getByVal(e, site.recipients, c)
        asm.jmpFalse(e, back)
        asm.getProp(f, b, c, id(mutation.delayKey)) // f = wait in milliseconds; nothing published means no wait
        asm.newObject(b)
        asm.putNewOwnById(b, site.caption, id("msg"))
        asm.putNewOwnById(b, e, id("receiver_uid"))
        asm.putNewOwnById(b, d, id("moment_uid"))
        asm.putNewOwnById(b, g, id("client_token"))
        asm.loadFromEnv(a, site.env, site.clientSlot)
        asm.jmpFalse(a, back)
        asm.getProp(a, a, c, id("sendChatMessageV2"))
        asm.jmpFalse(a, back) // a = send, which Locket calls without a receiver; `then` does the same

        // 6. steps = [[send], [JSON.stringify, String], [tag.concat.bind(tag)], [addListener.bind(module)]]:
        //    what each `then` of the chain gets.
        asm.newArray(g, 4)
        asm.newArray(d, 1)
        asm.putOwnByIndex(d, a, 0)
        asm.putOwnByIndex(g, d, 0)

        asm.getGlobalObject(a)
        asm.getProp(d, a, c, id("JSON"))
        asm.jmpFalse(d, back)
        asm.getProp(d, d, c, id("stringify"))
        asm.jmpFalse(d, back)
        asm.getProp(e, a, c, id("String"))
        asm.jmpFalse(e, back)
        asm.newArray(i, 2)
        asm.putOwnByIndex(i, d, 0)
        asm.putOwnByIndex(i, e, 1)
        asm.putOwnByIndex(g, i, 1)

        asm.loadConstString(d, id("locket"))
        asm.loadConstString(e, id(":"))
        asm.add(d, d, e)
        asm.loadConstString(i, id(mutation.tag))
        asm.add(d, d, i)
        asm.add(d, d, e) // d = "locket:<tag>:"
        asm.getProp(e, d, c, id("concat"))
        asm.getProp(i, e, c, id("bind"))
        asm.call2(e, i, e, d)
        asm.newArray(i, 1)
        asm.putOwnByIndex(i, e, 0)
        asm.putOwnByIndex(g, i, 2)

        emitLoadBridgeModule(asm, stringIds, module = d, global = a, tmp = e, key = c, onMissing = back)
        asm.getProp(e, d, c, id("addListener"))
        asm.jmpFalse(e, back)
        asm.getProp(i, e, c, id("bind"))
        asm.call2(e, i, e, d)
        asm.newArray(i, 1)
        asm.putOwnByIndex(i, e, 0)
        asm.putOwnByIndex(g, i, 3)

        // 7. chain = Function.prototype.apply.bind(Promise.prototype.then): chain(promise, [f, g]) is
        //    promise.then(f, g). `reduce` hands it the promise so far and the next entry of the steps.
        asm.getGlobalObject(a)
        asm.getProp(d, a, c, id("Promise"))
        asm.jmpFalse(d, back)
        asm.getProp(e, d, c, id("prototype"))
        asm.jmpFalse(e, back)
        asm.getProp(e, e, c, id("then"))
        asm.jmpFalse(e, back)
        asm.getProp(i, a, c, id("Function"))
        asm.jmpFalse(i, back)
        asm.getProp(i, i, c, id("prototype"))
        asm.jmpFalse(i, back)
        asm.getProp(i, i, c, id("apply"))
        asm.jmpFalse(i, back)
        asm.getProp(h, i, c, id("bind"))
        asm.call2(e, h, i, e) // e = chain

        asm.getProp(i, d, c, id("resolve"))
        asm.jmpFalse(i, back)
        asm.call2(i, i, d, b) // i = Promise.resolve(request)

        // 8. later = Array.prototype.reduce.bind(steps, chain).bind(undefined, start); setTimeout(later, wait)
        asm.getProp(d, a, c, id("Array"))
        asm.jmpFalse(d, back)
        asm.getProp(d, d, c, id("prototype"))
        asm.jmpFalse(d, back)
        asm.getProp(d, d, c, id("reduce"))
        asm.jmpFalse(d, back)
        asm.getProp(h, d, c, id("bind"))
        asm.call3(d, h, d, g, e)
        asm.getProp(h, d, c, id("bind"))
        asm.call3(d, h, d, site.undefined, i) // d = later
        asm.getProp(e, a, c, id("setTimeout"))
        asm.jmpFalse(e, back)
        asm.call3(e, e, site.undefined, d, f)

        asm.bind(back)
        val end = asm.pc
        asm.emitByte(OP_JMP_LONG)
        asm.emitI32Le(resume - end)

        val code = asm.finish()
        HbcOpcodes.writeU32Le(code, stub + 1, (start - stub).toLong() and 0xffffffffL)
        val message = HbcRelocator.relocateSmallFunction(
            doc = doc,
            orig = orig,
            newCode = code,
            newFrameSize = orig.frameSize,
            newHighestReadCacheIndex = maxOf(orig.highestReadCacheIndex, asm.highestReadCacheIndex),
            siteLabel = mutation.label,
            exceptionHandlerMap = inserted.origToNewPc,
        )
        return RelocationResult(message.sites + keepSendButton(doc, stringIds, mutation).sites)
    }

    /**
     * The round button under the viewfinder takes the photo and, on the review screen, sends it: there its `mode`
     * is "send" and `onSendPress` is the page's own send handler (Locket calls it without arguments from the tap
     * gesture). Every render leaves the button's props on `globalThis["onSendPress"]`, so that the command channel
     * can tell which of the two the button is, and press send for the camera button of a direct chat
     * (`Wave5Stage1Rewriter`, command "route").
     */
    private fun keepSendButton(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.ChatPhotoLink,
    ): RelocationResult {
        val anchors = SEND_BUTTON_ANCHORS.map(stringIds::getValue)
        val candidates = doc.functionsNamed(stringIds.getValue("")).filter {
            it.paramCount == 3 && HbcDecoder.containsAllStringRefs(doc, it, anchors)
        }
        require(candidates.size == 1) { "Expected 1 capture and send button, found ${candidates.size}." }
        val orig = candidates.single()
        require(!orig.overflowed && (orig.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${orig.index} uses unsupported header or debug flags."
        }
        require(orig.frameSize >= SEND_BUTTON_REGISTERS) { "fn#${orig.index} has a frame of ${orig.frameSize}." }
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        val baseCache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(origCode)) + 1
        val asm = HbcAssembler(doc, initialReadCacheIndex = baseCache, initialCapacity = origCode.size + 32)
        // Nothing has been put into the registers yet, the function's own code fills them before it reads them.
        asm.loadParam(0, 1) // props
        asm.getGlobalObject(1)
        asm.loadConstString(2, stringIds.getValue(SEND_BUTTON_KEY))
        asm.putByVal(1, 2, 0)
        val prefix = asm.pc
        asm.emitRaw(origCode)
        return HbcRelocator.relocateSmallFunction(
            doc = doc,
            orig = orig,
            newCode = asm.finish(),
            newFrameSize = orig.frameSize,
            newHighestReadCacheIndex = maxOf(orig.highestReadCacheIndex, asm.highestReadCacheIndex),
            siteLabel = "${mutation.label}:sendButton",
            exceptionHandlerDelta = prefix,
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

    private fun findSite(code: ByteArray, stringIds: Map<String, Int>, index: Int): Site {
        require(code.isNotEmpty() && code[0] == OP_START_GENERATOR) { "fn#$index is not a generator body." }
        val recipientsId = stringIds.getValue("recipients")
        val captionId = stringIds.getValue("caption")
        val postId = stringIds.getValue("postMomentV2")

        var recipients = -1
        var caption = -1
        var env = -1
        var slot = -1
        var undefined = -1
        var response = -1
        var insertOff = -1
        var called = false
        var previous = -1
        var pos = 0
        while (pos < code.size && insertOff < 0) {
            val len = HbcOpcodes.stepInstruction(code, pos, code.size)
            val get = HbcDecoder.decodeGetById(code, pos)
            when {
                get != null && get.stringId == recipientsId && !called -> recipients = get.dstReg
                get != null && get.stringId == captionId && !called -> caption = get.dstReg
                get != null && get.stringId == postId -> {
                    // client = environment[slot]; post = client.postMomentV2; answer = post.call(undefined, request)
                    require(previous >= 0 && code[previous] == OP_LOAD_FROM_ENVIRONMENT &&
                        (code[previous + 1].toInt() and 0xff) == get.objReg) {
                        "fn#$index does not take its client from the environment."
                    }
                    env = code[previous + 2].toInt() and 0xff
                    slot = code[previous + 3].toInt() and 0xff
                    val call = pos + len
                    require(call < code.size && code[call] == OP_CALL2 &&
                        (code[call + 2].toInt() and 0xff) == get.dstReg) {
                        "fn#$index does not call postMomentV2 with one argument."
                    }
                    undefined = code[call + 3].toInt() and 0xff
                    called = true
                }
                called && code[pos] == OP_RESUME_GENERATOR -> {
                    response = code[pos + 1].toInt() and 0xff
                    val jump = pos + len
                    require(jump < code.size && HbcOpcodes.isJumpOpcode(code[jump])) {
                        "fn#$index does not check how it was resumed."
                    }
                    insertOff = jump + HbcOpcodes.stepInstruction(code, jump, code.size)
                }
            }
            previous = pos
            pos += len
        }
        require(insertOff in 1 until code.size && recipients >= 0 && caption >= 0) {
            "fn#$index does not post a moment as expected."
        }
        return Site(insertOff, recipients, caption, response, env, slot, undefined)
    }

    /** Leaves `VolumeKeyModule` in [module], or goes to [onMissing]. */
    private fun emitLoadBridgeModule(
        asm: HbcAssembler,
        stringIds: Map<String, Int>,
        module: Int,
        global: Int,
        tmp: Int,
        key: Int,
        onMissing: HbcAssembler.Label,
    ) {
        val moduleId = stringIds.getValue("VolumeKeyModule")
        val tryTurbo = asm.createLabel("chatPhotoTurbo")
        val tryLegacy = asm.createLabel("chatPhotoLegacy")
        val found = asm.createLabel("chatPhotoModule")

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
    }
}
