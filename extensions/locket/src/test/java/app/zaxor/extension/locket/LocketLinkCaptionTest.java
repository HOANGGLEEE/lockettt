// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketLinkCaptionTest.java
// Java / JUnit4 (JVM) / Unit tests for LocketLinkCaption

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LocketLinkCaptionTest {

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> out = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            out.put((String) pairs[i], pairs[i + 1]);
        }
        return out;
    }

    private static Map<String, Object> chip() {
        return map("overlay_id", "caption:link", "overlay_type", "caption", "alt_text", "Thêm một liên kết",
                "data", map("type", "static_content", "text", "Thêm một liên kết", "text_color", "#FFFFFFE6",
                        "max_lines", 1.0, "icon", map("type", "emoji", "data", "\uD83D\uDD17")));
    }

    private static Map<String, Object> request(Object... overlays) {
        return map("data", map("thumbnail_url", "https://example.invalid/a.webp", "md5", "abc", "recipients",
                new ArrayList<>(Arrays.asList("u1")), "overlays", new ArrayList<>(Arrays.asList(overlays))));
    }

    @SuppressWarnings("unchecked")
    private static List<Object> overlaysOf(Map<String, Object> wrapper) {
        return (List<Object>) ((Map<String, Object>) wrapper.get("data")).get("overlays");
    }

    @Test
    public void anAddressIsHttpWithoutSpaces() {
        assertEquals("https://vt.tiktok.com/ZSabc1234/", LocketLinkCaption.cleanUrl("  https://vt.tiktok.com/ZSabc1234/ "));
        assertEquals("http://example.org/a?b=1", LocketLinkCaption.cleanUrl("http://example.org/a?b=1"));
        assertEquals("https://vt.tiktok.com/ZSabc1234/", LocketLinkCaption.cleanUrl("vt.tiktok.com/ZSabc1234/"));
        for (String bad : new String[] {null, "", "   ", "hello", "two words.com", "javascript:alert(1)",
                "data:text/html,x", "ftp://example.org/x", "https://", "https://nodot/x", "https://dot./x"}) {
            assertNull(String.valueOf(bad), LocketLinkCaption.cleanUrl(bad));
        }
        StringBuilder longUrl = new StringBuilder("https://example.org/");
        for (int i = 0; i < 2100; i++) {
            longUrl.append('a');
        }
        assertNull(LocketLinkCaption.cleanUrl(longUrl.toString()));
    }

    @Test
    public void aLinkAlwaysHasAName() {
        assertEquals("xem nè", LocketLinkCaption.nameFor("  xem \n nè ", "https://vt.tiktok.com/x"));
        assertEquals("vt.tiktok.com", LocketLinkCaption.nameFor("", "https://vt.tiktok.com/x"));
        assertEquals("vt.tiktok.com", LocketLinkCaption.nameFor(null, "https://vt.tiktok.com?x=1"));
        assertEquals("example.org", LocketLinkCaption.hostOf("http://example.org#top"));
        assertEquals("", LocketLinkCaption.hostOf("no scheme"));
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            longName.append("word ");
        }
        assertTrue(LocketLinkCaption.nameFor(longName.toString(), "https://a.b/c").length() <= 80);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void theChipBecomesALinkCaption() {
        Map<String, Object> other = map("overlay_id", "caption:time", "data", map("type", "time"));
        Map<String, Object> request = request(chip(), other);
        String before = new JSONObject(request).toString();
        LocketLinkCaption.Link link = new LocketLinkCaption.Link("xem nè", "https://vt.tiktok.com/ZSabc1234/", 0L);

        Map<String, Object> out = LocketLinkCaption.rewrite(request, link);

        assertNotNull(out);
        List<Object> overlays = overlaysOf(out);
        assertEquals(2, overlays.size());
        Map<String, Object> caption = (Map<String, Object>) overlays.get(0);
        assertEquals("caption:link", caption.get("overlay_id"));
        assertEquals("caption", caption.get("overlay_type"));
        assertEquals("xem nè", caption.get("alt_text"));
        Map<String, Object> data = (Map<String, Object>) caption.get("data");
        assertEquals("link", data.get("type"));
        assertEquals("xem nè", data.get("text"));
        assertEquals("https://vt.tiktok.com/ZSabc1234/", ((Map<String, Object>) data.get("payload")).get("url"));
        assertEquals("the look of the chip is kept", "#FFFFFFE6", data.get("text_color"));
        assertSame(other, overlays.get(1));
        Map<String, Object> outData = (Map<String, Object>) out.get("data");
        assertEquals("abc", outData.get("md5"));
        assertEquals(Arrays.asList("u1"), outData.get("recipients"));
        assertEquals("the request that came in is not changed", before, new JSONObject(request).toString());
    }

    @Test
    public void aChipWithoutALinkIsTakenOut() {
        Map<String, Object> other = map("overlay_id", "caption:time", "data", map("type", "time"));
        Map<String, Object> out = LocketLinkCaption.rewrite(request(chip(), other), null);
        assertNotNull(out);
        assertEquals(1, overlaysOf(out).size());
        assertSame(other, overlaysOf(out).get(0));
        assertTrue(overlaysOf(LocketLinkCaption.rewrite(request(chip()), null)).isEmpty());
    }

    @Test
    public void otherRequestsAreLeftAlone() {
        Map<String, Object> text = map("overlay_id", "caption:standard", "data", map("type", "standard", "text", "hi"));
        assertNull(LocketLinkCaption.rewrite(request(text), null));
        assertNull(LocketLinkCaption.rewrite(request(text, chip()), null)); // only the first caption counts
        assertNull(LocketLinkCaption.rewrite(request(), null));
        assertNull(LocketLinkCaption.rewrite(map("data", map("md5", "x")), null));
        assertNull(LocketLinkCaption.rewrite(map("data", "text"), null));
        assertNull(LocketLinkCaption.rewrite(map(), null));
        assertNull(LocketLinkCaption.rewrite(null, null));
        assertFalse(LocketLinkCaption.hasChip(request(text)));
        assertTrue(LocketLinkCaption.hasChip(request(chip())));
    }

    @Test
    public void aRetriedUploadSendsTheSameLinkAgain() {
        LocketLinkCaption.Link link = new LocketLinkCaption.Link("a", "https://a.b/c", 1000L);
        assertSame(link, LocketLinkCaption.linkFor("md5-retry", link, 2000L));
        assertSame("the same photo again, nothing newly entered", link, LocketLinkCaption.linkFor("md5-retry", null, 3000L));
        assertNull(LocketLinkCaption.linkFor("md5-other", null, 3000L));
        assertNull(LocketLinkCaption.linkFor(null, null, 3000L));
        LocketLinkCaption.Link old = new LocketLinkCaption.Link("b", "https://a.b/d", 0L);
        assertNull("a link entered long ago is not sent by surprise",
                LocketLinkCaption.linkFor("md5-late", old, 60L * 60L * 1000L));
    }

    @Test
    public void theCaptionRowGetsTheChipBehindTheTextCaption() throws Exception {
        String with = LocketCaptionPresets.buildOverlayItemsJson(false, false, "", true,
                false, false, false, true, true, true, true, true, true, "Thêm một liên kết");
        JSONArray items = new JSONArray(with).getJSONObject(0).getJSONArray("items");
        assertEquals("caption:standard", items.getJSONObject(0).getString("overlay_id"));
        JSONObject chip = items.getJSONObject(1);
        assertEquals(LocketLinkCaption.OVERLAY_ID, chip.getString("overlay_id"));
        assertEquals("remote", chip.getString("source"));
        assertEquals("Thêm một liên kết", chip.getJSONObject("caption").getString("text"));
        assertEquals("caption:music", items.getJSONObject(2).getString("overlay_id"));

        String without = LocketCaptionPresets.buildOverlayItemsJson(false, false, "", true,
                false, false, false, true, true, true, true, true, true);
        assertFalse(without.contains("caption:link"));
        assertEquals("only the chip is added", items.length() - 1,
                new JSONArray(without).getJSONObject(0).getJSONArray("items").length());
    }

    @Test
    public void theChipIsKnownByItsText() {
        String label = "Thêm một liên kết";
        assertTrue(LocketLinkCaption.isChipText(label, label));
        assertTrue(LocketLinkCaption.isChipText("  " + label + " ", label));
        assertTrue("icon in the same text", LocketLinkCaption.isChipText("\uD83D\uDD17 " + label, label));
        assertFalse("a sentence about it", LocketLinkCaption.isChipText("Bấm vào mục " + label, label));
        assertFalse(LocketLinkCaption.isChipText(label + " nữa", label));
        assertFalse(LocketLinkCaption.isChipText("Thêm một tin nhắn", label));
        assertFalse(LocketLinkCaption.isChipText(null, label));
        assertFalse(LocketLinkCaption.isChipText("", ""));
    }

    @Test
    public void itStaysOffUntilSwitchedOn() {
        assertFalse(LocketPatchFeature.LINK_CAPTION.defaultEnabled);
        assertEquals("postMomentV2", LocketLinkCaption.FUNCTION);
    }
}
