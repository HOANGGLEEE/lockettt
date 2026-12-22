// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketLinkPlayerTest.java
// Java / JUnit4 (JVM) / Unit tests for LocketLinkPlayer

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocketLinkPlayerTest {

    @Test
    public void aReportIsAFlagAndAnAddress() {
        LocketLinkPlayer.Report current = LocketLinkPlayer.parse("1https://vt.tiktok.com/ZSabc/");
        assertNotNull(current);
        assertTrue(current.current);
        assertEquals("https://vt.tiktok.com/ZSabc/", current.url);
        LocketLinkPlayer.Report other = LocketLinkPlayer.parse("0https://vt.tiktok.com/ZSabc/");
        assertNotNull(other);
        assertFalse(other.current);
        for (String bad : new String[] {null, "", "1", "0", "2https://x", "https://x", "1null", "0undefined", "1  "}) {
            assertNull(String.valueOf(bad), LocketLinkPlayer.parse(bad));
        }
    }

    @Test
    public void onlyTikTokIsPlayed() {
        for (String yes : new String[] {
                "https://vt.tiktok.com/ZSabc/", "https://vm.tiktok.com/ZSabc/", "http://tiktok.com/x",
                "https://www.tiktok.com/@a/video/7123456789012345678", "HTTPS://WWW.TIKTOK.COM/t/abc",
                "https://www.tiktok.com", "https://m.tiktok.com?x=1"}) {
            assertTrue(yes, LocketLinkPlayer.isTikTok(yes));
        }
        for (String no : new String[] {
                null, "", "tiktok.com/x", "ftp://tiktok.com/x", "javascript:alert(1)",
                "https://tiktok.com.evil.example/x", "https://evil.example/tiktok.com", "https://eviltiktok.com/x",
                "https://www.tiktok.com@evil.example/x", "https://user:pw@tiktok.com/x", "https://tiktok.com:8443/x",
                "https://evil.example\\.tiktok.com/x", "https://youtu.be/abc", "https://"}) {
            assertFalse(String.valueOf(no), LocketLinkPlayer.isTikTok(no));
        }
    }

    @Test
    public void aFullAddressNamesItsPost() {
        assertEquals("7123456789012345678",
                LocketLinkPlayer.postIdOf("https://www.tiktok.com/@some.one/video/7123456789012345678?_r=1&_t=x"));
        assertEquals("7123456789012345678",
                LocketLinkPlayer.postIdOf("https://www.tiktok.com/@some.one/photo/7123456789012345678"));
        assertEquals("6718335390845095173",
                LocketLinkPlayer.postIdOf("https://www.tiktok.com/player/v1/6718335390845095173?autoplay=1"));
        assertNull(LocketLinkPlayer.postIdOf("https://vt.tiktok.com/ZSabc1234/"));
        assertNull(LocketLinkPlayer.postIdOf("https://www.tiktok.com/@some.one"));
        assertNull(LocketLinkPlayer.postIdOf("https://www.tiktok.com/@a/video/12x"));
        assertNull(LocketLinkPlayer.postIdOf(null));
    }

    @Test
    public void requestsGoOverHttps() {
        assertEquals("https://vt.tiktok.com/a", LocketLinkPlayer.secure("http://vt.tiktok.com/a"));
        assertEquals("https://vt.tiktok.com/a", LocketLinkPlayer.secure("HTTP://vt.tiktok.com/a"));
        assertEquals("https://vt.tiktok.com/a", LocketLinkPlayer.secure("https://vt.tiktok.com/a"));
        assertNull(LocketLinkPlayer.secure(null));
    }

    @Test
    public void thePageHoldsThePlayerWithoutButtons() {
        String url = LocketLinkPlayer.playerUrl("6718335390845095173");
        assertTrue(url, url.startsWith("https://www.tiktok.com/player/v1/6718335390845095173?"));
        assertTrue(url, url.contains("autoplay=1") && url.contains("loop=1") && url.contains("controls=0"));
        assertTrue(LocketLinkPlayer.isTikTok(url));

        String withSound = LocketLinkPlayer.page("6718335390845095173", true);
        assertTrue(withSound.contains("src=\"" + url + "\""));
        assertTrue(withSound.contains("sound:true") && withSound.contains("'x-tiktok-player':true"));
        assertTrue(withSound.contains("allow=\"autoplay"));
        assertTrue(LocketLinkPlayer.page("6718335390845095173", false).contains("sound:false"));
    }

    @Test
    public void thePageReadsTitleAndAuthorOutOfThePlayer() {
        String page = LocketLinkPlayer.page("6718335390845095173", true);
        // The description has to be on, otherwise the player's page does not hold the post's text.
        assertTrue(LocketLinkPlayer.playerUrl("1234567").contains("description=1"));
        assertTrue(page.contains("'.desc'") && page.contains("'.nickname'") && page.contains("title:''"));
    }

    @Test
    public void titleAndAuthorComeBackAsJsonInsideAString() {
        // evaluateJavascript hands back the JSON text as a JSON string.
        String evaluated = "\"{\\\"ready\\\":true,\\\"state\\\":1,\\\"title\\\":\\\"Song name | Artist #fyp #lyrics\\\","
                + "\\\"author\\\":\\\" dn \\\"}\"";
        String[] names = LocketLinkPlayer.names(evaluated);
        assertEquals("Song name | Artist", names[0]);
        assertEquals("dn", names[1]);
        for (String nothing : new String[] {null, "", "null", "\"null\"", "{broken", "\"{}\"", "12"}) {
            String[] empty = LocketLinkPlayer.names(nothing);
            assertEquals(String.valueOf(nothing), "", empty[0]);
            assertEquals(String.valueOf(nothing), "", empty[1]);
        }
    }

    @Test
    public void aTitleIsOneShortLineWithoutHashtags() {
        assertEquals("Song name | Artist", LocketLinkPlayer.tidy("  Song name\n | Artist   #fyp #xuhuong"));
        assertEquals("#fyp only tags", LocketLinkPlayer.tidy("#fyp only tags"));
        assertEquals("", LocketLinkPlayer.tidy(null));
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            text.append("word ");
        }
        String cut = LocketLinkPlayer.tidy(text.toString());
        assertTrue(cut, cut.length() <= 81 && cut.endsWith("\u2026"));
    }

    @Test
    public void aPhotoIsLargeSquareAndOnScreen() {
        int screen = 1080;
        assertTrue(LocketLinkPlayer.looksLikePhoto(1040, 1040, 1040, 1040, screen));
        assertTrue(LocketLinkPlayer.looksLikePhoto(1080, 1280, 1080, 1280, screen));
        assertTrue("almost slid in", LocketLinkPlayer.looksLikePhoto(1040, 1040, 1040, 950, screen));
        assertFalse("half way in", LocketLinkPlayer.looksLikePhoto(1040, 1040, 1040, 520, screen));
        assertFalse("thumbnail in a chat", LocketLinkPlayer.looksLikePhoto(240, 240, 240, 240, screen));
        assertFalse("grid cell", LocketLinkPlayer.looksLikePhoto(350, 350, 350, 350, screen));
        assertFalse("whole screen", LocketLinkPlayer.looksLikePhoto(1080, 2400, 1080, 2400, screen));
        assertFalse("banner", LocketLinkPlayer.looksLikePhoto(1080, 300, 1080, 300, screen));
        assertFalse(LocketLinkPlayer.looksLikePhoto(0, 0, 0, 0, screen));
    }

    @Test
    public void itIsOffUntilSwitchedOn() {
        assertFalse(LocketPatchFeature.LINK_PLAYER.defaultEnabled);
        assertEquals("LinkCaptionOverlay", LocketPatchFeature.LINK_PLAYER.runtimeConfigKey);
        assertEquals("locket:captionLink:", LocketBridgeDispatcher.TAG_LINK_PLAYER);
    }
}
