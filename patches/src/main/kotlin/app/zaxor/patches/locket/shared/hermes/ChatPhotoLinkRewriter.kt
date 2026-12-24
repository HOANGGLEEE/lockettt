// patches/src/main/kotlin/app/zaxor/patches/locket/shared/hermes/ChatPhotoLinkRewriter.kt
// Kotlin / Morphe Patcher (JVM 11, Android API 26) / A photo sent to exactly one friend also becomes a chat message

package app.zaxor.patches.locket.shared.hermes

import app.zaxor.patches.locket.shared.hermes.HbcDocument.Companion.FLAG_HAS_DEBUG_INFO
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL2_OUTGOING_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.CALL_HEADER_SLOTS
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_CALL2
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_DEFINE_OWN_BY_INDEX
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_JMP_LONG
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_LOAD_CONST_UNDEFINED
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_LOAD_FROM_ENVIRONMENT
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_NEW_ARRAY
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_RESUME_GENERATOR
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_RET
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_STORE_TO_ENVIRONMENT
import app.zaxor.patches.locket.shared.hermes.HbcOpcodes.OP_STORE_TO_ENVIRONMENT_L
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
 *
 * A photo without a caption goes into the chat with that default text, the way newer Lockets mark a picture
 * message. Newer Lockets do not show the text; this one would put it into a bubble under every such photo, so
 * [hideDefaultTextBubble] takes that bubble off the screen.
 */
internal object ChatPhotoLinkRewriter {

    private const val CALL3_OUTGOING_SLOTS = CALL_HEADER_SLOTS + 3
    private const val SCRATCH_REGISTERS = 7
    private const val TOKEN_TAIL_LENGTH = 12
    private const val QUEUE_REGISTERS = 2
    private const val BUBBLE_SCRATCH_REGISTERS = 5

    /** The component that draws a message of a direct chat that points at a Locket, and what marks it. */
    const val PHOTO_MESSAGE_FUNCTION = "ReplyMomentMessage"
    val PHOTO_MESSAGE_ANCHORS = listOf("replyMoment", "replyMomentImage", "jsxs", "View", "record", "item")

    /**
     * The global that holds, for every conversation whose screen was drawn, the friend it is with; also the name
     * Locket gives that friend in its own code.
     */
    const val FRIEND_MAP_KEY = "receiverUid"

    /** The screen of a direct chat, and what marks it. */
    const val CHAT_SCREEN = "Conversation"
    val CHAT_SCREEN_ANCHORS = listOf("params", "uid", "members", "find", "useConversations", "messages")
    private const val FRIEND_REGISTERS = 3

    /** What marks the hook that owns Locket's upload queue. */
    val QUEUE_ANCHORS = listOf("addToUploadQueue", "retryUpload", "cancelUpload")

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

        // 2. The new Locket in the answer: {data: {data: {canonical_uid, md5, group_id}}}. An answer without one
        //    is a refusal; it goes to the extension as it is (step 9).
        val refused = asm.createLabel("chatPhotoRefused")
        asm.jmpFalse(site.response, back)
        asm.getProp(d, site.response, c, id("data"))
        asm.jmpFalse(d, refused)
        asm.getProp(d, d, c, id("data"))
        asm.jmpFalse(d, refused)
        asm.getProp(e, d, c, id("group_id"))
        asm.jmpTrue(e, back)
        asm.getProp(e, d, c, id("md5"))
        asm.getProp(d, d, c, id("canonical_uid"))
        asm.jmpFalse(d, refused) // d = id of the Locket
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
        asm.jmp(back)

