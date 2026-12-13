package ru.namaz.widget;

import android.content.Context;
import android.content.SharedPreferences;

/** The app's settings: names of the prayers and the widget theme. */
final class Store {
    private Store() {}

    static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("namaz", Context.MODE_PRIVATE);
    }

    static String s(Context c, String k, String d) { return p(c).getString(k, d); }
    static void put(Context c, String k, String v) { p(c).edit().putString(k, v).apply(); }

    /** Prayer names: "ru" (Фаджр, Зухр...) or "crh" (Имсак, Уйле...). */
    static String lang(Context c) { return s(c, "lang", "ru"); }
    static boolean crh(Context c) { return "crh".equals(lang(c)); }

    /** Widget theme: "dark" or "light". */
    static String theme(Context c) { return "light".equals(s(c, "theme", "dark")) ? "light" : "dark"; }
}
