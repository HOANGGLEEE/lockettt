// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketCaptionEventsTest.java
// Java / JUnit 4 / Captions for the occasion: which event is on which day, and what goes into the caption list

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

public class LocketCaptionEventsTest {

    private static Calendar at(int year, int month, int day) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        calendar.clear();
        calendar.set(year, month - 1, day, 20, 0, 0);
        return calendar;
    }

    /** The events of a day as "id+daysPast", nearest first. */
    private static String on(Calendar day) {
        StringBuilder text = new StringBuilder();
        for (LocketCaptionEvents.Active active : LocketCaptionEvents.active(day)) {
            text.append(active.event.id).append(active.daysPast >= 0 ? "+" : "").append(active.daysPast).append(' ');
        }
        return text.toString().trim();
    }

    @Test
    public void christmasIsOnFromAWeekBeforeToTheDayAfter() {
        assertEquals("", on(at(2026, 12, 17)));
        assertEquals("xmas-7", on(at(2026, 12, 18)));
        assertEquals("xmas+0", on(at(2026, 12, 25)));
        assertEquals("xmas+1", on(at(2026, 12, 26)));
        // New Year takes over the day after: no day between the two is left without captions.
        assertEquals("newyear-5", on(at(2026, 12, 27)));
        assertEquals("newyear-4", on(at(2026, 12, 28)));
        assertEquals("newyear-5", LocketCaptionEvents.describe(at(2026, 12, 27)));
        assertEquals("none", LocketCaptionEvents.describe(at(2027, 1, 3)));
    }

    @Test
    public void theDaysAroundNewYearBelongToTheYearThatBegins() {
        assertEquals("newyear-2", on(at(2026, 12, 30)));
        LocketCaptionEvents.Active newYear = LocketCaptionEvents.active(at(2026, 12, 30)).get(0);
        assertEquals(2027, newYear.year);
        assertEquals("Chào 2027", newYear.cards(true)[0][2]);
        assertEquals("Hello 2027", newYear.cards(false)[0][2]);
        assertEquals("Tạm biệt 2026", newYear.cards(true)[3][2]);
        assertEquals("newyear+0", on(at(2027, 1, 1)));
        assertEquals("newyear+1", on(at(2027, 1, 2)));
        assertEquals("", on(at(2027, 1, 3)));
    }

    @Test
    public void tetAndMidAutumnFollowTheLunarCalendar() {
        assertEquals("tet+0", on(at(2026, 2, 17)));
        assertEquals("tet-7", on(at(2027, 1, 30)));
        assertEquals("tet+0", on(at(2027, 2, 6)));
        assertEquals("tet+4", on(at(2027, 2, 10)));
        assertEquals("", on(at(2027, 2, 11)));
        // In 2030 Vietnam's Tet is a day before China's.
        assertEquals("tet+0", on(at(2030, 2, 2)));
        assertEquals("midautumn-3", on(at(2026, 9, 22)));
        assertEquals("midautumn+0", on(at(2026, 9, 25)));
        assertEquals("", on(at(2026, 9, 26)));
        // Two events on one day: the nearer one comes first.
        assertEquals("valentine-2 tet-5", on(at(2026, 2, 12)));
    }

    @Test
    public void theFixedDaysOfTheYear() {
        assertEquals("valentine+0", on(at(2027, 2, 14)));
        assertEquals("women+0", on(at(2026, 3, 8)));
        assertEquals("reunification+0", on(at(2026, 4, 30)));
        assertEquals("reunification+1", on(at(2026, 5, 1)));
        assertEquals("children+0", on(at(2026, 6, 1)));
        assertEquals("national+0", on(at(2026, 9, 2)));
        assertEquals("vnwomen+0", on(at(2026, 10, 20)));
        assertEquals("halloween+0", on(at(2026, 10, 31)));
        assertEquals("teachers+0", on(at(2026, 11, 20)));
        assertEquals("an ordinary day has none", "", on(at(2026, 7, 10)));
        // A year the list of lunar days does not reach, on a machine without a lunar calendar: fixed days go on.
        assertEquals("xmas+0", on(at(2040, 12, 25)));
        assertTrue(LocketCaptionEvents.active(null).isEmpty());
    }

    @Test
    public void everyCaptionFitsACard() {
        int total = 0;
        for (LocketCaptionEvents.Event event : LocketCaptionEvents.EVENTS) {
            assertTrue(event.id, event.texts.length >= 2);
            for (String[] text : event.texts) {
                total++;
                assertEquals(3, text.length);
                assertFalse(text[0].isEmpty());
                assertTrue(text[1], !text[1].isEmpty() && text[1].length() <= 24);
                assertTrue(text[2], !text[2].isEmpty() && text[2].length() <= 24);
            }
        }
        assertEquals(12, LocketCaptionEvents.EVENTS.length);
        assertEquals(44, total);
    }

    @Test
    public void theGroupOfTheDayStandsRightBehindLocketsFirstGroup() {
        String plain = LocketCaptionPresets.buildOverlayItemsJson(true, true, "", true, false, false, false,
                true, true, true, true, true, true);
        String christmas = LocketCaptionPresets.buildOverlayItemsJson(true, true, "", true, false, false, false,
                true, true, true, true, true, true, at(2026, 12, 25));
        assertTrue(christmas.contains(
                "]},{\"section\":\"\uD83C\uDF84 Giáng sinh\",\"items\":[{\"overlay_id\":\"caption:ev_xmas_0\""));
        assertTrue(christmas.indexOf("Giáng sinh") < christmas.indexOf("Decorative"));
        assertTrue(christmas.contains("\"text\":\"Giáng sinh an lành\""));
        assertFalse(plain.contains("ev_xmas"));
        // On an ordinary day the list is what it always was.
        assertEquals(plain, LocketCaptionPresets.buildOverlayItemsJson(true, true, "", true, false, false, false,
                true, true, true, true, true, true, at(2026, 7, 10)));
        String english = LocketCaptionPresets.buildOverlayItemsJson(true, true, "", false, false, false, false,
                true, true, true, true, true, true, at(2026, 12, 25));
        assertTrue(english.contains("\uD83C\uDF84 Christmas"));
        assertTrue(english.contains("\"text\":\"Merry Christmas\""));
        List<LocketCaptionEvents.Active> on = LocketCaptionEvents.active(at(2026, 12, 25));
        assertEquals(6, on.get(0).cards(true).length);
        assertEquals("ev_xmas_0", on.get(0).cards(true)[0][0]);
    }
}
