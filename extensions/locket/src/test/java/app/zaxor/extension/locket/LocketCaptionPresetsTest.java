// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketCaptionPresetsTest.java
// Java / JUnit 4 / Unit tests for Vietnamese Viral Caption Pack JSON & 24/7 Monthly Rewind schedule

package app.zaxor.extension.locket;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LocketCaptionPresetsTest {

    @Test
    public void overlayItemsJsonContainsStockExtraVnAndCustomSections() {
        String json = LocketCaptionPresets.buildOverlayItemsJson(
                true,
                true,
                "🚀|Bay cao|#000000|#333333;🧋|Trà đào"
        );
        assertTrue(json.startsWith("[{\"section\":\"General\""));
        assertTrue(json.endsWith("]"));
        assertTrue(json.contains("\"caption:standard\""));
        assertTrue(json.contains("\"caption:fit_check\""));
        assertTrue(json.contains("\"caption:vn_slay\""));
        assertTrue(json.contains("Slay quá trời"));
        assertTrue(json.contains("Cà phê chill"));
        assertTrue(json.contains("Trend VN"));
        assertTrue(json.contains("\"caption:custom_0\""));
        assertTrue(json.contains("Bay cao"));
        assertTrue(json.contains("\"caption:custom_1\""));
        assertTrue(json.contains("Trà đào"));
        // Verify JSON escaping safety
        String escaped = LocketCaptionPresets.buildOverlayItemsJson(false, true, "✨|Quote \"test\" \\ ok");
        assertTrue(escaped.contains("Quote \\\"test\\\" \\\\ ok"));
        assertFalse(escaped.contains("\"caption:fit_check\""));
    }

    @Test
    public void monthlyRewindScheduleCoversEveryDayWithoutPreviousMonthOverlap() {
        for (int day = 1; day <= 31; day++) {
            String json = LocketCaptionPresets.buildMonthlyRewindScheduleJson(day);
            assertTrue(json.contains("\"opens_hours_before_month_turn\":0"));
            assertTrue(json.contains("\"time_zone\":\"current\""));
            assertTrue(json.contains("\"event_id_template\":\"rewind_monthly_#month#_#year#\""));
            assertTrue(json.contains("\"playback_config\":{}"));

            int start = json.indexOf("\"closes_hours_after_month_turn\":") + 32;
            int end = json.indexOf(',', start);
            int closesHours = Integer.parseInt(json.substring(start, end));
            // Must exceed elapsed hours in current month ((day-1)*24 + 24)
            assertTrue("day=" + day + " closes=" + closesHours, closesHours >= day * 24);
            // Must be strictly less than shortest previous month (28 days = 672h) + elapsed hours
            assertTrue("day=" + day + " closes=" + closesHours, closesHours < (28 + day - 1) * 24 + 24);
        }
    }

    @Test
    public void theYearlyRewindIsAnEventLocketsOwnCodecTakes() throws Exception {
        java.util.TimeZone zone = java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
        java.util.Calendar now = java.util.Calendar.getInstance(zone);
        now.clear();
        now.set(2026, java.util.Calendar.DECEMBER, 24, 21, 30, 0);
        org.json.JSONObject event = new org.json.JSONObject(LocketCaptionPresets.buildYearlyRewindEventJson(now));
        assertEquals("rewind_yearly_2026", event.getString("uid"));
        // Locket takes an event over the month's own Rewind only when the event names that month, and the month
        // on offer under the mod's schedule is the one before this one. The codec wants "yyyy-MM".
        assertEquals("2026-11", event.getString("override_monthly_schedule"));
        assertTrue(event.getString("override_monthly_schedule").matches("^\\d{4}-(0[1-9]|1[0-2])$"));
        // On offer now: from yesterday for a week.
        long at = now.getTimeInMillis();
        assertTrue(event.getLong("start_at") < at && at < event.getLong("end_at"));
        assertEquals("full", event.getString("fetch_mode"));
        // The photos come from 1 January, local time, to now.
        org.json.JSONObject playback = event.getJSONObject("playback_config");
        java.util.Calendar first = java.util.Calendar.getInstance(zone);
        first.clear();
        first.set(2026, java.util.Calendar.JANUARY, 1, 0, 0, 0);
        assertEquals(first.getTimeInMillis(), playback.getLong("absolute_start_date"));
        assertEquals(at, playback.getLong("absolute_end_date"));
        assertEquals("Rewind 2026", playback.getString("title"));
        assertEquals("rewind_yearly_2026", playback.getString("campaign"));
        assertFalse("Locket's own limit of photos applies", playback.has("moment_count"));
        assertEquals("Rewind 2026", event.getJSONObject("widget_config").getString("title"));
    }

    @Test
    public void inJanuaryTheYearThatJustEndedIsLookedBackOn() throws Exception {
        java.util.TimeZone zone = java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
        java.util.Calendar january = java.util.Calendar.getInstance(zone);
        january.clear();
        january.set(2027, java.util.Calendar.JANUARY, 3, 9, 0, 0);
        assertEquals(2026, LocketCaptionPresets.rewindYear(january));
        assertEquals("2026-12", LocketCaptionPresets.rewindMonthKey(january));
        org.json.JSONObject event = new org.json.JSONObject(LocketCaptionPresets.buildYearlyRewindEventJson(january));
        assertEquals("rewind_yearly_2026", event.getString("uid"));
        java.util.Calendar next = java.util.Calendar.getInstance(zone);
        next.clear();
        next.set(2027, java.util.Calendar.JANUARY, 1, 0, 0, 0);
        assertEquals("the whole year, not a day more", next.getTimeInMillis(),
                event.getJSONObject("playback_config").getLong("absolute_end_date"));
        java.util.Calendar march = java.util.Calendar.getInstance(zone);
        march.clear();
        march.set(2026, java.util.Calendar.MARCH, 31, 23, 0, 0);
        assertEquals(2026, LocketCaptionPresets.rewindYear(march));
        assertEquals("the last day of a long month still gives the month before", "2026-02",
                LocketCaptionPresets.rewindMonthKey(march));
        assertEquals("year", LocketCaptionPresets.REWIND_SPAN_YEAR);
    }
}
