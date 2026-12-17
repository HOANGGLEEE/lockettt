// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketLiveMusicReaderTest.java
// Java / JUnit 4 (JVM) / Pure-JVM unit tests for Live Now Playing (YouTube Music / Universal) & MediaListenerService

package app.zaxor.extension.locket;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LocketLiveMusicReaderTest {

    @Test
    public void matchesEnabledNotificationListenersForBothFullAndShortComponentNames() {
        String full = "com.other.app/com.other.Listener:com.locket.Locket/app.zaxor.extension.locket.LocketMediaListenerService";
        String shortName = "com.locket.Locket/.LocketMediaListenerService";
        String unrelated = "com.other.app/app.zaxor.extension.locket.LocketMediaListenerService";

        assertTrue(LocketMediaListenerService.matchesEnabledListeners(full, "com.locket.Locket"));
        assertTrue(LocketMediaListenerService.matchesEnabledListeners(shortName, "com.locket.Locket"));
        assertFalse(LocketMediaListenerService.matchesEnabledListeners(unrelated, "com.locket.Locket"));
        assertFalse(LocketMediaListenerService.matchesEnabledListeners("", "com.locket.Locket"));
        assertFalse(LocketMediaListenerService.matchesEnabledListeners(null, "com.locket.Locket"));
    }

    @Test
    public void classifiesMusicPlatformsAndPrioritizesPlayingMusicApps() {
        assertEquals(LocketLiveMusicReader.PLATFORM_YOUTUBE_MUSIC,
                LocketLiveMusicReader.classifyPlatform("com.google.android.apps.youtube.music"));
        assertEquals(LocketLiveMusicReader.PLATFORM_YOUTUBE_MUSIC,
                LocketLiveMusicReader.classifyPlatform("app.revanced.android.apps.youtube.music"));
        assertEquals(LocketLiveMusicReader.PLATFORM_SPOTIFY,
                LocketLiveMusicReader.classifyPlatform("com.spotify.music"));
        assertEquals(LocketLiveMusicReader.PLATFORM_APPLE_MUSIC,
                LocketLiveMusicReader.classifyPlatform("com.apple.android.music"));
        assertEquals(LocketLiveMusicReader.PLATFORM_SOUNDCLOUD,
                LocketLiveMusicReader.classifyPlatform("com.soundcloud.android"));
        assertEquals(LocketLiveMusicReader.PLATFORM_UNIVERSAL,
                LocketLiveMusicReader.classifyPlatform("com.zing.mp3"));

        int playingYtMusic = LocketLiveMusicReader.scoreMediaCandidate(
                "com.google.android.apps.youtube.music", true, false, true);
        int pausedSpotify = LocketLiveMusicReader.scoreMediaCandidate(
                "com.spotify.music", false, true, true);
        int playingBrowser = LocketLiveMusicReader.scoreMediaCandidate(
                "com.android.chrome", true, false, false);
        assertTrue(playingYtMusic > pausedSpotify);
        assertTrue(playingYtMusic > playingBrowser);
    }

    @Test
    public void cleansYoutubeTopicAndBuildsAllowlistedHttpsSearchUrls() {
        assertEquals("Giấc Mơ Thần Tiên",
                LocketLiveMusicReader.cleanTrackTitle("  Giấc Mơ Thần Tiên \n "));
        assertEquals("VCC Left Hand",
                LocketLiveMusicReader.cleanArtistName("VCC Left Hand - Topic", ""));
        assertEquals("Sơn Tùng M-TP",
                LocketLiveMusicReader.cleanArtistName("Sơn Tùng M-TP \u00B7 m-tp M-TP", "m-tp M-TP"));

        String ytUrl = LocketLiveMusicReader.buildPlatformSearchUrl(
                LocketLiveMusicReader.PLATFORM_YOUTUBE_MUSIC, "Giấc Mơ Thần Tiên", "VCC Left Hand");
        assertTrue(ytUrl.startsWith("https://music.youtube.com/search?q="));

        String spUrl = LocketLiveMusicReader.buildPlatformSearchUrl(
                LocketLiveMusicReader.PLATFORM_SPOTIFY, "Die For You", "The Weeknd");
        assertTrue(spUrl.startsWith("https://open.spotify.com/search/"));

        String amUrl = LocketLiveMusicReader.buildPlatformSearchUrl(
                LocketLiveMusicReader.PLATFORM_APPLE_MUSIC, "Lover", "Taylor Swift");
        assertTrue(amUrl.startsWith("https://music.apple.com/search?term="));

        String scUrl = LocketLiveMusicReader.buildPlatformSearchUrl(
                LocketLiveMusicReader.PLATFORM_SOUNDCLOUD, "An Thần", "Low G");
        assertTrue(scUrl.startsWith("https://soundcloud.com/search?q="));
    }

    @Test
    public void parsesItunesSearchResponseUpgradingArtAndRejectingUnsafeUrls() {
        String sample = "{"
                + "\"resultCount\": 2,"
                + "\"results\": ["
                + "  {\"trackName\": \"Other Song\", \"artistName\": \"Nobody\", \"artworkUrl100\": \"http://is1-ssl.mzstatic.com/image/thumb/a/100x100bb.jpg\"},"
                + "  {\"trackName\": \"Die For You\", \"artistName\": \"The Weeknd\", "
                + "   \"artworkUrl100\": \"https://is1-ssl.mzstatic.com/image/thumb/x/100x100bb.jpg\", "
                + "   \"previewUrl\": \"https://audio-ssl.itunes.apple.com/itunes-assets/test.m4a\"}"
                + "]}";
        LocketLiveMusicReader.EnrichedMeta meta =
                LocketLiveMusicReader.parseItunesResponse(sample, "Die For You", "The Weeknd");
        assertNotNull(meta);
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/x/600x600bb.jpg", meta.coverUrl);
        assertEquals("https://audio-ssl.itunes.apple.com/itunes-assets/test.m4a", meta.previewUrl);

        assertFalse(LocketLiveMusicReader.isSafeHttpsUrl("javascript:alert(1)"));
        assertFalse(LocketLiveMusicReader.isSafeHttpsUrl("http://example.com/a.jpg"));
        assertFalse(LocketLiveMusicReader.isSafeHttpsUrl("content://media/external/art/1"));
        assertFalse(LocketLiveMusicReader.isSafeHttpsUrl("https://127.0.0.1/secret.jpg"));
        assertFalse(LocketLiveMusicReader.isSafeHttpsUrl("https://169.254.169.254/meta"));
        assertFalse(LocketLiveMusicReader.isSafeHttpsUrl("https://user:pass@i.scdn.co/a.jpg"));
        assertFalse(LocketLiveMusicReader.isSafeHttpsUrl("https://i.scdn.co/a\t.jpg"));
        assertTrue(LocketLiveMusicReader.isSafeHttpsUrl("https://lh3.googleusercontent.com/cover.jpg"));

        // Tracking-pixel protection: untrusted HTTPS hosts rejected from MediaSession & iTunes artwork
        assertFalse(LocketLiveMusicReader.isSafeTrustedArtworkUrl("https://attacker.tld/600x600/pixel.png"));
        assertTrue(LocketLiveMusicReader.isSafeTrustedArtworkUrl("https://lh3.googleusercontent.com/cover.jpg"));
        assertTrue(LocketLiveMusicReader.isSafeTrustedArtworkUrl("https://i.scdn.co/image/abc"));
        assertFalse(LocketLiveMusicReader.isSafeAppleCdnUrl("https://attacker.tld/600x600bb.jpg"));
        assertTrue(LocketLiveMusicReader.isSafeAppleCdnUrl("https://is1-ssl.mzstatic.com/image/thumb/x/600x600bb.jpg"));

        // Browser/social privacy exclusion & empty-trackName iTunes guard
        assertTrue(LocketLiveMusicReader.isExcludedNonMusicPackage("com.android.chrome"));
        assertTrue(LocketLiveMusicReader.isExcludedNonMusicPackage("com.zhiliaoapp.musically"));
        assertFalse(LocketLiveMusicReader.isExcludedNonMusicPackage("com.google.android.apps.youtube.music"));
        assertEquals("https://open.spotify.com",
                LocketLiveMusicReader.buildPlatformSearchUrl(LocketLiveMusicReader.PLATFORM_SPOTIFY, "..", ""));
        assertNull(LocketLiveMusicReader.parseItunesResponse(
                "{\"results\":[{\"trackName\":\"\",\"artistName\":\"\",\"artworkUrl100\":\"https://is1-ssl.mzstatic.com/a/100x100bb.jpg\"}]}",
                "Some Song", "Some Artist"));
        assertNull(LocketLiveMusicReader.parseItunesResponse("{\"results\":[]}", "None", "None"));
    }
}
