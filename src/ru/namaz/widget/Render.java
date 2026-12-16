package ru.namaz.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

/**
 * Draws the three widgets (RemoteViews) for the current State. Every second only the clock (TextClock) and the
 * countdown (Chronometer) change, by the phone itself; this class runs only at the moments of change (Tick).
 * Theme: layouts and drawables that use themed colours have fixed copies name_d / name_l (tools/make_themes.mjs).
 */
final class Render {
    private Render() {}

    static final String TICK = "ru.namaz.widget.TICK";
    static final String REFRESH = "ru.namaz.widget.REFRESH";
    private static final String TAG = "namaz";
    private static final int WHITE = 0xFFFFFFFF;
    private static final int LINE_ON_GREEN = 0x47FFFFFF;   // the thin line of 4x2 on the green card

    private static final int[][] ROWS = {
            {R.id.r0, R.id.r0_name, R.id.r0_az, R.id.r0_iq},
            {R.id.r1, R.id.r1_name, R.id.r1_az, R.id.r1_iq},
            {R.id.r2, R.id.r2_name, R.id.r2_az, R.id.r2_iq},
            {R.id.r3, R.id.r3_name, R.id.r3_az, R.id.r3_iq},
            {R.id.r4, R.id.r4_name, R.id.r4_az, R.id.r4_iq},
            {R.id.r5, R.id.r5_name, R.id.r5_az, R.id.r5_iq},
    };

