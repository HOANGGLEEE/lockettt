// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketChatPhotoLinkTest.java
// Java / JUnit4 (JVM) / Unit tests for LocketChatPhotoLink

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.UUID;

public class LocketChatPhotoLinkTest {

    @Test
    public void anAcceptedMessageIsNoProblem() {
        assertNull(LocketChatPhotoLink.problemOf("{\"data\":{\"status\":200,\"data\":{\"uid\":\"m1\"}}}"));
        assertNull(LocketChatPhotoLink.problemOf(" {\"data\":{\"data\":{}}} "));
        assertNull(LocketChatPhotoLink.problemOf("{\"data\":{\"status\":200,\"errors\":[]}}"));
    }

    @Test
    public void aRefusalNamesItsReason() {
        String refused = LocketChatPhotoLink.problemOf(
                "{\"data\":{\"status\":403,\"errors\":[\"moment not visible\"]}}");
        assertNotNull(refused);
        assertTrue(refused, refused.contains("403") && refused.contains("moment not visible"));
        assertNotNull(LocketChatPhotoLink.problemOf("{\"data\":{\"status\":200,\"errors\":[\"x\"]}}"));
        assertEquals("Error: Failed to send", LocketChatPhotoLink.problemOf("Error: Failed to send"));
        assertNotNull(LocketChatPhotoLink.problemOf(""));
        assertNotNull(LocketChatPhotoLink.problemOf(null));
        assertNotNull(LocketChatPhotoLink.problemOf("{}"));
        assertNotNull(LocketChatPhotoLink.problemOf("{broken"));
    }

    @Test
    public void aLongAnswerIsCut() {
        StringBuilder text = new StringBuilder("Error: ");
        for (int i = 0; i < 100; i++) {
            text.append("0123456789");
        }
        assertTrue(LocketChatPhotoLink.problemOf(text.toString()).length() < 320);
    }

    @Test
    public void aTokenLooksLikeAUuid() {
        String start = LocketChatPhotoLink.newTokenStart();
        assertEquals(LocketChatPhotoLink.TOKEN_START_LENGTH, start.length());
        // The JavaScript side adds twelve characters of the photo's md5.
        assertEquals(4, UUID.fromString(start + "0123456789ab").version());
        assertNotEquals(start, LocketChatPhotoLink.newTokenStart());
    }

    @Test
    public void aRefusalIsShownInTheServersWords() {
        String problem = LocketChatPhotoLink.problemOf("{\"data\":{\"status\":404,\"errors\":[\"moment not found\"]}}");
        String shown = LocketChatPhotoLink.refusalText(problem);
        assertTrue(shown, shown.contains("404") && shown.contains("moment not found"));
        assertTrue(shown, shown.endsWith(problem));
    }

    @Test
    public void theMessageWaitsBeforeItIsSent() {
        // Long enough for the server to have the photo's picture ready, short enough to feel like one send.
        assertTrue(LocketChatPhotoLink.DELAY_MS >= 1500 && LocketChatPhotoLink.DELAY_MS <= 5000);
        assertEquals("delayMs", LocketChatPhotoLink.DELAY_KEY);
    }

    @Test
    public void itIsOffUntilSwitchedOn() {
        assertFalse(LocketPatchFeature.CHAT_PHOTO_LINK.defaultEnabled);
        assertEquals("Locket's own mark of a photo message", "Sent a Locket", LocketChatPhotoLink.DEFAULT_TEXT);
    }

    private static java.util.Map<String, Object> post(Object recipients, Object group, String md5) {
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("thumbnail_url", "https://example.invalid/t.webp");
        data.put("recipients", recipients);
        data.put("md5", md5);
        if (group != null) data.put("group", group);
        java.util.Map<String, Object> request = new java.util.HashMap<>();
        request.put("data", data);
        return request;
    }

    @Test
    public void aPostToOneFriendNamesTheMessageThatWillPointAtIt() {
        String start = LocketChatPhotoLink.tokenStart();
        assertEquals("one start for the whole run, so that both sides agree", start, LocketChatPhotoLink.tokenStart());
        java.util.Map<String, Object> request = post(java.util.Arrays.asList("friend"), null, "0123456789abcdef0123456789abcdef");
        java.util.Map<String, Object> marked = LocketChatPhotoLink.withToken(request, start);
        java.util.Map<?, ?> data = (java.util.Map<?, ?>) marked.get("data");
        // The JavaScript side builds the message's token from the same start and the same twelve characters.
        assertEquals(start + "0123456789ab", data.get(LocketChatPhotoLink.POST_TOKEN_FIELD));
        assertEquals(4, UUID.fromString((String) data.get("message_client_token")).version());
        assertEquals("everything else goes out as it came", "https://example.invalid/t.webp", data.get("thumbnail_url"));
        assertFalse("the request Locket made is not touched",
                ((java.util.Map<?, ?>) request.get("data")).containsKey("message_client_token"));
    }

