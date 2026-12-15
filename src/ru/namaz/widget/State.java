package ru.namaz.widget;

import android.content.Context;

import java.util.Calendar;

/**
 * What the widget shows at a moment, and when that changes next.
 * NEXT - counting down to the next azan (or to the sunrise after Fajr);
 * WAIT - the azan has been called, counting down to the iqamah;
 * IQ   - the green "АЗАН" for 10 s right at every azan (azanOnly), and the green "ИКАМАТ" for 10 s at the iqamah.
 * Maghrib has no iqamah: after its "АЗАН" the countdown goes on to Isha.
 * Same logic as stateAt() in "Виджет намазы - редизайн.html" and the mosque board.
 */
final class State {
    static final int NEXT = 0, WAIT = 1, IQ = 2;

    int kind;
    /** The prayer (index in Prayers) the widget talks about. */
    int i;
    /** IQ right at an azan: "АЗАН" instead of "ИКАМАТ". */
    boolean azanOnly;
    /** After Isha: tomorrow's Fajr, and the timetable shows tomorrow. */
    boolean tomorrow;
    /** Countdown target, wall clock ms (NEXT and WAIT). */
    long until;
    /** The six times shown (minutes after midnight) and the same as moments (ms): today, or tomorrow when `tomorrow`. */
    int[] times;
    long[] at;
    long now;
    /** Now as a calendar, for the date line. */
    Calendar today;
    /** The next moment the picture changes: an azan, 10 s after it, the sunrise, an iqamah, 10 s after it, or midnight. */
    long next;

    private State() {}

    static State at(Context c, long now) {
        State s = new State();
        s.now = now;
        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(now);
        s.today = today;
        int[] t = Times.day(c, today);
        long[] at = moments(today, t);
        Calendar tom = (Calendar) today.clone();
        tom.add(Calendar.DAY_OF_MONTH, 1);
        int[] t2 = Times.day(c, tom);
        long[] at2 = moments(tom, t2);

        long next = startOfDay(tom); // midnight: the date changes
        next = Math.min(next, firstChange(now, at));
        next = Math.min(next, firstChange(now, at2));
        s.next = next;

        // green "АЗАН" 10 s -> countdown to the iqamah -> green "ИКАМАТ" 10 s
        for (int i = 0; i < Prayers.COUNT; i++) {
            if (i == Prayers.SUNRISE) continue;
            long azan = at[i];
            if (now >= azan && now < azan + Prayers.SHOW_MS) {
                s.set(IQ, i, t, at);
                s.azanOnly = true;
                return s;
            }
            if (!Prayers.hasIqamah(i)) continue;
            long iq = azan + Prayers.iqMinutes(i) * 60_000L;
            if (now >= azan && now < iq) {
                s.set(WAIT, i, t, at);
                s.until = iq;
                return s;
            }
            if (now >= iq && now < iq + Prayers.SHOW_MS) {
                s.set(IQ, i, t, at);
                return s;
            }
        }
        for (int i = 0; i < Prayers.COUNT; i++) {
            if (at[i] > now) {
                s.set(NEXT, i, t, at);
                s.until = at[i];
                return s;
            }
        }
        s.set(NEXT, Prayers.FAJR, t2, at2);
        s.until = at2[Prayers.FAJR];
        s.tomorrow = true;
        return s;
    }

    private void set(int kind, int i, int[] times, long[] at) {
        this.kind = kind;
        this.i = i;
        this.times = times;
        this.at = at;
    }

    /** The first change of one day after `now`: each azan and 10 s after it, the sunrise, each iqamah and 10 s after it. */
    private static long firstChange(long now, long[] at) {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < Prayers.COUNT; i++) {
            best = earliest(best, now, at[i]);
            if (i != Prayers.SUNRISE) best = earliest(best, now, at[i] + Prayers.SHOW_MS);
            if (Prayers.hasIqamah(i)) {
                long iq = at[i] + Prayers.iqMinutes(i) * 60_000L;
                best = earliest(best, now, iq);
                best = earliest(best, now, iq + Prayers.SHOW_MS);
            }
        }
        return best;
    }

    private static long earliest(long best, long now, long t) {
        return t > now && t < best ? t : best;
    }

    /** Times of a day as moments; through the calendar so that a clock change inside the day is respected. */
    private static long[] moments(Calendar day, int[] t) {
        long[] r = new long[Prayers.COUNT];
        Calendar c = (Calendar) day.clone();
        for (int i = 0; i < Prayers.COUNT; i++) {
            c.set(Calendar.HOUR_OF_DAY, t[i] / 60);
            c.set(Calendar.MINUTE, t[i] % 60);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            r[i] = c.getTimeInMillis();
        }
        return r;
    }

    private static long startOfDay(Calendar day) {
        Calendar c = (Calendar) day.clone();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
}
