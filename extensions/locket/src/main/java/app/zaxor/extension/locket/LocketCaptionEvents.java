/*
 * Copyright (C) 2026 HoangLe (https://github.com/HOANGGLEEE)
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
// extensions/locket/src/main/java/app/zaxor/extension/locket/LocketCaptionEvents.java
// Java / Android API 26+ / Captions for the occasion: a group of caption cards that is there on the days of an event

package app.zaxor.extension.locket;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Captions that come with the calendar: at Christmas there are Christmas captions, before Tet there are Tet
 * captions, and on an ordinary day there are none. {@link LocketCaptionPresets} puts the group of each event that
 * is on at the top of Locket's caption list.
 *
 * <p>An event has a day and is on for some days before and after it. Most days are fixed dates. Tet and the
 * Mid-Autumn festival follow the lunar calendar: their dates for the next years are written down here as Vietnam
 * has them, and for later years the phone's own lunar calendar is asked ({@code android.icu.util.ChineseCalendar},
 * which may be a day off Vietnam's in a rare year; the event is on for several days, so it still shows).
 */
final class LocketCaptionEvents {

    enum Kind { FIXED, TET, MID_AUTUMN }

    static final String TEXT_COLOR = "#FFFFFFE6";

    static final class Event {
        final String id;
        final Kind kind;
        final int month;
        final int day;
        final int before;
        final int after;
        final String emoji;
        final String titleVi;
        final String titleEn;
        final String from;
        final String to;
        /** emoji, Vietnamese text, English text; "{year}" is the year of the event's day, "{last}" the one before. */
        final String[][] texts;

        Event(String id, Kind kind, int month, int day, int before, int after, String emoji, String titleVi,
                String titleEn, String from, String to, String[][] texts) {
            this.id = id;
            this.kind = kind;
            this.month = month;
            this.day = day;
            this.before = before;
            this.after = after;
            this.emoji = emoji;
            this.titleVi = titleVi;
            this.titleEn = titleEn;
            this.from = from;
            this.to = to;
            this.texts = texts;
        }

        String title(boolean vietnamese) {
            return emoji + " " + (vietnamese ? titleVi : titleEn);
        }
    }

    /** An event that is on today: which one, how many days its day is away (negative: still ahead), and its year. */
    static final class Active {
        final Event event;
        final int daysPast;
        final int year;

        Active(Event event, int daysPast, int year) {
            this.event = event;
            this.daysPast = daysPast;
            this.year = year;
        }

        /** The cards as {@link LocketCaptionPresets} writes them: id, emoji, text, two colours, text colour. */
        String[][] cards(boolean vietnamese) {
            String[][] cards = new String[event.texts.length][];
            for (int i = 0; i < cards.length; i++) {
                String text = event.texts[i][vietnamese ? 1 : 2]
                        .replace("{year}", String.valueOf(year))
                        .replace("{last}", String.valueOf(year - 1));
                cards[i] = new String[]{"ev_" + event.id + "_" + i, event.texts[i][0], text, event.from, event.to,
                        TEXT_COLOR};
            }
            return cards;
        }
    }