    @Test
    public void otherPostsGoOutAsTheyAre() {
        String start = LocketChatPhotoLink.tokenStart();
        String md5 = "0123456789abcdef0123456789abcdef";
        assertEquals("to everyone", null, LocketChatPhotoLink.withToken(post(new java.util.ArrayList<String>(), null, md5), start));
        assertEquals("to several friends", null,
                LocketChatPhotoLink.withToken(post(java.util.Arrays.asList("a", "b"), null, md5), start));
        assertEquals("to a group", null,
                LocketChatPhotoLink.withToken(post(java.util.Arrays.asList("a"), "group-id", md5), start));
        assertEquals("without an md5 there is no token both sides could agree on", null,
                LocketChatPhotoLink.withToken(post(java.util.Arrays.asList("a"), null, "short"), start));
        java.util.Map<String, Object> twice = LocketChatPhotoLink.withToken(post(java.util.Arrays.asList("a"), null, md5), start);
        assertEquals("marked already", null, LocketChatPhotoLink.withToken(twice, start));
        assertEquals(null, LocketChatPhotoLink.withToken(new java.util.HashMap<String, Object>(), start));
        // Anything but a post, and anything while the feature is off, is handed back untouched.
        Object other = new Object();
        org.junit.Assert.assertSame(other, LocketChatPhotoLink.rewriteCallable("sendChatMessageV2", other));
        org.junit.Assert.assertSame(other, LocketChatPhotoLink.rewriteCallable("postMomentV2", other));
        org.junit.Assert.assertSame(null, LocketChatPhotoLink.rewriteCallable("postMomentV2", null));
    }

    @Test
    public void aPhotoThatIsPostedAgainGoesWithoutTheToken() {
        LocketChatPhotoLink.resetForTests();
        assertTrue(LocketChatPhotoLink.firstPost("0123456789abcdef"));
        // Locket's own retry of a post that failed: whatever the reason, the token is not tried twice.
        assertFalse(LocketChatPhotoLink.firstPost("0123456789abcdef"));
        assertTrue(LocketChatPhotoLink.firstPost("fedcba9876543210"));
        assertTrue("a post without a checksum is not counted", LocketChatPhotoLink.firstPost(null));
        assertTrue(LocketChatPhotoLink.firstPost(null));
        for (int i = 0; i < LocketChatPhotoLink.MARKED_KEPT; i++) {
            LocketChatPhotoLink.firstPost("photo-" + i);
        }
        assertTrue("only the last few are remembered", LocketChatPhotoLink.firstPost("0123456789abcdef"));
        java.util.Map<String, Object> post = new java.util.HashMap<>();
        post.put("md5", "abc");
        java.util.Map<String, Object> request = new java.util.HashMap<>();
        request.put("data", post);
        assertEquals("abc", LocketChatPhotoLink.md5Of(request));
        assertNull(LocketChatPhotoLink.md5Of(new java.util.HashMap<String, Object>()));
        LocketChatPhotoLink.resetForTests();
    }

    @Test
    public void aMarkedPostSaysWhereItGoesAsNewerLocketsDo() {
        java.util.Map<String, Object> post = new java.util.HashMap<>();
        post.put("recipients", java.util.Arrays.asList("friend-1"));
        post.put("md5", "aabbccddeeff00112233445566778899");
        java.util.Map<String, Object> request = new java.util.HashMap<>();
        request.put("data", post);
        java.util.Map<String, Object> marked = LocketChatPhotoLink.withToken(request, "0f1e2d3c-4b5a-4978-8a6b-");
        assertNotNull(marked);
        java.util.Map<?, ?> data = (java.util.Map<?, ?>) marked.get("data");
        assertEquals("0f1e2d3c-4b5a-4978-8a6b-aabbccddeeff", data.get(LocketChatPhotoLink.POST_TOKEN_FIELD));
        assertEquals(Boolean.FALSE, data.get("sent_to_all"));
        assertEquals(Boolean.FALSE, data.get("sent_to_self_only"));
        assertFalse("the request Locket made is left as it was", post.containsKey("sent_to_all"));
        // What Locket itself says about where the post goes is not overwritten.
        post.put("sent_to_self_only", Boolean.TRUE);
        data = (java.util.Map<?, ?>) LocketChatPhotoLink.withToken(request, "0f1e2d3c-4b5a-4978-8a6b-").get("data");
        assertEquals(Boolean.TRUE, data.get("sent_to_self_only"));
    }

    @Test
    public void afterTwoRefusedPostsNoTokenIsAddedAnyMore() {
        LocketChatPhotoLink.resetForTests();
        assertFalse(LocketChatPhotoLink.tokensOff());
        LocketChatPhotoLink.onPostRefused("{\"data\":{\"status\":400,\"errors\":[\"x\"]}}");
        assertFalse(LocketChatPhotoLink.tokensOff());
        LocketChatPhotoLink.onPostRefused("not json");
        assertTrue(LocketChatPhotoLink.tokensOff());
        LocketChatPhotoLink.resetForTests();
        assertFalse(LocketChatPhotoLink.tokensOff());
        assertEquals("postMomentV2", LocketChatPhotoLink.POST_FUNCTION);
    }
}
