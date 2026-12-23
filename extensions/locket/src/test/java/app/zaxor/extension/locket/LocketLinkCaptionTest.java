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
    public void aLinkMadeFromAPastedAddressIsLeftAsItIs() {
        Map<String, Object> made = map("overlay_id", "caption:link", "data",
                map("type", "link", "text", "xem", "payload", map("url", "https://vt.tiktok.com/ZSabc1234/")));
        assertTrue(LocketLinkCaption.hasFinishedLink(request(made)));
        assertFalse("the chip itself has no address yet", LocketLinkCaption.hasFinishedLink(request(chip())));
        assertFalse(LocketLinkCaption.hasFinishedLink(request(
                map("overlay_id", "caption:link", "data", map("type", "link", "payload", map("url", ""))))));
        assertFalse(LocketLinkCaption.hasFinishedLink(request()));
    }

    @Test
    public void anAnswerWithAnErrorIsARefusal() {
        assertNull(LocketLinkCaption.refusalIn(map("data", map("status", 200.0, "data", map("canonical_uid", "m1")))));
        assertNull(LocketLinkCaption.refusalIn(map("data", map("data", map()))));
        assertNull(LocketLinkCaption.refusalIn(map("data", map("status", 200.0, "errors", new ArrayList<>()))));
        String refused = LocketLinkCaption.refusalIn(
                map("data", map("status", 400.0, "errors", new ArrayList<>(Arrays.asList("invalid overlay")))));
        assertNotNull(refused);
        assertTrue(refused, refused.contains("400") && refused.contains("invalid overlay"));
        assertNotNull(LocketLinkCaption.refusalIn(
                map("data", map("status", 200.0, "errors", new ArrayList<>(Arrays.asList("x"))))));
        assertNull(LocketLinkCaption.refusalIn(map()));
        assertNull(LocketLinkCaption.refusalIn(null));
    }

    @Test
    public void theEndOfAPostIsReadFromTheCallOnItsPromise() {
        boolean[] refused = new boolean[1];
        // resolve(answer)
        assertNull(LocketLinkCaption.outcomeOf(new Object[] {map("data", map("status", 200.0))}, refused));
        assertFalse(refused[0]);
        assertNull(LocketLinkCaption.outcomeOf(new Object[] {null}, refused));
        String no = LocketLinkCaption.outcomeOf(new Object[] {map("data", map("status", 403.0))}, refused);
        assertTrue(no, no.contains("403"));
        assertTrue(refused[0]);
        // reject(code, message) and reject(code, message, throwable)
        String invalid = LocketLinkCaption.outcomeOf(new Object[] {"invalid-argument", "Bad overlay"}, refused);
        assertTrue(invalid, invalid.contains("invalid-argument") && invalid.contains("Bad overlay"));
        assertTrue("the server said no", refused[0]);
        String offline = LocketLinkCaption.outcomeOf(
                new Object[] {"unavailable", "UNAVAILABLE", new RuntimeException("Unable to resolve host")}, refused);
        assertTrue(offline, offline.contains("UNAVAILABLE") && offline.contains("Unable to resolve host"));
        assertFalse("no network is no refusal: the same post may be tried again", refused[0]);
        assertNotNull(LocketLinkCaption.outcomeOf(new Object[] {new RuntimeException("boom")}, refused));
        assertTrue(refused[0]);
        assertNull(LocketLinkCaption.outcomeOf(null, refused));
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            longText.append("0123456789");
        }
        assertTrue(LocketLinkCaption.outcomeOf(new Object[] {"internal", longText.toString()}, refused).length() < 420);
    }

    /** Shaped like React Native's Promise: one way to succeed, several to fail. */
    public interface FakePromise {
        void resolve(Object value);

        void reject(String code, String message);
    }

    @Test
    public void theStandInShowsEveryCallAndPassesItOn() {
        List<String> real = new ArrayList<>();
        FakePromise promise = new FakePromise() {
            @Override
            public void resolve(Object value) {
                real.add("resolve " + value);
            }

            @Override
            public void reject(String code, String message) {
                real.add("reject " + code + " " + message);
            }
        };
        List<Object[]> seen = new ArrayList<>();
        Object stand = LocketLinkCaption.standIn(promise, seen::add);
        assertTrue(stand instanceof FakePromise);
        ((FakePromise) stand).resolve("ok");
        ((FakePromise) stand).reject("invalid-argument", "no");
        assertEquals(Arrays.asList("resolve ok", "reject invalid-argument no"), real);
        assertEquals(2, seen.size());
        assertEquals("ok", seen.get(0)[0]);
        assertEquals("no", seen.get(1)[1]);
        assertNotNull("calls of Object are not shown to the watcher", stand.toString());
        assertEquals(2, seen.size());

        // A watcher that fails must not keep the answer from Locket.
        Object careless = LocketLinkCaption.standIn(promise, args -> {
            throw new IllegalStateException("watcher broke");
        });
        ((FakePromise) careless).resolve("still delivered");
        assertEquals("resolve still delivered", real.get(2));
        assertNull("nothing to stand in for", LocketLinkCaption.standIn(new Object(), seen::add));
    }

    @Test
    public void aRefusedPhotoGoesWithoutItsLinkNextTime() {
        LocketLinkCaption.Link link = new LocketLinkCaption.Link("a", "https://a.b/c", 1000L);
        assertSame(link, LocketLinkCaption.linkFor("md5-refused", link, 2000L));
        assertFalse(LocketLinkCaption.wasRefused("md5-refused"));
        LocketLinkCaption.markRefused("md5-refused");
        assertTrue(LocketLinkCaption.wasRefused("md5-refused"));
        assertNull("the link is forgotten with it", LocketLinkCaption.linkFor("md5-refused", null, 3000L));
        assertFalse(LocketLinkCaption.wasRefused("md5-other"));
        assertFalse(LocketLinkCaption.wasRefused(null));
        LocketLinkCaption.markRefused(null);
    }

    @Test
    public void aLinkCaptionFromElsewhereIsKnownByIdAndAddress() {
        assertEquals("caption:link|https://a.b/c", LocketLinkCaption.seenKey(
                "{\"overlayId\":\"caption:link\",\"data\":{\"type\":\"link\",\"text\":\"x\",\"payload\":{\"url\":\"https://a.b/c\"}}}"));
        assertEquals("some:id|https://a.b/c", LocketLinkCaption.seenKey(
                "{\"overlay_id\":\"some:id\",\"data\":{\"type\":\"link\",\"payload\":{\"url\":\"https://a.b/c\"}}}"));
        assertEquals("|", LocketLinkCaption.seenKey("{\"data\":{\"type\":\"link\"}}"));
        assertNull(LocketLinkCaption.seenKey("{\"data\":{\"type\":\"standard\",\"text\":\"hi\"}}"));
        assertNull(LocketLinkCaption.seenKey("{}"));
        assertNull(LocketLinkCaption.seenKey("not json"));
        assertEquals("locket:LinkCaption:", LocketBridgeDispatcher.TAG_LINK_SEEN);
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
