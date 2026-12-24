// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketChatButtonTest.java
// Java / JUnit 4 / The camera button of a direct chat: what Locket reports and what is handed to its upload queue

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class LocketChatButtonTest {

    @Test
    public void aDirectChatSaysWhoItIsWith() {
        LocketChatButton.Report chat = LocketChatButton.read("{\"name\":\"Conversation\",\"uid\":\"friend-1\"}");
        assertNotNull(chat);
        assertEquals("Conversation", chat.name);
        assertEquals("friend-1", chat.uid);
        assertTrue(chat.directChat());
        // The list of chats, a group, a draft and every other screen are no direct chat.
        assertFalse(LocketChatButton.read("{\"name\":\"ConversationList\"}").directChat());
        assertFalse(LocketChatButton.read("{\"name\":\"GroupConversation\",\"uid\":\"g\"}").directChat());
        assertFalse(LocketChatButton.read("{\"name\":\"History\",\"uid\":\"friend-1\"}").directChat());
        assertFalse(LocketChatButton.read("{\"name\":\"Conversation\",\"uid\":\"\"}").directChat());
        assertFalse(LocketChatButton.read("{\"name\":\"Conversation\",\"uid\":7}").directChat());
    }

    @Test
    public void anAnswerThatSaysNothingIsNoReport() {
        assertNull(LocketChatButton.read(null));
        assertNull(LocketChatButton.read(""));
        assertNull(LocketChatButton.read("not json"));
        assertNull(LocketChatButton.read("{}"));
        assertNull(LocketChatButton.read("{\"name\":\"\"}"));
        assertEquals("route", LocketChatButton.CHANNEL);
    }

    @Test
    public void thePhotoGoesToLocketsOwnUploadQueueAsItsSendButtonGivesIt() throws Exception {
        JSONObject request = new JSONObject(
                LocketChatButton.request("/data/cache/hl_chat/chat_1.jpg", 1440, 1440, "friend-1"));
        // The photo: a file, Locket's name for a picture from its camera, and the size its square is cut from.
        JSONObject media = request.getJSONObject("mediaToUpload");
        assertEquals("file:///data/cache/hl_chat/chat_1.jpg", media.getString("uri"));
        assertEquals("capturedImage", media.getString("type"));
        assertEquals(1440, media.getInt("width"));
        assertEquals(1440, media.getInt("height"));
        // Exactly the one friend of the chat, no group.
        assertEquals(1, request.getJSONArray("recipients").length());
        assertEquals("friend-1", request.getJSONArray("recipients").getString(0));
        assertTrue(request.isNull("group_id"));
        // A caption that is a text and empty, and no overlays at all: what Locket sends for a plain photo. A
        // request with an empty list of overlays was refused by the server (1.65.62 on the user's phone).
        assertEquals("", request.getString("caption"));
        assertFalse(request.has("overlays"));
        // The numbers Locket keeps for its statistics are there, so that nothing is read from nothing.
        JSONObject numbers = request.getJSONObject("analyticsData");
        assertEquals("friends", numbers.getString("destination"));
        assertEquals(1, numbers.getInt("friendsCount"));
        assertFalse(numbers.getBoolean("sentToGroupOnly"));
        assertEquals("addToUploadQueue", LocketChatButton.QUEUE_CHANNEL);
    }

    @Test
    public void theAnswerSaysWhetherThePhotoIsInTheQueue() {
        // The function resolves to nothing: the photo is in Locket's queue.
        assertNull(LocketChatButton.problemOf("undefined"));
        // Anything else is told to the user in its own words.
        assertEquals("nobody is signed in", LocketChatButton.problemOf("null"));
        assertEquals("Locket's upload queue cannot be reached", LocketChatButton.problemOf(""));
        assertEquals("Locket's upload queue cannot be reached", LocketChatButton.problemOf(null));
        assertEquals("Error: Failed to persist thumbnail to uploads dir",
                LocketChatButton.problemOf("Error: Failed to persist thumbnail to uploads dir"));
        StringBuilder longer = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            longer.append('x');
        }
        assertEquals(303, LocketChatButton.problemOf(longer.toString()).length());
        assertTrue(LocketChatButton.JPEG_QUALITY >= 90);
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
