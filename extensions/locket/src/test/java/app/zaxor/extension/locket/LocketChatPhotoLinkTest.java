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
        // Sent at once, the server refused it (1.65.47 on the phone, 2026-12-20).
        assertTrue(LocketChatPhotoLink.DELAY_MS >= 3000 && LocketChatPhotoLink.DELAY_MS <= 15000);
        assertEquals("delayMs", LocketChatPhotoLink.DELAY_KEY);
    }

    @Test
    public void itIsOffUntilSwitchedOn() {
        assertFalse(LocketPatchFeature.CHAT_PHOTO_LINK.defaultEnabled);
        assertEquals("\uD83D\uDCF7", LocketChatPhotoLink.DEFAULT_TEXT);
    }
}
