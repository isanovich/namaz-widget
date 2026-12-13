package ru.namaz.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

/**
 * Redraws the widgets: at our alarm (the next change of the picture), at a tap on a widget, after a restart and
 * an app update (alarms are gone then), and when the clock or the time zone changes (the countdown would be wrong).
 */
public final class Tick extends BroadcastReceiver {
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
        Render.all(c);
    }

    /** One alarm at the next change; a new one replaces the old. */
    static void schedule(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long now = System.currentTimeMillis();
        if (at <= now || at - now > 26 * 3_600_000L) at = now + 3_600_000L; // never happens; just in case
        PendingIntent pi = alarm(c);
        if (exact(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } else {
            // exact alarms not allowed (Android 12+ settings): may come a few minutes late, a tap on the widget fixes it
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(alarm(c));
    }

    /** Exact alarms are allowed: always before Android 12, then by the system setting (USE_EXACT_ALARM from Android 13). */
    static boolean exact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    private static PendingIntent alarm(Context c) {
        Intent i = new Intent(c, Tick.class).setAction(Render.TICK);
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