    /** Redraws every widget of the app and sets the alarm for the next change; with no widgets the alarm is removed. */
    static synchronized void all(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] w42 = ids(c, m, Widget42.class), w43 = ids(c, m, Widget43.class), w22 = ids(c, m, Widget22.class);
        if (w42.length + w43.length + w22.length == 0) {
            Tick.cancel(c);
            return;
        }
        long now = System.currentTimeMillis();
        State s;
        try {
            s = State.at(c, now);
        } catch (RuntimeException e) {
            Log.e(TAG, "timetable", e);
            RemoteViews v = new RemoteViews(c.getPackageName(), t(c, R.layout.widget_msg));
            v.setTextViewText(R.id.msg, "Нет расписания: " + e.getMessage());
            v.setOnClickPendingIntent(R.id.root, tap(c));
            for (int[] list : new int[][] {w42, w43, w22}) {
                for (int id : list) m.updateAppWidget(id, v);
            }
            Tick.schedule(c, now + 3_600_000L);
            return;
        }
        for (int id : w42) update(m, id, () -> w42(c, s, size(m, id)));
        for (int id : w43) update(m, id, () -> w43(c, s, size(m, id)));
        for (int id : w22) update(m, id, () -> w22(c, s, size(m, id)));
        Tick.schedule(c, s.next);
    }

    private interface Builder {
        RemoteViews build();
    }

    /** One broken widget must not stop the others from being drawn. */
    private static void update(AppWidgetManager m, int id, Builder b) {
        try {
            m.updateAppWidget(id, b.build());
        } catch (RuntimeException e) {
            Log.e(TAG, "widget " + id, e);
        }
    }

    private static int[] ids(Context c, AppWidgetManager m, Class<?> provider) {
        int[] r = m.getAppWidgetIds(new ComponentName(c, provider));
        return r == null ? new int[0] : r;
    }

    /** Portrait size of a widget in dp, {width, height}; 0 when the launcher did not report it. */
    private static int[] size(AppWidgetManager m, int id) {
        Bundle o = m.getAppWidgetOptions(id);
        if (o == null) return new int[] {0, 0};
        return new int[] {o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)};
    }

    // ===== 4x2 =====

    static RemoteViews w42(Context c, State s, int[] size) {
        RemoteViews v = new RemoteViews(c.getPackageName(), t(c, R.layout.widget_42));
        boolean crh = Store.crh(c);
        boolean green = s.kind == State.IQ, wait = s.kind == State.WAIT;
        int text = col(c, R.color.w_text), text2 = col(c, R.color.w_text2);
        int accent = col(c, wait ? R.color.iq_text : R.color.az_text);

        // "одна карточка" (owner 16.12, picked in the mockup after 0.1.4): no tiles or cells inside the card - the row
        // "badge · Аср до азана", the countdown, one line "● Азан 14:45  ● Икамат 15:00". For the green 10 s
        // ("АЗАН" / "ИКАМАТ") the whole card turns green, as the 2x2 does. No "завтра": the board has none.
        v.setInt(R.id.root, "setBackgroundResource", green ? R.drawable.w22_ok : t(c, R.drawable.widget_bg));
        v.setInt(R.id.badge, "setBackgroundResource", green ? R.drawable.badge_s_ok : wait ? R.drawable.badge_s_iq : R.drawable.badge_s_az);
        v.setImageViewResource(R.id.icon, R.drawable.ic_timer);   // one sign for every prayer (owner 16.12), not the time of day
        countdown(v, s, accent);
        v.setInt(R.id.line, "setBackgroundColor", green ? LINE_ON_GREEN : col(c, R.color.w_line));

        int azan = s.times[s.i];
        boolean hasIq = Prayers.hasIqamah(s.i);
        v.setTextViewText(R.id.az_label, s.i == Prayers.SUNRISE ? Prayers.name(s.i, crh) : Prayers.AZAN);
        v.setTextViewText(R.id.az_time, Prayers.hm(azan));
        v.setTextViewText(R.id.iq_label, Prayers.IQAMAH);
        if (hasIq) v.setTextViewText(R.id.iq_time, Prayers.hm(azan + Prayers.iqMinutes(s.i)));
        for (int id : new int[] {R.id.iq_dot, R.id.iq_label, R.id.iq_time}) v.setViewVisibility(id, hasIq ? View.VISIBLE : View.GONE);
        // the time the countdown runs to is coloured; a passed azan goes grey; all white on the green card
        boolean toAzan = s.kind == State.NEXT || (green && s.azanOnly);
        v.setTextColor(R.id.az_label, green ? WHITE : text2);
        v.setTextColor(R.id.iq_label, green ? WHITE : text2);
        v.setTextColor(R.id.az_time, green ? WHITE : toAzan ? accent : text2);
        v.setTextColor(R.id.iq_time, green ? WHITE : toAzan ? text : accent);
        v.setInt(R.id.az_dot, "setColorFilter", green ? WHITE : col(c, R.color.az_text));
        v.setInt(R.id.iq_dot, "setColorFilter", green ? WHITE : col(c, R.color.iq_text));

        // Sizes by the launcher cell (owner's POCO: about 335 x 261 dp; the mockup: 320 x 200). k grows the texts on
        // tall widgets so the card does not look empty. The line of times must fit the width: its fixed part (dots,
        // gaps) is ~60 dp, the texts ~218 dp at 17 / 24. The digits: what is left of the height between the label
        // row (32) and the line of times (line, 9 dp, the times' line box), less the padding (25) and 8 dp of air,
        // as a line box of 1.17 em (Roboto without font padding); and "11:19:00" (~3.7 em) across the width.
        int w = size[0] > 0 ? size[0] : 320, h = size[1] > 0 ? size[1] : 200;
        float k = Math.max(0f, Math.min(1f, (h - 190) / 60f));
        float q = Math.min(1f + 0.12f * k, (w - 94) / 218f);
        int lab = Math.max(16, (int) (17 * q)), tim = Math.max(20, (int) (24 * q));
        float sub = 18 + 2 * k;
        float fs = (h - 25 - 32 - (10 + tim * 1.17f) - 8) / 1.17f;
        fs = Math.min(fs, (w - 34) / 3.75f);
        fs = Math.max(40f, Math.min(96f, (float) Math.floor(fs)));
        dp(v, R.id.cd, fs);
        dp(v, R.id.word, Math.round(fs * 0.82f));
        dp(v, R.id.label, sub);
        v.setTextViewText(R.id.label, boardLabel(s, crh, green ? WHITE : text, Math.round(sub + 3)));
        v.setTextColor(R.id.label, green ? WHITE : text2);
        for (int id : new int[] {R.id.az_label, R.id.iq_label}) dp(v, id, lab);
        for (int id : new int[] {R.id.az_time, R.id.iq_time}) dp(v, id, tim);

        v.setOnClickPendingIntent(R.id.root, tap(c));
        return v;
    }

    // ===== 4x3 =====

    static RemoteViews w43(Context c, State s, int[] size) {
        RemoteViews v = new RemoteViews(c.getPackageName(), t(c, R.layout.widget_43));
        boolean crh = Store.crh(c);
        boolean green = s.kind == State.IQ, wait = s.kind == State.WAIT;
        int text = col(c, R.color.w_text), text2 = col(c, R.color.w_text2), text3 = col(c, R.color.w_text3);
        int accent = col(c, wait ? R.color.iq_text : R.color.az_text);

        int w = size[0], h = size[1];
        // under 300 dp the date line goes first: the countdown and the timetable matter more
        v.setViewVisibility(R.id.hd, h == 0 || h >= 300 ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.date, Prayers.dateLong(s.today));
        v.setInt(R.id.root, "setBackgroundResource", t(c, green ? R.drawable.widget_bg_iq : R.drawable.widget_bg));
        hero(c, v, s, crh, accent);
        boolean narrow = w > 0 && w < 300;
        dp(v, R.id.cd, narrow ? 32 : 36);
        dp(v, R.id.word, narrow ? 26 : 30);
        v.setTextViewText(R.id.h_az, Prayers.AZAN);
        v.setTextViewText(R.id.h_iq, Prayers.IQAMAH);

        // the azan of the current prayer has passed (waiting for the iqamah or the iqamah is now): grey, the iqamah is coloured
        boolean azanDone = wait || (green && !s.azanOnly);
        for (int k = 0; k < Prayers.COUNT; k++) {
            int[] r = ROWS[k];
            boolean cur = k == s.i;
            boolean past = !cur && !s.tomorrow && s.at[k] <= s.now;
            v.setInt(r[0], "setBackgroundResource", cur ? t(c, wait ? R.drawable.row_iq : R.drawable.row_az) : 0);
            v.setTextViewText(r[1], styled(Prayers.name(k, crh), cur));
            v.setTextColor(r[1], past ? text2 : text);

            boolean azDone = cur && azanDone;
            v.setTextViewText(r[2], styled(Prayers.hm(s.times[k]), !past && !azDone));
            v.setTextColor(r[2], cur && !azDone ? accent : past || azDone ? text2 : text);

            if (Prayers.hasIqamah(k)) {
                v.setTextViewText(r[3], styled(Prayers.hm(s.times[k] + Prayers.iqMinutes(k)), !past));
                v.setTextColor(r[3], azDone ? accent : past ? text2 : text);
            } else {
                v.setTextViewText(r[3], "—");
                v.setTextColor(r[3], text3);
            }
        }
        v.setOnClickPendingIntent(R.id.root, tap(c));
        return v;
    }

    // ===== 2x2 =====

    static RemoteViews w22(Context c, State s, int[] size) {
        RemoteViews v = new RemoteViews(c.getPackageName(), t(c, R.layout.widget_22));
        boolean crh = Store.crh(c);
        boolean green = s.kind == State.IQ, wait = s.kind == State.WAIT;
        int text = col(c, R.color.w_text), text2 = col(c, R.color.w_text2);
        int accent = col(c, wait ? R.color.iq_text : R.color.az_text);

        // the whole card is the hero; during "ИКАМАТ" / "АЗАН" it is green with white text
        v.setInt(R.id.root, "setBackgroundResource", green ? R.drawable.w22_ok : t(c, wait ? R.drawable.w22_iq : R.drawable.w22_az));
        badge(v, s);
        v.setTextColor(R.id.clock, green ? WHITE : text);
        v.setTextViewText(R.id.label, label(s, crh, green ? WHITE : text));
        v.setTextColor(R.id.label, green ? WHITE : text2);
        countdown(v, s, accent);

        int azan = s.times[s.i];
        String iqT = Prayers.hasIqamah(s.i) ? Prayers.hm(azan + Prayers.iqMinutes(s.i)) : "";
        String lead, value;
        if (green && s.azanOnly) {
            lead = Prayers.AT;
            value = Prayers.hm(azan);
        } else if (green) {
            lead = Prayers.STARTED_AT;
            value = iqT;
        } else if (wait) {
            lead = Prayers.AT;
            value = iqT;
        } else if (Prayers.hasIqamah(s.i)) {
            lead = Prayers.IQAMAH;
            value = iqT;
        } else {
            lead = Prayers.AT;
            value = Prayers.hm(azan);
        }
        SpannableStringBuilder sh = new SpannableStringBuilder(lead).append(' ');
        bold(sh, value, green ? WHITE : wait ? accent : text);
        v.setTextViewText(R.id.sh, sh);
        v.setTextColor(R.id.sh, green ? WHITE : text2);

        int w = size[0], h = size[1];
        boolean small = (w > 0 && w < 150) || (h > 0 && h < 165);
        dp(v, R.id.cd, small ? 28 : 32);
        dp(v, R.id.word, small ? 22 : 26);
        v.setOnClickPendingIntent(R.id.root, tap(c));
        return v;
    }

    // ===== shared parts =====

    /**
     * The hero tile of 4x3: a plain dark tile without the coloured glow (owner 16.12, no green plate under green
     * digits), green during "АЗАН" / "ИКАМАТ"; the label and the countdown.
     */
    private static void hero(Context c, RemoteViews v, State s, boolean crh, int accent) {
        boolean green = s.kind == State.IQ;
        v.setInt(R.id.hero, "setBackgroundResource", green ? R.drawable.hero_ok : t(c, R.drawable.tile));
        v.setTextViewText(R.id.label, label(s, crh, green ? WHITE : col(c, R.color.w_text)));
        v.setTextColor(R.id.label, green ? WHITE : col(c, R.color.w_text2));
        countdown(v, s, accent);
    }

    private static void badge(RemoteViews v, State s) {
        int bg = s.kind == State.IQ ? R.drawable.badge_ok : s.kind == State.WAIT ? R.drawable.badge_iq : R.drawable.badge_az;
        v.setInt(R.id.badge, "setBackgroundResource", bg);
        v.setImageViewResource(R.id.icon, R.drawable.ic_timer);
    }

    /**
     * 4x2, as on the mosque board: "<b>Аср</b> до азана", "<b>Аср</b> до икамата", "<b>Восход</b> через", "<b>Аср</b>";
     * the name is nameDp, a little bigger than the rest.
     */
    private static CharSequence boardLabel(State s, boolean crh, int nameColor, int nameDp) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        bold(b, Prayers.name(s.i, crh), nameColor);
        b.setSpan(new AbsoluteSizeSpan(nameDp, true), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (s.kind == State.NEXT) b.append(' ').append(s.i == Prayers.SUNRISE ? Prayers.IN : Prayers.TO_AZAN);
        else if (s.kind == State.WAIT) b.append(' ').append(Prayers.TO_IQAMAH);
        return b;
    }

    /** 4x3 and 2x2: "<b>Аср</b> через", "<b>Икамат Аср</b> через", or just "<b>Аср</b>" during the green "АЗАН" / "ИКАМАТ". */
    private static CharSequence label(State s, boolean crh, int nameColor) {
        String name = Prayers.name(s.i, crh);
        SpannableStringBuilder b = new SpannableStringBuilder();
        bold(b, s.kind == State.WAIT ? Prayers.IQAMAH + " " + name : name, nameColor);
        if (s.kind != State.IQ) b.append(' ').append(Prayers.IN);
        return b;
    }

    /**
     * The countdown runs on the phone (Chronometer in countdown mode, MM:SS or H:MM:SS); +999 ms makes it show
     * whole seconds rounded up, so it reaches 00:00 at the moment itself. During the green 10 s - the word instead.
     */
    private static void countdown(RemoteViews v, State s, int accent) {
        if (s.kind == State.IQ) {
            v.setChronometer(R.id.cd, SystemClock.elapsedRealtime(), null, false);
            v.setViewVisibility(R.id.cd, View.GONE);
            v.setTextViewText(R.id.word, s.azanOnly ? Prayers.AZAN_NOW : Prayers.IQAMAH_NOW);
            v.setTextColor(R.id.word, WHITE);
            v.setViewVisibility(R.id.word, View.VISIBLE);
        } else {
            long base = SystemClock.elapsedRealtime() + (s.until - System.currentTimeMillis()) + 999;
            v.setViewVisibility(R.id.word, View.GONE);
            v.setViewVisibility(R.id.cd, View.VISIBLE);
            v.setTextColor(R.id.cd, accent);
            v.setChronometerCountDown(R.id.cd, true);
            // Stop, then start: every update restarts the ticking from scratch. 0.1.0 froze after quick repeated
            // taps on 4x2 (cause not confirmed); a launcher that reuses the view may keep a chronometer that counts
            // itself running but has lost its one-second tick, and a plain "start" does nothing to such a one.
            v.setChronometer(R.id.cd, base, null, false);
            v.setChronometer(R.id.cd, base, null, true);
        }
    }

    private static CharSequence styled(String text, boolean bold) {
        if (!bold) return text;
        SpannableStringBuilder b = new SpannableStringBuilder(text);
        b.setSpan(new StyleSpan(Typeface.BOLD), 0, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return b;
    }

    private static void bold(SpannableStringBuilder b, String text, int color) {
        int start = b.length();
        b.append(text);
        b.setSpan(new StyleSpan(Typeface.BOLD), start, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        b.setSpan(new ForegroundColorSpan(color), start, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static void dp(RemoteViews v, int id, float size) {
        v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size);
    }

    /** A tap anywhere on a widget redraws it at once (in case a late alarm left the countdown behind). */
    private static PendingIntent tap(Context c) {
        Intent i = new Intent(c, Tick.class).setAction(REFRESH);
        return PendingIntent.getBroadcast(c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The fixed-theme copy of a resource (name_d / name_l) when there is one, else the resource itself. */
    static int t(Context c, int id) {
        String suffix = "light".equals(Store.theme(c)) ? "_l" : "_d";
        try {
            Resources r = c.getResources();
            int copy = r.getIdentifier(r.getResourceEntryName(id) + suffix, r.getResourceTypeName(id), c.getPackageName());
            return copy != 0 ? copy : id;
        } catch (Resources.NotFoundException e) {
            return id;
        }
    }

    /** A colour of the chosen theme. */
    static int col(Context c, int id) {
        return c.getColor(t(c, id));
    }
}
