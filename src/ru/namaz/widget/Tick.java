package ru.namaz.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Redraws the widgets: at our alarm (the next change of the picture), at a tap on a widget, after a restart and
 * an app update (alarms are gone then), and when the clock or the time zone changes (the countdown would be wrong).
 *
 * The alarm comes LEAD before the change and the app waits for the moment itself, awake (0.1.7): a late alarm
 * left the countdown running past zero ("−00:05", owner 16.12, at the iqamah) until the next redraw - the phone
 * counts the seconds, only the app can swap the countdown for "ИКАМАТ". This covers an alarm up to LEAD late;
 * if the phone does not wake the app at all (Xiaomi without "Автозапуск"), only the phone's settings help.
 */
public final class Tick extends BroadcastReceiver {
    /** How early the alarm comes. A receiver has about 10 s to finish, so the wait stays well under that. */
    static final long LEAD = 5_000;
    /** The moment of the change the alarm is for (wall clock ms), an extra of the alarm intent. */
    private static final String AT = "at";
    /** When a tap last redrew the widgets (elapsedRealtime). */
    private static long lastTap;

    @Override
    public void onReceive(Context c, Intent i) {
        if (Render.REFRESH.equals(i.getAction())) {
            // a burst of taps: one redraw is enough (0.1.0 froze the countdown after quick repeated taps)
            long now = SystemClock.elapsedRealtime();
            if (now - lastTap < 2000) return;
            lastTap = now;
        }
        if (Render.TICK.equals(i.getAction())) {
            long wait = i.getLongExtra(AT, 0) - System.currentTimeMillis();
            if (wait > 0 && wait <= LEAD + 1000) {
                // early, as planned: stay awake until the moment (+50 ms so that State sees the new state), then redraw
                Context app = c.getApplicationContext();
                PendingResult r = goAsync();
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    try {
                        Render.all(app);
                    } finally {
                        r.finish();
                    }
                }, wait + 50);
                return;
            }
        }
        Render.all(c);
    }

    /** One alarm, LEAD before the next change at `at`; a new one replaces the old. */
    static void schedule(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long now = System.currentTimeMillis();
        if (at <= now || at - now > 26 * 3_600_000L) at = now + 3_600_000L; // never happens; just in case
        long wake = at - LEAD > now ? at - LEAD : at; // the change is closer than LEAD: the alarm at the moment itself
        PendingIntent pi = alarm(c, at);
        if (exact(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wake, pi);
        } else {
            // exact alarms not allowed (Android 12+ settings): may come a few minutes late, a tap on the widget fixes it
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, wake, pi);
        }
    }

    static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(alarm(c, 0)); // extras do not matter when Android compares intents
    }

    /** Exact alarms are allowed: always before Android 12, then by the system setting (USE_EXACT_ALARM from Android 13). */
    static boolean exact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    private static PendingIntent alarm(Context c, long at) {
        Intent i = new Intent(c, Tick.class).setAction(Render.TICK).putExtra(AT, at);
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