    static final Event[] EVENTS = {
            new Event("xmas", Kind.FIXED, 12, 25, 7, 1, "\uD83C\uDF84", "Giáng sinh", "Christmas", "#0B6E4F", "#C62828", new String[][]{
                    {"\uD83C\uDF84", "Giáng sinh an lành", "Merry Christmas"},
                    {"\uD83C\uDF85", "Noel này có nhau", "Christmas together"},
                    {"\uD83C\uDF81", "Quà Noel đâu", "Where is my gift"},
                    {"\u26C4", "Lạnh rồi, ôm đi", "Cold outside"},
                    {"\u2728", "Đi chơi Noel", "Christmas night out"},
                    {"\uD83D\uDD14", "Merry Christmas", "Jingle bells"},
            }),
            new Event("newyear", Kind.FIXED, 1, 1, 5, 1, "\uD83C\uDF86", "Năm mới", "New Year", "#1A2980", "#26D0CE", new String[][]{
                    {"\uD83C\uDF86", "Chào {year}", "Hello {year}"},
                    {"\uD83E\uDD42", "Năm mới vui vẻ", "Happy New Year"},
                    {"\u23F3", "Đếm ngược thôi", "Countdown"},
                    {"\uD83D\uDC4B", "Tạm biệt {last}", "Goodbye {last}"},
                    {"\uD83C\uDF05", "Khởi đầu mới", "Fresh start"},
            }),
            new Event("tet", Kind.TET, 0, 0, 7, 4, "\uD83E\uDDE7", "Tết", "Lunar New Year", "#B71C1C", "#F9A825", new String[][]{
                    {"\uD83E\uDDE7", "Chúc mừng năm mới", "Happy Lunar New Year"},
                    {"\uD83C\uDFE0", "Tết này về nhà", "Home for Tet"},
                    {"\uD83C\uDF38", "Đón Tết thôi", "Tet is here"},
                    {"\uD83D\uDCB0", "Lì xì đâu", "Lucky money"},
                    {"\uD83C\uDF8B", "An khang thịnh vượng", "Health and wealth"},
                    {"\uD83C\uDF3C", "Du xuân", "Spring outing"},
            }),
            new Event("valentine", Kind.FIXED, 2, 14, 2, 0, "\uD83D\uDC98", "Valentine", "Valentine", "#D81B60", "#FF8A80", new String[][]{
                    {"\uD83D\uDC98", "Happy Valentine", "Happy Valentine"},
                    {"\uD83C\uDF39", "Hẹn hò thôi", "Date night"},
                    {"\u2764", "Thương lắm", "Love you"},
                    {"\uD83C\uDF6B", "Sô-cô-la đâu", "Chocolate time"},
            }),
            new Event("women", Kind.FIXED, 3, 8, 1, 0, "\uD83C\uDF37", "8/3", "Women's Day", "#AD1457", "#F48FB1", new String[][]{
                    {"\uD83C\uDF37", "Mừng 8/3", "Happy Women's Day"},
                    {"\uD83D\uDC90", "Chúc chị em xinh đẹp", "To all the ladies"},
                    {"\uD83C\uDF39", "Hoa cho nàng", "Flowers for her"},
            }),
            new Event("reunification", Kind.FIXED, 4, 30, 1, 1, "\uD83C\uDDFB\uD83C\uDDF3", "Lễ 30/4", "Holiday 30/4", "#C62828", "#FBC02D", new String[][]{
                    {"\uD83C\uDDFB\uD83C\uDDF3", "Mừng 30/4", "Reunification Day"},
                    {"\uD83C\uDFD6", "Nghỉ lễ thôi", "Holiday time"},
                    {"\uD83C\uDF92", "Xách ba lô lên", "Pack and go"},
            }),
            new Event("children", Kind.FIXED, 6, 1, 0, 0, "\uD83C\uDF88", "1/6", "Children's Day", "#00897B", "#FFD54F", new String[][]{
                    {"\uD83C\uDF88", "Mừng 1/6", "Children's Day"},
                    {"\uD83C\uDF6D", "Mãi là em bé", "Forever a kid"},
            }),
            new Event("midautumn", Kind.MID_AUTUMN, 0, 0, 3, 0, "\uD83C\uDFEE", "Trung thu", "Mid-Autumn", "#E65100", "#FFB300", new String[][]{
                    {"\uD83C\uDFEE", "Trung thu vui vẻ", "Happy Mid-Autumn"},
                    {"\uD83E\uDD6E", "Phá cỗ thôi", "Mooncake time"},
                    {"\uD83C\uDF15", "Trăng tròn rồi", "Full moon"},
                    {"\uD83C\uDF91", "Rước đèn", "Lantern night"},
            }),
            new Event("national", Kind.FIXED, 9, 2, 1, 0, "\uD83C\uDDFB\uD83C\uDDF3", "Quốc khánh", "National Day", "#C62828", "#FDD835", new String[][]{
                    {"\uD83C\uDDFB\uD83C\uDDF3", "Mừng Quốc khánh", "National Day"},
                    {"\u2B50", "Tự hào Việt Nam", "Proud of Vietnam"},
                    {"\uD83C\uDF89", "Nghỉ lễ 2/9", "Holiday 2/9"},
            }),
            new Event("vnwomen", Kind.FIXED, 10, 20, 1, 0, "\uD83D\uDC90", "20/10", "Vietnamese Women's Day", "#C2185B", "#F8BBD0", new String[][]{
                    {"\uD83D\uDC90", "Mừng 20/10", "Vietnamese Women's Day"},
                    {"\uD83C\uDF38", "Chúc nàng xinh đẹp", "Stay beautiful"},
            }),
            new Event("halloween", Kind.FIXED, 10, 31, 3, 0, "\uD83C\uDF83", "Halloween", "Halloween", "#311B92", "#FF6F00", new String[][]{
                    {"\uD83C\uDF83", "Happy Halloween", "Happy Halloween"},
                    {"\uD83D\uDC7B", "Hù!", "Boo!"},
                    {"\uD83C\uDF6C", "Cho kẹo hay bị ghẹo", "Trick or treat"},
                    {"\uD83E\uDDDB", "Hóa trang thôi", "Costume time"},
            }),
            new Event("teachers", Kind.FIXED, 11, 20, 1, 0, "\uD83D\uDCDA", "20/11", "Teachers' Day", "#1565C0", "#64B5F6", new String[][]{
                    {"\uD83D\uDCDA", "Mừng 20/11", "Teachers' Day"},
                    {"\uD83C\uDF4E", "Tri ân thầy cô", "Thank you, teachers"},
            }),
    };

