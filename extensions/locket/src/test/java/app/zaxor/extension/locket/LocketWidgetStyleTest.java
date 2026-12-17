// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketWidgetStyleTest.java
// Java / JUnit 4 / Home widget: night hours, weather text, friend colors and own frames

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class LocketWidgetStyleTest {

    @Test
    public void nightGoesAcrossMidnight() {
        assertTrue(LocketWidgetStyle.isNight(22, 22, 6));
        assertTrue(LocketWidgetStyle.isNight(0, 22, 6));
        assertTrue(LocketWidgetStyle.isNight(5, 22, 6));
        assertFalse(LocketWidgetStyle.isNight(6, 22, 6));
        assertFalse(LocketWidgetStyle.isNight(21, 22, 6));
        assertTrue(LocketWidgetStyle.isNight(1, 0, 7));
        assertFalse(LocketWidgetStyle.isNight(23, 0, 7));
        assertFalse("the same hour twice is no night", LocketWidgetStyle.isNight(8, 8, 8));
    }

    @Test
    public void theNextChangeIsTheNearestOfTheTwoHours() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.DECEMBER, 16, 21, 59, 59);
        now.set(Calendar.MILLISECOND, 0);
        long next = LocketWidgetStyle.nextChange(now.getTimeInMillis(), 22, 6);
        assertEquals(6_000L, next - now.getTimeInMillis());
        Calendar after = Calendar.getInstance();
        after.setTimeInMillis(LocketWidgetStyle.nextChange(next, 22, 6));
        assertEquals(6, after.get(Calendar.HOUR_OF_DAY));
        assertEquals(17, after.get(Calendar.DAY_OF_MONTH));
    }

    @Test
    public void everythingKeepsToTheSquareInTheMiddle() {
        assertEquals(20f, LocketWidgetStyle.spareDp(220, 180), 0f);
        assertEquals(0f, LocketWidgetStyle.spareDp(180, 220), 0f);
        assertEquals("the launcher gave no size", 0f, LocketWidgetStyle.spareDp(180, 0), 0f);
        assertEquals("the photo's own corners fit", 0f, LocketWidgetStyle.bleed(24f, 24f), 0f);
        assertTrue(LocketWidgetStyle.bleed(0f, 24f) > 24f * 0.2929f);
    }

    @Test
    public void darkerMeansMoreBlack() {
        assertEquals(0x73000000, LocketWidgetStyle.dimColor(45));
        assertEquals(0, LocketWidgetStyle.dimColor(0));
        assertEquals(LocketWidgetStyle.dimColor(90), LocketWidgetStyle.dimColor(200));
    }

    @Test
    public void weatherSurvivesSavingAndLoading() {
        LocketWidgetWeather.Sky sky = new LocketWidgetWeather.Sky(18.6d, "PartlyCloudy", false, 1234L);
        LocketWidgetWeather.Sky read = LocketWidgetWeather.Sky.read(sky.store());
        assertNotNull(read);
        assertEquals(19, read.degrees());
        assertEquals("ic_partly_cloudy_night", read.icon());
        assertEquals(1234L, read.time);
        assertNull(LocketWidgetWeather.Sky.read(""));
        assertNull(LocketWidgetWeather.Sky.read("x|Clear|true|1"));
        assertEquals("ic_cloud", new LocketWidgetWeather.Sky(1d, "Unheard", true, 1L).icon());
    }

    @Test
    public void theWeatherServiceGetsOnlyARoughPlace() {
        assertEquals("21.3,106.1", LocketWidgetWeather.roughly(21.27312d, 106.11984d));
        assertTrue(LocketWidgetWeather.isWithin(1_000L, 2_000L, 5_000L));
        assertFalse(LocketWidgetWeather.isWithin(1_000L, 7_000L, 5_000L));
        assertFalse("a clock that was set back", LocketWidgetWeather.isWithin(9_000L, 7_000L, 5_000L));
        assertFalse(LocketWidgetWeather.isWithin(0L, 7_000L, 50_000L));
    }

    @Test
    public void fiftyFriendsGetFiftyColors() {
        Set<Integer> colors = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            int color = LocketWidgetFriends.next(i);
            assertEquals(0xFF, color >>> 24);
            assertTrue("friend " + i, colors.add(color));
            assertTrue("white is only given by hand", color != 0xFFFFFFFF);
        }
    }

    @Test
    public void friendColorsSurviveSavingAndLoading() {
        Map<String, Integer> colors = new LinkedHashMap<>();
        colors.put("Nguyễn \"An\"", 0xFFFF6B8B);
        colors.put("Bình", LocketWidgetFriends.NONE);
        assertEquals(colors, LocketWidgetFriends.read(LocketWidgetFriends.write(colors)));
        assertTrue(LocketWidgetFriends.read("not json").isEmpty());
        assertEquals("An Nguyễn", LocketWidgetStyle.friendName(" An", "Nguyễn "));
        assertEquals("An", LocketWidgetStyle.friendName("An", null));
    }

    @Test
    public void aFrameIsSeeThroughWhenItsMiddleIs() {
        int n = 40;
        int[] points = new int[n * n];
        Arrays.fill(points, 0xFF336699);
        assertFalse(LocketWidgetFrames.isClearInside(points, n));
        for (int y = 5; y < 35; y++) {
            for (int x = 5; x < 35; x++) {
                points[y * n + x] = 0;
            }
        }
        assertTrue(LocketWidgetFrames.isClearInside(points, n));
    }

    @Test
    public void everythingIsOnFromTheStart() {
        assertEquals("true", LocketPatchOption.WIDGET_CLOCK.defaultValue);
        assertEquals("true", LocketPatchOption.WIDGET_WEATHER.defaultValue);
        assertEquals("true", LocketPatchOption.WIDGET_FRIEND_BORDER.defaultValue);
        assertEquals(LocketWidgetStyle.NIGHT_HOURS, LocketPatchOption.WIDGET_NIGHT.defaultValue);
        assertEquals("28", LocketPatchOption.WIDGET_CORNER_DP.defaultValue);
    }
}