        // 9. The post to one friend came back without a new Locket: while the feature is on, the extension gets
        //    "locket:postMomentV2:" + JSON.stringify(answer), the server's own words about a post with a token.
        asm.bind(refused)
        val refusedConfig = asm.createLabel("chatPhotoRefusedConfig")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = refusedConfig,
            onMissing = back,
        )
        asm.bind(refusedConfig)
        asm.getProp(f, b, c, id(mutation.textKey))
        asm.jmpFalse(f, back)
        asm.getGlobalObject(a)
        asm.getProp(d, a, c, id("JSON"))
        asm.jmpFalse(d, back)
        asm.getProp(e, d, c, id("stringify"))
        asm.jmpFalse(e, back)
        asm.call2(g, e, d, site.response)
        asm.jmpFalse(g, back)
        asm.loadConstString(f, id("postMomentV2"))
        Wave5Stage1Rewriter.emitVolumeBridgeTaggedPayload(
            asm = asm, stringIds = stringIds, rTagStr = f, rPayloadStr = g, rMod = a, rTmp0 = b, rTmp1 = d,
            rTmp2 = e,
        )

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
        return RelocationResult(
            message.sites + keepUploadQueue(doc, stringIds, mutation).sites +
                keepChatFriend(doc, stringIds, mutation).sites +
                hideDefaultTextBubble(doc, stringIds, mutation).sites,
        )
    }

    /** Where `ReplyMomentMessage` puts the picture and the bubble of the text together. */
    private class BubbleSite(
        val insertOff: Int,
        val bubble: Int,
        val env: Int,
        val jsxSlot: Int,
        val viewSlot: Int,
    )

    /**
     * In a direct chat `ReplyMomentMessage` draws a message that points at a Locket as that Locket's picture with
     * the text of the message in a bubble below it: `jsxs(View, {style: styles.replyMoment, children: [picture,
     * bubble]})`. Right before that element is built this adds
     *
     * ```
     * item = props.record.item
     * if (item.body === config[textKey] && !item.reactions.length)
     *     bubble = jsx(View, {style: {display: "none"}, children: bubble})
     * ```
     *
     * so a photo that was sent into the chat without a caption shows as the photo alone, as newer Lockets show
     * it. The bubble stays in the tree (its `ref` and its layout callback keep working, a long press on the
     * picture measures it), it only takes no room and is not drawn. With a reaction on the message the bubble
     * stays visible, because the reaction hangs on it. While the feature is off nothing is published under
     * [HermesMutation.ChatPhotoLink.textKey] and every bubble is drawn as before.
     */
    private fun hideDefaultTextBubble(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.ChatPhotoLink,
    ): RelocationResult {
        val orig = RNFBConfigGuardRewriter.findUniqueTarget(
            doc = doc,
            stringIds = stringIds,
            functionName = PHOTO_MESSAGE_FUNCTION,
            requiredStrings = PHOTO_MESSAGE_ANCHORS,
        )
        require(!orig.overflowed && (orig.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${orig.index} uses unsupported header or debug flags."
        }
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        val site = findBubbleSite(origCode, stringIds, orig.index)

        val limit = orig.frameSize - CALL3_OUTGOING_SLOTS
        require(site.bubble < limit && site.env < limit) {
            "fn#${orig.index} keeps the bubble or its environment in the call area."
        }
        val free = (0 until limit).filter {
            it != site.bubble && it != site.env &&
                !HbcDecoder.canReadBeforeWrite(origCode, listOf(site.insertOff), it)
        }
        require(free.size >= BUBBLE_SCRATCH_REGISTERS) {
            "fn#${orig.index} has only ${free.size} free registers where the bubble is placed."
        }
        val (a, b, c, d, e) = free.takeLast(BUBBLE_SCRATCH_REGISTERS)

        val inserted = HbcRelocator.insertAndAdjustJumpsWithMap(
            origCode = origCode,
            insertOff = site.insertOff,
            insertedBlock = byteArrayOf(OP_JMP_LONG, 0, 0, 0, 0),
            label = "${mutation.label}:bubble",
        )
        val cache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(inserted.code))
        val asm = HbcAssembler(doc, initialReadCacheIndex = cache + 1, initialCapacity = inserted.code.size + 512)
        val stub = inserted.insertedAtPc
        val resume = inserted.origToNewPc.getValue(site.insertOff)
        asm.emitRaw(inserted.code)

        val start = asm.pc
        val back = asm.createLabel("chatPhotoBubbleBack")
        fun id(name: String) = stringIds.getValue(name)

        // 1. The message: its text, and no reaction on it.
        asm.loadParam(d, 1)
        asm.jmpFalse(d, back)
        asm.getProp(d, d, c, id("record"))
        asm.jmpFalse(d, back)
        asm.getProp(d, d, c, id("item"))
        asm.jmpFalse(d, back)
        asm.getProp(e, d, c, id("body"))
        asm.jmpFalse(e, back)
        val noReaction = asm.createLabel("chatPhotoBubbleNoReaction")
        asm.getProp(d, d, c, id("reactions"))
        asm.jmpFalse(d, noReaction)
        asm.getProp(d, d, c, id("length"))
        asm.jmpTrue(d, back)
        asm.bind(noReaction)

        // 2. Switched on, and the text is the default text?
        val config = asm.createLabel("chatPhotoBubbleConfig")
        RNFBConfigGuardRewriter.emitLoadConfigObject(
            asm = asm, doc = doc, stringIds = stringIds, r0 = a, r1 = b, r2 = c, onLoaded = config, onMissing = back,
        )
        asm.bind(config)
        asm.getProp(d, b, c, id(mutation.textKey))
        asm.jmpFalse(d, back)
        asm.jStrictNotEqual(e, d, back)

        // 3. bubble = jsx(View, {style: {display: "none"}, children: bubble}); the keys go in by value, which
        //    works for every kind of string.
        asm.loadFromEnv(a, site.env, site.jsxSlot)
        asm.jmpFalse(a, back)
        asm.getProp(d, a, c, id("jsx"))
        asm.jmpFalse(d, back) // d = jsx
        asm.loadFromEnv(a, site.env, site.viewSlot)
        asm.jmpFalse(a, back)
        asm.getProp(e, a, c, id("View"))
        asm.jmpFalse(e, back) // e = View
        asm.newObject(a)
        asm.loadConstString(c, id("display"))
        asm.loadConstString(b, id("none"))
        asm.putByVal(a, c, b) // a = {display: "none"}
        asm.newObject(b)
        asm.loadConstString(c, id("style"))
        asm.putByVal(b, c, a)
        asm.loadConstString(c, id("children"))
        asm.putByVal(b, c, site.bubble) // b = the props
        asm.loadConstOp(OP_LOAD_CONST_UNDEFINED, a)
        asm.call3(site.bubble, d, a, e, b)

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
            siteLabel = "${mutation.label}:bubble",
            exceptionHandlerMap = inserted.origToNewPc,
        )
    }

    /**
     * The element is built as
     *
     * ```
     * module = environment[jsxSlot]          <- the new code goes in behind this instruction
     * jsxs = module.jsxs
     * module = environment[viewSlot]; View = module.View
     * props = {}; props.style = styles.replyMoment
     * children = [picture, bubble]
     * ```
     *
     * The place is inside the block that builds the element, so no jump lands on it, and the environment is still
     * in its register there.
     */
    private fun findBubbleSite(code: ByteArray, stringIds: Map<String, Int>, index: Int): BubbleSite {
        val styleId = stringIds.getValue("replyMoment")
        val jsxsId = stringIds.getValue("jsxs")
        val viewId = stringIds.getValue("View")

        val starts = ArrayList<Int>()
        var pos = 0
        while (pos < code.size) {
            starts.add(pos)
            pos += HbcOpcodes.stepInstruction(code, pos, code.size)
        }
        val styles = starts.indices.filter { HbcDecoder.decodeGetById(code, starts[it])?.stringId == styleId }
        require(styles.size == 1) { "fn#$index reads the style of a photo message ${styles.size} times." }
        val style = styles.single()

        // Backwards: the nearest `module.jsxs` and, between it and the style, `module.View`.
        fun moduleRead(at: Int, nameId: Int): LoadEnvMatch? {
            val get = HbcDecoder.decodeGetById(code, starts[at]) ?: return null
            if (get.stringId != nameId || at == 0) return null
            val load = HbcDecoder.decodeLoadFromEnvironment(code, starts[at - 1]) ?: return null
            return load.takeIf { it.dstReg == get.objReg }
        }
        val jsxsAt = (style - 1 downTo 1).firstOrNull { moduleRead(it, jsxsId) != null }
        requireNotNull(jsxsAt) { "fn#$index does not build its photo message with jsxs." }
        val jsxs = moduleRead(jsxsAt, jsxsId)!!
        val view = (jsxsAt + 1 until style).firstNotNullOfOrNull { moduleRead(it, viewId) }
        requireNotNull(view) { "fn#$index does not build its photo message from a View." }
        require(view.envReg == jsxs.envReg) { "fn#$index takes jsxs and View from different environments." }

        // Forwards: children = [picture, bubble].
        val arrayAt = (style + 1 until minOf(style + 6, starts.size)).firstOrNull { code[starts[it]] == OP_NEW_ARRAY }
        requireNotNull(arrayAt) { "fn#$index does not put the picture and the bubble into an array." }
        require(arrayAt + 2 < starts.size) { "fn#$index ends behind the array of its photo message." }
        val array = code[starts[arrayAt] + 1].toInt() and 0xff
        fun element(at: Int, slot: Int): Int {
            val p = starts[at]
            require(code[p] == OP_DEFINE_OWN_BY_INDEX && (code[p + 1].toInt() and 0xff) == array &&
                (code[p + 3].toInt() and 0xff) == slot) {
                "fn#$index does not fill the array of its photo message as expected."
            }
            return code[p + 2].toInt() and 0xff
        }
        val picture = element(arrayAt + 1, 0)
        val bubble = element(arrayAt + 2, 1)
        require(picture != bubble) { "fn#$index uses one register for the picture and the bubble." }

        val insertOff = starts[jsxsAt]
        require(!HbcDecoder.hasBranchIntoRange(code, insertOff, insertOff + 1)) {
            "fn#$index jumps to the place where the bubble is hidden."
        }
        // Between the place and the array nothing may write the bubble's register again.
        for (at in jsxsAt..arrayAt) {
            val access = HbcOpcodes.instructionRegAccess(code, starts[at], code.size)
            require(bubble !in access.writes) { "fn#$index writes the bubble again before it is placed." }
        }
        return BubbleSite(insertOff, bubble, jsxs.envReg, jsxs.slot, view.slot)
    }

    /**
     * `useUploadQueueManager()` returns `{addToUploadQueue, retryUpload, cancelUpload}`, the way into Locket's own
     * upload queue; the send button of the camera page calls `addToUploadQueue`. Right before the hook returns,
     * what it returns is left on `globalThis["useUploadQueueManager"]`, so the command channel can call the
     * function of the latest render for the camera button of a direct chat (`Wave5Stage1Rewriter`, command
     * "addToUploadQueue").
     */
    private fun keepUploadQueue(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.ChatPhotoLink,
    ): RelocationResult {
        val orig = RNFBConfigGuardRewriter.findUniqueTarget(
            doc = doc,
            stringIds = stringIds,
            functionName = Wave5Stage1Rewriter.QUEUE_HOOK,
            requiredStrings = QUEUE_ANCHORS,
        )
        require(!orig.overflowed && (orig.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${orig.index} uses unsupported header or debug flags."
        }
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        // The hook has one way out, at its end: `return result`.
        var last = 0
        var returns = 0
        var pos = 0
        while (pos < origCode.size) {
            last = pos
            if (origCode[pos] == OP_RET) returns++
            pos += HbcOpcodes.stepInstruction(origCode, pos, origCode.size)
        }
        require(origCode[last] == OP_RET && returns == 1) {
            "fn#${orig.index} does not end with its only return ($returns returns)."
        }
        val result = origCode[last + 1].toInt() and 0xff
        require(orig.frameSize >= QUEUE_REGISTERS + 1) { "fn#${orig.index} has a frame of ${orig.frameSize}." }
        // Nothing is read after the return, so any two other registers will do.
        val (a, b) = (0 until orig.frameSize).filter { it != result }.take(QUEUE_REGISTERS)

        val baseCache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(origCode)) + 1
        val block = HbcAssembler(doc, initialReadCacheIndex = baseCache, initialCapacity = 32)
        block.getGlobalObject(a)
        block.loadConstString(b, stringIds.getValue(Wave5Stage1Rewriter.QUEUE_HOOK))
        block.putByVal(a, b, result)
        // Both ends of the hook, the remembered result and the new one, jump to the return: they must pass here.
        val inserted = HbcRelocator.insertAndAdjustJumpsWithMap(
            origCode = origCode,
            insertOff = last,
            insertedBlock = block.finish(),
            label = "${mutation.label}:uploadQueue",
            redirectTargetsAtInsertOff = true,
        )
        return HbcRelocator.relocateSmallFunction(
            doc = doc,
            orig = orig,
            newCode = inserted.code,
            newFrameSize = orig.frameSize,
            newHighestReadCacheIndex = maxOf(orig.highestReadCacheIndex, block.highestReadCacheIndex),
            siteLabel = "${mutation.label}:uploadQueue",
            exceptionHandlerMap = inserted.origToNewPc,
        )
    }

    /** Where the screen of a direct chat has worked out the friend its conversation is with. */
    private class FriendSite(val insertOff: Int, val conversation: Int, val friend: Int)

    /**
     * The screen of a direct chat is opened with the id of the conversation (`route.params.uid`), which is not the
     * id of the friend: the screen finds the friend as the member of the conversation that is not oneself,
     * `conversations[uid].members.find(member => member !== authUserId)`, and keeps it for its own use. A photo
     * has to go to the friend. Up to 1.65.63 the camera button of a chat took the conversation's id for the
     * friend's, and the server refused every such post ("Moment couldn't be sent", 2026-12-24).
     *
     * Right where the screen has the friend, this adds `globalThis["receiverUid"][conversation] = friend` (the
     * object is made when it is not there yet), so that the command "route" can name the friend of the chat that
     * is open (`Wave5Stage1Rewriter`).
     */
    private fun keepChatFriend(
        doc: HbcDocument,
        stringIds: Map<String, Int>,
        mutation: HermesMutation.ChatPhotoLink,
    ): RelocationResult {
        val orig = RNFBConfigGuardRewriter.findUniqueTarget(
            doc = doc,
            stringIds = stringIds,
            functionName = CHAT_SCREEN,
            requiredStrings = CHAT_SCREEN_ANCHORS,
        )
        require(!orig.overflowed && (orig.flags and FLAG_HAS_DEBUG_INFO) == 0) {
            "fn#${orig.index} uses unsupported header or debug flags."
        }
        val origCode = doc.copySlice(orig.codeOffset, orig.codeSize)
        val site = findFriendSite(origCode, stringIds, orig.index)
        val free = (0 until orig.frameSize).filter {
            it != site.conversation && it != site.friend &&
                !HbcDecoder.canReadBeforeWrite(origCode, listOf(site.insertOff), it)
        }
        require(free.size >= FRIEND_REGISTERS) {
            "fn#${orig.index} has only ${free.size} free registers where the friend is known."
        }
        val (a, b, c) = free.takeLast(FRIEND_REGISTERS)

        // The place is where two ways meet (the remembered friend and the newly found one): both must pass.
        val inserted = HbcRelocator.insertAndAdjustJumpsWithMap(
            origCode = origCode,
            insertOff = site.insertOff,
            insertedBlock = byteArrayOf(OP_JMP_LONG, 0, 0, 0, 0),
            label = "${mutation.label}:chatFriend",
            redirectTargetsAtInsertOff = true,
        )
        val cache = maxOf(orig.highestReadCacheIndex, HbcDecoder.maxUsedReadCacheIndex(inserted.code))
        val asm = HbcAssembler(doc, initialReadCacheIndex = cache + 1, initialCapacity = inserted.code.size + 64)
        val stub = inserted.insertedAtPc
        val resume = inserted.origToNewPc.getValue(site.insertOff)
        asm.emitRaw(inserted.code)

        val start = asm.pc
        val back = asm.createLabel("chatFriendBack")
        val haveMap = asm.createLabel("chatFriendHaveMap")
        asm.jmpFalse(site.conversation, back)
        asm.jmpFalse(site.friend, back)
        asm.getGlobalObject(a)
        asm.loadConstString(b, stringIds.getValue(FRIEND_MAP_KEY))
        asm.getByVal(c, a, b)
        asm.jmpTrue(c, haveMap)
        asm.newObject(c)
        asm.putByVal(a, b, c)
        asm.bind(haveMap)
        asm.putByVal(c, site.conversation, site.friend)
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
            siteLabel = "${mutation.label}:chatFriend",
            exceptionHandlerMap = inserted.origToNewPc,
        )
    }

    /**
     * The screen reads `route.params.uid` at its start, and later
     *
     * ```
     * members = conversation.members
     * friend = members.find(notMe)        <- remembered between renders, so two ways lead on from here
     * environment[slot] = friend          <- the new code goes in front of this instruction
     * ```
     */
    private fun findFriendSite(code: ByteArray, stringIds: Map<String, Int>, index: Int): FriendSite {
        val paramsId = stringIds.getValue("params")
        val uidId = stringIds.getValue("uid")
        val membersId = stringIds.getValue("members")
        val findId = stringIds.getValue("find")

        val starts = ArrayList<Int>()
        var pos = 0
        while (pos < code.size) {
            starts.add(pos)
            pos += HbcOpcodes.stepInstruction(code, pos, code.size)
        }
        fun get(at: Int) = HbcDecoder.decodeGetById(code, starts[at])

        // conversation = route.params.uid
        val uidAt = (1 until starts.size).firstOrNull {
            val uid = get(it)
            val params = get(it - 1)
            uid != null && params != null && uid.stringId == uidId && params.stringId == paramsId &&
                uid.objReg == params.dstReg
        }
        requireNotNull(uidAt) { "fn#$index does not read the id of its conversation from the route." }
        val conversation = get(uidAt)!!.dstReg

        // members.find(...), then the first store of what was found.
        val findAt = (uidAt + 1 until starts.size).firstOrNull { at ->
            val find = get(at) ?: return@firstOrNull false
            find.stringId == findId && (maxOf(uidAt + 1, at - 40) until at).any {
                val members = get(it)
                members != null && members.stringId == membersId && members.dstReg == find.objReg
            }
        }
        requireNotNull(findAt) { "fn#$index does not look for the other member of its conversation." }
        val storeAt = (findAt + 1 until minOf(findAt + 16, starts.size)).firstOrNull {
            val op = code[starts[it]]
            op == OP_STORE_TO_ENVIRONMENT || op == OP_STORE_TO_ENVIRONMENT_L
        }
        requireNotNull(storeAt) { "fn#$index does not keep the friend of its conversation." }
        val store = starts[storeAt]
        val friend = if (code[store] == OP_STORE_TO_ENVIRONMENT) {
            code[store + 3].toInt() and 0xff
        } else {
            code[store + 4].toInt() and 0xff
        }
        require(friend != conversation) { "fn#$index uses one register for the conversation and the friend." }
        // The id of the conversation must still be in its register where the friend is known.
        for (at in uidAt + 1 until storeAt) {
            val access = HbcOpcodes.instructionRegAccess(code, starts[at], code.size)
            require(conversation !in access.writes) { "fn#$index writes the conversation's register again." }
        }
        return FriendSite(store, conversation, friend)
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
