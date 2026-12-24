// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketChatButtonTest.java
// Java / JUnit 4 / The camera button of a direct chat: what Locket reports and what follows from it

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LocketChatButtonTest {

    private static LocketChatButton.Report report(String name, String uid, String... selection) {
        return new LocketChatButton.Report(name, uid, selection == null ? null : Arrays.asList(selection));
    }

    @Test
    public void aDirectChatSaysWhoItIsWith() {
        LocketChatButton.Report chat = LocketChatButton.read(
                "{\"name\":\"Conversation\",\"uid\":\"friend-1\",\"selectedFriends\":[\"__ALL_FRIENDS__\"]}");
        assertNotNull(chat);
        assertTrue(chat.directChat());
        assertEquals("friend-1", chat.uid);
        assertEquals(Collections.singletonList("__ALL_FRIENDS__"), chat.selection);
        // A group chat, the list of chats and the camera page are no direct chat.
        assertFalse(LocketChatButton.read("{\"name\":\"GroupConversation\"}").directChat());
        assertFalse(LocketChatButton.read("{\"name\":\"ConversationList\"}").directChat());
        assertFalse(LocketChatButton.read("{\"name\":\"Home\",\"uid\":\"friend-1\"}").directChat());
        assertFalse(LocketChatButton.read("{\"name\":\"Conversation\",\"uid\":\"\"}").directChat());
    }

    @Test
    public void anAnswerThatSaysNothingIsNoReport() {
        assertNull(LocketChatButton.read(null));
        assertNull(LocketChatButton.read(""));
        assertNull(LocketChatButton.read("undefined"));
        assertNull(LocketChatButton.read("{}"));
        assertNull(LocketChatButton.read("[1,2]"));
        // Without the friends row's props the selection is unknown, which is not the same as empty.
        assertNull(LocketChatButton.read("{\"name\":\"Home\"}").selection);
        assertEquals(0, LocketChatButton.read("{\"name\":\"Home\",\"selectedFriends\":[]}").selection.size());
        // Only ids count.
        assertEquals(Collections.singletonList("a"),
                LocketChatButton.read("{\"name\":\"Home\",\"selectedFriends\":[\"a\",5,null,{}]}").selection);
        assertNull(LocketChatButton.read("{\"name\":\"Conversation\",\"uid\":7}").uid);
    }

    @Test
    public void theFriendStaysChosenOnTheCameraPage() {
        long late = LocketChatButton.SETTLE_MS + 1;
        assertEquals(LocketChatButton.KEEP, LocketChatButton.decide("f", report("Home", null, "f"), late));
        // Locket went back to everyone, after a sent or a discarded photo: choose the friend again.
        assertEquals(LocketChatButton.CHOOSE_AGAIN,
                LocketChatButton.decide("f", report("Home", null, LocketChatButton.ALL_FRIENDS), late));
        assertEquals(LocketChatButton.CHOOSE_AGAIN, LocketChatButton.decide("f", report("Home", null), late));
        // The user picked somebody else, or several: what the row shows is what is sent.
        assertEquals(LocketChatButton.LET_GO, LocketChatButton.decide("f", report("Home", null, "g"), late));
        assertEquals(LocketChatButton.LET_GO, LocketChatButton.decide("f", report("Home", null, "f", "g"), late));
        // Unknown selection: nothing is decided.
        assertEquals(LocketChatButton.WAIT,
                LocketChatButton.decide("f", new LocketChatButton.Report("Home", null, null), late));
        assertEquals(LocketChatButton.WAIT, LocketChatButton.decide(null, report("Home", null, "f"), late));
        assertEquals(LocketChatButton.WAIT, LocketChatButton.decide("f", null, late));
    }

    @Test
    public void goingBackToAChatEndsIt() {
        long late = LocketChatButton.SETTLE_MS + 1;
        // Right after the press the chat is still the focused route.
        assertEquals(LocketChatButton.WAIT, LocketChatButton.decide("f", report("Conversation", "f", "f"), 200));
        assertEquals(LocketChatButton.CANCEL, LocketChatButton.decide("f", report("Conversation", "f", "f"), late));
        assertEquals(LocketChatButton.CANCEL, LocketChatButton.decide("f", report("ConversationList", null, "f"), late));
        assertEquals(LocketChatButton.CANCEL, LocketChatButton.decide("f", report("GroupConversation", null, "f"), late));
        // Any other screen only hides the line.
        assertEquals(LocketChatButton.HIDE, LocketChatButton.decide("f", report("Settings", null, "f"), late));
    }

    @Test
    public void aPostCloseToTheSendIsThePhotoForTheChat() {
        // Locket puts the selection back to everyone when a photo is sent; the post comes close to that.
        assertTrue(LocketChatButton.justSent(1000L, 1000L + 2000L));
        assertTrue(LocketChatButton.justSent(1000L, 1000L + LocketChatButton.SENT_MS));
        // A long upload arrives when the camera may be in use for the chat again: nothing is ended.
        assertFalse(LocketChatButton.justSent(1000L, 1000L + LocketChatButton.SENT_MS + 1));
        // No change of the selection seen yet: the button asks and waits a moment instead of deciding.
        assertFalse(LocketChatButton.justSent(0L, 5000L));
        assertTrue(LocketChatButton.POSTED_MS >= LocketChatButton.ARMED_MS);
    }

    @Test
    public void onlyThePostToThatOneFriendCounts() {
        assertTrue(LocketChatButton.only(Arrays.asList("f"), "f"));
        assertFalse(LocketChatButton.only(Arrays.asList("f", "g"), "f"));
        assertFalse(LocketChatButton.only(Arrays.asList("g"), "f"));
        assertFalse(LocketChatButton.only(Collections.emptyList(), "f"));
        assertFalse(LocketChatButton.only(null, "f"));
        assertFalse(LocketChatButton.only(Arrays.asList("f"), null));
        assertTrue(LocketChatButton.everyone(Collections.emptyList()));
        assertTrue(LocketChatButton.everyone(Arrays.asList(LocketChatButton.ALL_FRIENDS)));
        assertFalse(LocketChatButton.everyone(Arrays.asList("f")));
        assertFalse(LocketChatButton.everyone(null));
        Map<String, Object> data = new HashMap<>();
        List<String> to = Arrays.asList("f");
        data.put("recipients", to);
        Map<String, Object> request = new HashMap<>();
        request.put("data", data);
        assertEquals(to, LocketChatButton.recipients(request));
        assertNull(LocketChatButton.recipients(new HashMap<String, Object>()));
        assertNull(LocketChatButton.recipients(null));
    }

    @Test
    public void theIconSitsInFrontOfTheFirstLetter() {
        // Locket 1.247.3's style sheet at 1 px per dp: bar from 16, field from 40, text 4 further in.
        int textStart = 40 + 4;
        int left = LocketChatButton.iconLeft(textStart, 18, 4, 18);
        assertEquals(22, left);
        assertTrue("inside the bar", left >= LocketChatButton.BAR_LEFT_DP);
        assertTrue("clear of the text", left + 18 <= textStart - 4);
        // A field that starts at the edge of the bar: the icon keeps to the bar.
        assertEquals(18, LocketChatButton.iconLeft(20, 18, 4, 18));
    }

    @Test
    public void theIconFollowsTheLastLineOfAGrownField() {
        // One line: the middle of the field.
        assertEquals(100 + 23, LocketChatButton.iconCentre(100, 46, 1, 10, 0, 25, 0));
        // Three lines of 25 with 10 above the text: the last line runs from 60 to 85 inside the field.
        assertEquals(100 + 10 + 62, LocketChatButton.iconCentre(100, 96, 3, 10, 50, 75, 0));
        // A scrolled field never pushes the icon out of it.
        assertEquals(100, LocketChatButton.iconCentre(100, 96, 3, 10, 50, 75, 400));
        assertEquals(100 + 96, LocketChatButton.iconCentre(100, 96, 9, 10, 400, 425, 0));
        // No layout yet.
        assertEquals(100 + 23, LocketChatButton.iconCentre(100, 46, 2, 10, 0, 0, 0));
    }

    @Test
    public void aLongNameIsCutForTheLine() {
        assertEquals("A Friend", LocketChatButton.shortName("  A Friend "));
        assertEquals("", LocketChatButton.shortName(null));
        String cut = LocketChatButton.shortName("A Friend With A Long Name");
        assertTrue(cut.length() <= LocketChatButton.NAME_LETTERS);
        assertTrue(cut.endsWith("\u2026"));
    }

    @Test
    public void itSpeaksTheWordsOfTheOtherParts() {
        // The names Locket 1.247.3 itself uses; the JavaScript side answers under the same word it is asked with.
        assertEquals("route", LocketChatButton.CHANNEL);
        assertEquals("locket:route:", LocketBridgeDispatcher.TAG_ROUTE);
        assertEquals("Conversation", LocketChatButton.DM_ROUTE);
        assertEquals("Home", LocketChatButton.CAMERA_ROUTE);
        assertEquals("ConversationStack", LocketChatButton.CHAT_TAB);
        assertEquals("__ALL_FRIENDS__", LocketChatButton.ALL_FRIENDS);
        assertEquals("selectedFriends", LocketSendLists.CHANNEL);
        assertTrue(LocketChatButton.chatRoute("DraftConversation"));
        assertTrue(LocketChatButton.chatRoute("ConversationEmptyState"));
        assertFalse(LocketChatButton.chatRoute("Home"));
        assertFalse(LocketChatButton.chatRoute(null));
    }

    private static LocketChatButton.Report camera(String mode, boolean disabled, String... selection) {
        return new LocketChatButton.Report("Home", null, Arrays.asList(selection), mode, disabled);
    }

    @Test
    public void theAnswerSaysWhatTheRoundButtonIs() {
        LocketChatButton.Report review = LocketChatButton.read(
                "{\"name\":\"Home\",\"selectedFriends\":[\"f\"],\"mode\":\"send\"}");
        assertEquals(LocketChatButton.MODE_SEND, review.mode);
        assertFalse(review.sendDisabled);
        LocketChatButton.Report busy = LocketChatButton.read(
                "{\"name\":\"Home\",\"selectedFriends\":[\"f\"],\"mode\":\"send\",\"isSendDisabled\":true}");
        assertTrue(busy.sendDisabled);
        assertEquals(LocketChatButton.MODE_CAPTURE,
                LocketChatButton.read("{\"name\":\"Home\",\"mode\":\"capture\"}").mode);
        // An older JavaScript side, or a button that was never drawn: nothing is known, nothing is pressed.
        assertNull(LocketChatButton.read("{\"name\":\"Home\"}").mode);
        assertNull(LocketChatButton.read("{\"name\":\"Home\",\"mode\":7}").mode);
    }

    @Test
    public void theShutterSendsToTheChatsFriend() {
        long up = LocketChatButton.REVIEW_MS;
        assertTrue(LocketChatButton.sendNow(true, true, false, "f", camera("send", false, "f"), up));
        // The review screen has only just come up: the picture may not be in place yet.
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", camera("send", false, "f"), up - 1));
        // Send was pressed for this photo already: never twice.
        assertFalse(LocketChatButton.sendNow(true, true, true, "f", camera("send", false, "f"), up));
        // A photo that was waiting on the review screen before the chat's button was pressed is not sent.
        assertFalse(LocketChatButton.sendNow(true, false, false, "f", camera("send", false, "f"), up));
        // Held instead of pressed: the photo waits for a caption and the user's own send.
        assertFalse(LocketChatButton.sendNow(false, true, false, "f", camera("send", false, "f"), up));
        // Still the shutter, or Locket does not allow sending.
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", camera("capture", false, "f"), up));
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", camera(null, false, "f"), up));
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", camera("send", true, "f"), up));
    }

    @Test
    public void aPhotoGoesStraightToLocketsUploadFunction() throws Exception {
        // What uploadImages takes: the file, Locket's checksum of it, the extension, the one friend, no overlays.
        org.json.JSONObject request = new org.json.JSONObject(
                LocketChatButton.directRequest("/data/cache/hl_chat/chat_1.jpg", "0123abcd", "friend-1"));
        assertEquals("file:///data/cache/hl_chat/chat_1.jpg", request.getString("thumbnailUrl"));
        assertEquals("0123abcd", request.getString("md5"));
        assertEquals(".jpg", request.getString("fileExtension"));
        assertEquals(1, request.getJSONArray("recipients").length());
        assertEquals("friend-1", request.getJSONArray("recipients").getString(0));
        assertEquals(0, request.getJSONArray("overlays").length());
        assertFalse("no caption, no group, no video", request.has("caption") || request.has("group_id")
                || request.has("videoUri"));
        // Locket's checksum is the MD5 of the file's Base64 text.
        assertEquals("f4c0128178a6a21b7a3dd76729725d91", LocketChatButton.md5OfBase64("abc".getBytes("US-ASCII")));
        // The answer: the function's result as JSON, or the text of what it threw, or nothing at all.
        assertTrue(LocketChatButton.uploaded("{\"thumbnailSize\":761500,\"contentType\":\"image/jpeg\"}"));
        assertFalse(LocketChatButton.uploaded("PostMomentError: refused"));
        assertFalse(LocketChatButton.uploaded(""));
        assertFalse(LocketChatButton.uploaded(null));
        assertFalse(LocketChatButton.uploaded(LocketChatButton.UPLOAD_READY));
        assertEquals("uploadImages", LocketChatButton.UPLOAD_CHANNEL);
    }

    @Test
    public void aRefusedPhotoGoesOnceMoreAsAPlainLocket() {
        String refusal = "PostMomentError: Moment couldn't be sent";
        assertTrue(LocketChatButton.sendAgain(refusal, false, "{}", true));
        // Only once, only with the request and the picture still there.
        assertFalse(LocketChatButton.sendAgain(refusal, true, "{}", true));
        assertFalse(LocketChatButton.sendAgain(refusal, false, null, true));
        assertFalse(LocketChatButton.sendAgain(refusal, false, "{}", false));
        // Any other failure may have happened after the post: nothing is sent twice then.
        assertFalse(LocketChatButton.sendAgain("Error: network request failed", false, "{}", true));
        assertFalse(LocketChatButton.sendAgain("", false, "{}", true));
        assertFalse(LocketChatButton.sendAgain(null, false, "{}", true));
        assertFalse(LocketChatButton.sendAgain("{\"thumbnailSize\":1}", false, "{}", true));
    }

    @Test
    public void aPictureForTheChatStaysBelowWhatTheStorageTakes() {
        // The storage refused photos of 1.5 MB and more on the user's phone; 1 MB went through.
        assertTrue(LocketChatButton.DIRECT_MAX_BYTES <= 950 * 1024);
        assertTrue(LocketChatButton.DIRECT_MIN_QUALITY < LocketChatButton.DIRECT_QUALITY);
        assertTrue(LocketChatButton.DIRECT_MIN_QUALITY >= 60);
    }

    @Test
    public void theCameraPageIsKnownByTheScreensInsideItsTab() {
        // The tab, and the two screens of the navigator inside it, which is what the phone reports.
        assertTrue(LocketChatButton.cameraRoute("Home", false));
        assertTrue(LocketChatButton.cameraRoute("Gallery", false));
        assertTrue(LocketChatButton.cameraRoute("History", false));
        assertFalse(LocketChatButton.cameraRoute("Conversation", false));
        assertFalse(LocketChatButton.cameraRoute("Settings", false));
        assertFalse(LocketChatButton.cameraRoute(null, false));
        // The friend is kept, the shutter fires and send is pressed there as on "Home".
        assertEquals(LocketChatButton.KEEP, LocketChatButton.decide("f", report("Gallery", null, "f"), 5000));
        assertTrue(LocketChatButton.sendNow(true, true, false, "f",
                new LocketChatButton.Report("Gallery", null, Arrays.asList("f"), "send", false),
                LocketChatButton.REVIEW_MS));
        assertTrue(LocketChatButton.fireNow(true, true, true, "f",
                new LocketChatButton.Report("Gallery", null, Arrays.asList("f"), "capture", false),
                LocketChatButton.FIRE_SETTLE_MS, 0, 0));
    }

    @Test
    public void whileAPhotoOfTheChatsOwnCameraIsOnItsWayAnyScreenButAChatIsTheCameraPage() {
        // The camera's layer covers Locket then: the only move away from the chat is the one that was asked for.
        assertTrue(LocketChatButton.cameraRoute("SomethingNew", true));
        assertFalse(LocketChatButton.cameraRoute("Conversation", true));
        assertFalse(LocketChatButton.cameraRoute("GroupConversation", true));
        assertFalse(LocketChatButton.cameraRoute(null, true));
        assertEquals(LocketChatButton.KEEP,
                LocketChatButton.decide("f", report("SomethingNew", null, "f"), 5000, true));
        assertEquals(LocketChatButton.HIDE,
                LocketChatButton.decide("f", report("SomethingNew", null, "f"), 5000, false));
        assertEquals(LocketChatButton.CANCEL,
                LocketChatButton.decide("f", report("Conversation", "f", "f"), 5000, true));
        // Never sent from a screen that is not known to be the camera page when the user is free to move.
        assertFalse(LocketChatButton.sendNow(true, true, false, "f",
                new LocketChatButton.Report("SomethingNew", null, Arrays.asList("f"), "send", false),
                LocketChatButton.REVIEW_MS, false));
        assertTrue(LocketChatButton.sendNow(true, true, false, "f",
                new LocketChatButton.Report("SomethingNew", null, Arrays.asList("f"), "send", false),
                LocketChatButton.REVIEW_MS, true));
    }

    @Test
    public void theChatComesBackOnceLocketHasTakenThePhotoOfItsOwnCamera() {
        // Send was pressed here for the photo of the chat's own camera: no waiting for the upload.
        assertTrue(LocketChatButton.leftAtSend(true, true));
        // The photo is still on its way to the review screen, or send was not pressed for it yet.
        assertFalse(LocketChatButton.leftAtSend(true, false));
        // Locket's own camera: the user may have thrown the photo away, so only the post ends it.
        assertFalse(LocketChatButton.leftAtSend(false, true));
        assertFalse(LocketChatButton.leftAtSend(false, false));
        assertEquals("two looks at the review screen before send is pressed",
                2L * LocketChatButton.QUICK_MS, LocketChatButton.REVIEW_MS);
    }

    @Test
    public void nothingIsSentToAnybodyElse() {
        long up = LocketChatButton.REVIEW_MS;
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", camera("send", false, "g"), up));
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", camera("send", false, "f", "g"), up));
        assertFalse(LocketChatButton.sendNow(true, true, false, "f",
                camera("send", false, LocketChatButton.ALL_FRIENDS), up));
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", camera("send", false), up));
        assertFalse(LocketChatButton.sendNow(true, true, false, null, camera("send", false, "f"), up));
        assertFalse(LocketChatButton.sendNow(true, true, false, "f", null, up));
        // Another screen in front, whatever it says about the button.
        assertFalse(LocketChatButton.sendNow(true, true, false, "f",
                new LocketChatButton.Report("Settings", null, Arrays.asList("f"), "send", false), up));
        assertTrue("the review screen is looked at more often than it has to be up",
                LocketChatButton.QUICK_MS < LocketChatButton.REVIEW_MS);
    }

    @Test
    public void locketsShutterIsPressedForAStagedPhoto() {
        long settled = LocketChatButton.FIRE_SETTLE_MS;
        LocketChatButton.Report page = camera("capture", false, "f");
        assertTrue(LocketChatButton.fireNow(true, true, true, "f", page, settled, 0, 0));
        // Locket's camera page has only just been asked for.
        assertFalse(LocketChatButton.fireNow(true, true, true, "f", page, settled - 1, 0, 0));
        // No photo of the chat's own camera, or Locket took it already.
        assertFalse(LocketChatButton.fireNow(false, true, true, "f", page, settled, 0, 0));
        assertFalse(LocketChatButton.fireNow(true, false, true, "f", page, settled, 0, 0));
        // Locket's viewfinder is not on the screen yet.
        assertFalse(LocketChatButton.fireNow(true, true, false, "f", page, settled, 0, 0));
        // The round button is not the shutter, or somebody else is selected.
        assertFalse(LocketChatButton.fireNow(true, true, true, "f", camera("send", false, "f"), settled, 0, 0));
        assertFalse(LocketChatButton.fireNow(true, true, true, "f", camera(null, false, "f"), settled, 0, 0));
        assertFalse(LocketChatButton.fireNow(true, true, true, "f", camera("capture", false, "g"), settled, 0, 0));
        assertFalse(LocketChatButton.fireNow(true, true, true, "f",
                camera("capture", false, LocketChatButton.ALL_FRIENDS), settled, 0, 0));
        // A press that did nothing is repeated, but not at once and not for ever.
        assertFalse(LocketChatButton.fireNow(true, true, true, "f", page, 5000, LocketChatButton.FIRE_AGAIN_MS - 1, 1));
        assertTrue(LocketChatButton.fireNow(true, true, true, "f", page, 5000, LocketChatButton.FIRE_AGAIN_MS, 1));
        assertFalse(LocketChatButton.fireNow(true, true, true, "f", page, 9000, 9000, LocketChatButton.FIRES));
        // All of it fits well inside the time the layer waits.
        assertTrue(LocketChatButton.FIRE_SETTLE_MS + LocketChatButton.FIRES * LocketChatButton.FIRE_AGAIN_MS
                + LocketChatButton.REVIEW_MS + LocketChatButton.SENT_MS < LocketChatButton.OWN_MS);
    }

    @Test
    public void theOwnCamerasPictureIsTheSquareOfTheViewfinder() {
        // A 12 megapixel picture is read at half size, which still covers the square.
        assertEquals(2, LocketChatCamera.sampleFor(4032, 3024, LocketChatCamera.PICTURE_SIDE));
        assertEquals(1, LocketChatCamera.sampleFor(2592, 1944, LocketChatCamera.PICTURE_SIDE));
        assertEquals(4, LocketChatCamera.sampleFor(8160, 6120, LocketChatCamera.PICTURE_SIDE));
        assertEquals(1, LocketChatCamera.sampleFor(640, 480, LocketChatCamera.PICTURE_SIDE));
        assertEquals(1, LocketChatCamera.sampleFor(0, 0, LocketChatCamera.PICTURE_SIDE));
        // A 4:3 camera picture shown upright is taller than wide; the square viewfinder shows its middle.
        assertEquals(1867, LocketChatCamera.uprightHeight(1400, 1440, 1080));
        assertEquals(1867, LocketChatCamera.uprightHeight(1400, 1080, 1440));
        assertEquals(1400, LocketChatCamera.uprightHeight(1400, 0, 0));
        // What a JPEG's orientation tag asks for.
        assertEquals(0, LocketChatCamera.turnOf(android.media.ExifInterface.ORIENTATION_NORMAL));
        assertEquals(90, LocketChatCamera.turnOf(android.media.ExifInterface.ORIENTATION_ROTATE_90));
        assertEquals(180, LocketChatCamera.turnOf(android.media.ExifInterface.ORIENTATION_ROTATE_180));
        assertEquals(270, LocketChatCamera.turnOf(android.media.ExifInterface.ORIENTATION_ROTATE_270));
        assertEquals(0, LocketChatCamera.turnOf(0));
        assertEquals(1440, LocketChatCamera.PICTURE_SIDE);
    }
}