    /** Tet (the first day of the lunar year) and the Mid-Autumn festival in Vietnam: year, month, day, month, day. */
    static final int[][] LUNAR_DAYS = {
            {2025, 1, 29, 10, 6},
            {2026, 2, 17, 9, 25},
            {2027, 2, 6, 9, 15},
            {2028, 1, 26, 10, 3},
            {2029, 2, 13, 9, 22},
            {2030, 2, 2, 9, 12},
    };

    private LocketCaptionEvents() {
    }

    /** The events that are on at this moment, the one whose day is nearest first. */
    static List<Active> active(Calendar now) {
        List<Active> on = new ArrayList<>();
        if (now == null) {
            return on;
        }
        int year = now.get(Calendar.YEAR);
        long today = dayNumber(year, now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH));
        for (Event event : EVENTS) {
            // The days around New Year belong to the event of the year before or after.
            for (int y = year - 1; y <= year + 1; y++) {
                int[] date = dateOf(event, y);
                if (date == null) {
                    continue;
                }
                long past = today - dayNumber(y, date[0], date[1]);
                if (past >= -event.before && past <= event.after) {
                    on.add(new Active(event, (int) past, y));
                    break;
                }
            }
        }
        Collections.sort(on, new Comparator<Active>() {
            @Override
            public int compare(Active a, Active b) {
                return Integer.compare(Math.abs(a.daysPast), Math.abs(b.daysPast));
            }
        });
        return on;
    }

    /** For the log: the events that are on, as "newyear-4, tet-7", or "none". */
    static String describe(Calendar now) {
        StringBuilder out = new StringBuilder();
        for (Active active : active(now)) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(active.event.id).append(active.daysPast < 0 ? "" : "+").append(active.daysPast);
        }
        return out.length() == 0 ? "none" : out.toString();
    }

    /** Month and day of an event in a year, or {@code null} when it is not known for that year. */
    static int[] dateOf(Event event, int year) {
        if (event.kind == Kind.FIXED) {
            return new int[]{event.month, event.day};
        }
        for (int[] known : LUNAR_DAYS) {
            if (known[0] == year) {
                return event.kind == Kind.TET ? new int[]{known[1], known[2]} : new int[]{known[3], known[4]};
            }
        }
        return event.kind == Kind.TET ? lunarDay(year, 1, 1, 1, 19, 34) : lunarDay(year, 8, 15, 9, 1, 40);
    }

    /**
     * The day of a year on which the phone's lunar calendar shows this lunar month and day (not in a leap month),
     * looked for from a start date over so many days; {@code null} when the phone has no such calendar.
     */
    static int[] lunarDay(int year, int lunarMonth, int lunarDay, int fromMonth, int fromDay, int days) {
        try {
            Class<?> type = Class.forName("android.icu.util.ChineseCalendar");
            Object lunar = type.getConstructor().newInstance();
            java.lang.reflect.Method set = type.getMethod("setTimeInMillis", long.class);
            java.lang.reflect.Method get = type.getMethod("get", int.class);
            int leapField = type.getField("IS_LEAP_MONTH").getInt(null);
            Calendar day = Calendar.getInstance();
            day.clear();
            day.set(year, fromMonth - 1, fromDay, 12, 0, 0);
            for (int i = 0; i < days; i++) {
                set.invoke(lunar, Long.valueOf(day.getTimeInMillis()));
                int month = ((Integer) get.invoke(lunar, Integer.valueOf(Calendar.MONTH))).intValue() + 1;
                int dayOfMonth = ((Integer) get.invoke(lunar, Integer.valueOf(Calendar.DAY_OF_MONTH))).intValue();
                int leap = ((Integer) get.invoke(lunar, Integer.valueOf(leapField))).intValue();
                if (month == lunarMonth && dayOfMonth == lunarDay && leap == 0) {
                    return new int[]{day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH)};
                }
                day.add(Calendar.DAY_OF_MONTH, 1);
            }
        } catch (Throwable ignored) {
            // No lunar calendar here: the event is left out for that year.
        }
        return null;
    }

    /** Days since 1970-01-01 of a date in the calendar everybody uses; only differences are of interest. */
    static long dayNumber(int year, int month, int day) {
        long y = month <= 2 ? year - 1 : year;
        long era = (y >= 0 ? y : y - 399) / 400;
        long yearOfEra = y - era * 400;
        long dayOfYear = (153L * (month + (month > 2 ? -3 : 9)) + 2) / 5 + day - 1;
        long dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear;
        return era * 146097 + dayOfEra - 719468;
    }
}
