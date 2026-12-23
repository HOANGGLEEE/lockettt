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
}
