package ru.namaz.widget;

import android.content.Context;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;

/**
 * The yearly timetable built into the app: res/raw/namaz_YYYY.csv, a copy of data/namaz-YYYY-simferopol.csv
 * (date,imsak,sunrise,dhuhr,asr,maghrib,isha; local time). No network: a new year comes with a new version.
 */
final class Times {
    private Times() {}

    static final int FIRST_YEAR = 2026;

    private static int cachedYear = -1;
    /** Index month * 32 + day (month from 0) -> six times in minutes after midnight. */
    private static int[][] cached;

    /** The year whose timetable is used for `year`: the year itself, else the latest earlier year the app has. */
    static int sourceYear(Context c, int year) {
        for (int y = year; y >= FIRST_YEAR; y--) {
            if (res(c, y) != 0) return y;
        }
        return FIRST_YEAR; // the phone clock is set before 2026
    }

    /** True when the app has no timetable for this year and shows an earlier year's times for the same dates. */
    static boolean borrowed(Context c, int year) {
        return sourceYear(c, year) != year;
    }

    /** Six times (minutes after midnight) for the date in cal. */
    static synchronized int[] day(Context c, Calendar cal) {
        int[][] t = load(c, sourceYear(c, cal.get(Calendar.YEAR)));
        int m = cal.get(Calendar.MONTH), d = cal.get(Calendar.DAY_OF_MONTH);
        // 29 February with a timetable from a non-leap year (or any gap): the nearest earlier day
        for (int k = 0; k < 40; k++) {
            int[] v = t[m * 32 + d];
            if (v != null) return v;
            if (--d < 1) {
                d = 31;
                if (--m < 0) m = 11;
            }
        }
        throw new IllegalStateException("no timetable around " + (cal.get(Calendar.MONTH) + 1) + "/" + cal.get(Calendar.DAY_OF_MONTH));
    }

    private static int res(Context c, int y) {
        return c.getResources().getIdentifier("namaz_" + y, "raw", c.getPackageName());
    }

    private static int[][] load(Context c, int y) {
        if (y == cachedYear && cached != null) return cached;
        int id = res(c, y);
        if (id == 0) throw new IllegalStateException("no timetable for " + y);
        int[][] t = new int[12 * 32][];
        int days = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getResources().openRawResource(id), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || !Character.isDigit(line.charAt(0))) continue; // header
                String[] f = line.split(",");
                if (f.length < 7 || f[0].length() < 10) continue;
                int month = Integer.parseInt(f[0].substring(5, 7)) - 1;
                int dayOfMonth = Integer.parseInt(f[0].substring(8, 10));
                int[] v = new int[Prayers.COUNT];
                for (int i = 0; i < Prayers.COUNT; i++) v[i] = minutes(f[i + 1]);
                t[month * 32 + dayOfMonth] = v;
                days++;
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("timetable " + y + ": " + e.getMessage(), e);
        }
        if (days < 365) throw new IllegalStateException("timetable " + y + ": only " + days + " days");
        cached = t;
        cachedYear = y;
        return t;
    }

    /** "06:47" -> 407. */
    static int minutes(String s) {
        s = s.trim();
        int k = s.indexOf(':');
        return Integer.parseInt(s.substring(0, k)) * 60 + Integer.parseInt(s.substring(k + 1));
    }
}
