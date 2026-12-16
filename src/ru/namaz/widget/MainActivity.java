package ru.namaz.widget;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.Calendar;

/**
 * Settings screen, as in "Виджет намазы - редизайн.html": prayer names, widget theme, "Обновить" and the version.
 * Large and simple; text in sp here (unlike the widget), so a large system font makes it larger.
 */
public final class MainActivity extends Activity {
    /** The settings screen that is on top right now, for InstallReceiver; null when it is not visible. */
    static volatile MainActivity top;

    private static final String HINT = "Проверит, нет ли новой версии, скачает и поставит её.";

    private TextView msg, upd;
    private String lastMsg = HINT;
    private boolean busy;
    // colours of the chosen theme
    private int bg, card, line, tx, tx2, tx3, green;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        top = this;
        String m = Store.s(this, "install_msg", "");
        if (!m.isEmpty()) {
            lastMsg = m;
            Store.put(this, "install_msg", "");
        }
        build(); // notices may have changed (exact alarms allowed in the system settings)
        Render.all(this);
    }

    @Override
    protected void onPause() {
        if (top == this) top = null;
        super.onPause();
    }

    /** Called by InstallReceiver: Android wants the user to confirm the update. */
    void confirmInstall(Intent confirm) {
        runOnUiThread(() -> {
            try {
                startActivity(confirm);
                say("Подтвердите обновление в окне Android.");
            } catch (RuntimeException e) {
                say("Не удалось показать окно установки: " + e.getMessage());
            }
        });
    }

    /** The line under the "Обновить" button; from any thread. */
    void say(String text) {
        runOnUiThread(() -> {
            lastMsg = text;
            if (msg != null) msg.setText(text);
        });
    }

    // ===== screen =====

    private void build() {
        boolean light = "light".equals(Store.theme(this));
        bg = light ? 0xFFF1F4F8 : 0xFF0F141B;
        card = light ? 0xFFFFFFFF : 0xFF171D27;
        line = light ? 0x1F162238 : 0x17FFFFFF;
        tx = light ? 0xFF141C2A : 0xFFEEF1F5;
        tx2 = light ? 0xFF55606F : 0xFF9AA4B2;
        tx3 = light ? 0xFF8A94A3 : 0xFF6B7584;
        green = light ? 0xFF087F5B : 0xFF3AD6A0;
        bars(light);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(16), dp(18), dp(28));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.setFitsSystemWindows(true);
        scroll.addView(col);

        header(col);

        int year = Calendar.getInstance().get(Calendar.YEAR);
        if (Times.borrowed(this, year)) {
            notice(col, "Расписания на " + year + " год в приложении ещё нет: показаны времена "
                    + Times.sourceYear(this, year) + " года на те же даты. Нажмите «Обновить».", null, null);
        }
        if (!Tick.exact(this)) {
            notice(col, "Разрешите приложению точное время — иначе отсчёт на виджете может опаздывать.", "Разрешить", v -> {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
                } catch (RuntimeException e) {
                    say("Не удалось открыть настройки: " + e.getMessage());
                }
            });
        }
        // 0.1.7: a phone that does not wake the app at the iqamah leaves the countdown running past zero ("−00:05")
        if (!unrestricted()) {
            notice(col, "Разрешите приложению работать без ограничений батареи — иначе телефон может не разбудить его "
                    + "вовремя и отсчёт на виджете уйдёт в минус.", "Разрешить", v -> {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
                } catch (RuntimeException e) {
                    open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                }
            });
        }
        // Xiaomi, Redmi, POCO: without "Автозапуск" the phone does not wake the app; there is no way to read that
        // switch, so the notice stays until "Готово"
        if (xiaomi() && Store.s(this, "xiaomi_ok", "").isEmpty()) {
            notice(col, "На Xiaomi, Redmi и POCO ещё нужно: в настройках приложения включить «Автозапуск», "
                    + "а для батареи выбрать «Нет ограничений». Иначе отсчёт на виджете может уйти в минус.",
                    "Открыть", v -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))),
                    "Готово", v -> {
                        Store.put(this, "xiaomi_ok", "1");
                        build();
                    });
        }

        caption(col, "Названия намазов");
        LinearLayout names = card(col);
        boolean crh = Store.crh(this);
        option(names, "Русские", "Фаджр, Зухр, Аср…", !crh, false, v -> choose("lang", "ru"));
        option(names, "Крымскотатарские", "Имсак, Уйле, Экинди…", crh, true, v -> choose("lang", "crh"));

        caption(col, "Тема виджета");
        LinearLayout themes = card(col);
        option(themes, "Тёмная", null, !light, false, v -> choose("theme", "dark"));
        option(themes, "Светлая", null, light, true, v -> choose("theme", "light"));

        caption(col, "Обновление");
        upd = new TextView(this);
        upd.setText("Обновить");
        upd.setGravity(Gravity.CENTER);
        upd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        upd.setTypeface(Typeface.DEFAULT_BOLD);
        upd.setTextColor(0xFF052A1C);
        upd.setMinHeight(dp(58));
        upd.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable ub = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0xFF3AD6A0, 0xFF12B981});
        ub.setCornerRadius(dp(16));
        upd.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), ub, null));
        upd.setClickable(true);
        upd.setFocusable(true);
        upd.setAlpha(busy ? 0.6f : 1f);
        upd.setOnClickListener(v -> update());
        col.addView(upd, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        msg = text(lastMsg, 16, tx2, false);
        msg.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams mp = wrap();
        mp.setMargins(dp(4), dp(10), dp(4), 0);
        col.addView(msg, mp);

        setContentView(scroll);
    }

    private void bars(boolean light) {
        Window w = getWindow();
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        int flags = 0;
        if (light) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(flags);
        w.setBackgroundDrawable(new ColorDrawable(bg));
    }

    private void header(LinearLayout col) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout logo = new FrameLayout(this);
        GradientDrawable lb = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0xFF3AD6A0, 0xFF12B981});
        lb.setCornerRadius(dp(17));
        logo.setBackground(lb);
        ImageView sign = new ImageView(this);
        sign.setImageResource(R.drawable.ic_timer);
        logo.addView(sign, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        head.addView(logo, new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        tcol.addView(text(getString(R.string.app_name), 26, tx, true));
        TextView ver = text("Версия " + Updater.versionName(this), 16, tx2, false);
        tcol.addView(ver);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = dp(14);
        head.addView(tcol, tp);
        col.addView(head);
    }

    private void caption(LinearLayout col, String s) {
        TextView t = text(s, 16, tx2, false);
        LinearLayout.LayoutParams p = wrap();
        p.setMargins(dp(4), dp(20), dp(4), dp(8));
        col.addView(t, p);
    }

    private LinearLayout card(LinearLayout col) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(box(card, dp(18)));
        c.setClipToOutline(true);
        col.addView(c, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return c;
    }

    /** The app is exempt from the battery limits of Android (the system list "без ограничений"). */
    private boolean unrestricted() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    /** Xiaomi and its brands (Redmi, POCO): MIUI / HyperOS, with its own "Автозапуск". */
    private static boolean xiaomi() {
        for (String s : new String[] {Build.MANUFACTURER, Build.BRAND}) {
            String m = s == null ? "" : s.toLowerCase(java.util.Locale.ROOT);
            if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) return true;
        }
        return false;
    }

    /** Opens a system settings screen; says so when the phone has none. */
    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            say("Не удалось открыть настройки: " + e.getMessage());
        }
    }

    /** A notice card (no timetable for this year, exact alarms not allowed), with an optional button. */
    private void notice(LinearLayout col, String s, String button, View.OnClickListener on) {
        notice(col, s, button, on, null, null);
    }

    /** The same with a second, grey button to the right of the first ("Готово"). */
    private void notice(LinearLayout col, String s, String button, View.OnClickListener on, String button2, View.OnClickListener on2) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable b = box(0x26F98016, dp(18));
        b.setStroke(dp(1), 0x80F98016);
        c.setBackground(b);
        TextView t = text(s, 16, tx, false);
        t.setLineSpacing(0, 1.15f);
        c.addView(t);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        if (button != null) {
            TextView btn = text(button, 18, green, true);
            btn.setPadding(0, dp(10), dp(button2 != null ? 32 : 10), dp(2));
            btn.setOnClickListener(on);
            buttons.addView(btn, wrap());
        }
        if (button2 != null) {
            TextView btn = text(button2, 18, tx2, true);
            btn.setPadding(0, dp(10), dp(10), dp(2));
            btn.setOnClickListener(on2);
            buttons.addView(btn, wrap());
        }
        if (button != null || button2 != null) c.addView(buttons, wrap());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(16);
        col.addView(c, p);
    }

    /** One row of a choice: round mark, title and an optional example line. */
    private void option(LinearLayout card, String title, String sub, boolean on, boolean divider, View.OnClickListener click) {
        if (divider) {
            View d = new View(this);
            d.setBackgroundColor(line);
            card.addView(d, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22808080), null, new ColorDrawable(0xFFFFFFFF)));
        row.setClickable(true);
        row.setOnClickListener(click);

        FrameLayout mark = new FrameLayout(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setStroke(dp(2), on ? green : tx3);
        mark.setBackground(ring);
        if (on) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(green);
            dot.setBackground(d);
            mark.addView(dot, new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER));
        }
        row.addView(mark, new LinearLayout.LayoutParams(dp(26), dp(26)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = text(title, 19, tx, false);
        t1.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        texts.addView(t1);
        if (sub != null) {
            TextView t2 = text(sub, 16, tx2, false);
            t2.setPadding(0, dp(2), 0, 0);
            texts.addView(t2);
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tp.leftMargin = dp(13);
        row.addView(texts, tp);
        card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void choose(String key, String value) {
        if (value.equals(Store.s(this, key, ""))) return;
        Store.put(this, key, value);
        Render.all(this);
        build();
    }

    // ===== update =====

    private void update() {
        if (busy) return;
        busy = true;
        if (upd != null) upd.setAlpha(0.6f);
        say("Проверяю…");
        new Thread(() -> {
            try {
                Updater.Info latest = Updater.latest();
                if (latest.code <= Updater.versionCode(this)) {
                    say("У вас последняя версия — " + Updater.versionName(this) + ".");
                    return;
                }
                if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                    say("Есть версия " + latest.name + ". Разрешите этому приложению ставить обновления, "
                            + "вернитесь сюда и нажмите «Обновить» ещё раз.");
                    runOnUiThread(() -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                        } catch (RuntimeException ignored) {
                            // the text above says what to do
                        }
                    });
                    return;
                }
                say("Найдена версия " + latest.name + ". Скачиваю…");
                File f = Updater.download(this);
                say("Скачано. Сейчас Android спросит, обновить ли приложение.");
                Updater.install(this, f);
            } catch (Exception e) {
                say("Не получилось: " + Updater.reason(e) + ".");
            } finally {
                runOnUiThread(() -> {
                    busy = false;
                    if (upd != null) upd.setAlpha(1f);
                });
            }
        }, "namaz-update").start();
    }

    // ===== small helpers =====

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        d.setStroke(dp(1), line);
        return d;
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
