package ru.namaz.widget;

import java.util.Calendar;

/**
 * The six times of the day (columns of the owner's calendar) and the words the widget shows.
 * Index: 0 Fajr (Imsak), 1 sunrise, 2 Dhuhr, 3 Asr, 4 Maghrib, 5 Isha.
 */
final class Prayers {
    private Prayers() {}

    static final int FAJR = 0, SUNRISE = 1, DHUHR = 2, ASR = 3, MAGHRIB = 4, ISHA = 5;
    static final int COUNT = 6;

    static final String[] RU = {"Фаджр", "Восход", "Зухр", "Аср", "Магриб", "Иша"};
    /** Crimean Tatar, as in the header of the owner's calendar. */
    static final String[] CRH = {"Имсак", "Кунеш догъувы", "Уйле", "Экинди", "Акъшам", "Ятсы"};

    /** Minutes from the azan to the iqamah (owner: 30 at Fajr, 15 at the others). NONE: Maghrib has no iqamah, sunrise is not a prayer. */
    static final int NONE = -1;
    private static final int[] IQ = {30, NONE, 15, 15, NONE, 15};

    /** Time-of-day badge: dawn, sunrise, sun high, afternoon sun, sunset, crescent. */
    static final int[] ICON = {R.drawable.ic_dawn, R.drawable.ic_rise, R.drawable.ic_noon,
            R.drawable.ic_day, R.drawable.ic_set, R.drawable.ic_moon};

    /** How long the green "АЗАН" (at every azan) and "ИКАМАТ" stay: owner, 10 seconds, as on the mosque board. */
    static final long SHOW_MS = 10_000;

    // Interface words. No Crimean Tatar translation yet (the owner has to give it), so they stay Russian in both modes.
    static final String IN = "через";
    static final String TO_AZAN = "до азана";       // 4x2, as on the mosque board
    static final String TO_IQAMAH = "до икамата";
    static final String AZAN = "Азан";
    static final String IQAMAH = "Икамат";
    static final String IQAMAH_NOW = "ИКАМАТ";
    static final String AZAN_NOW = "АЗАН";
    static final String AT = "в";
    static final String STARTED_AT = "начался в";

    private static final String[] WD_SHORT = {"вс", "пн", "вт", "ср", "чт", "пт", "сб"};
    private static final String[] WD_LONG = {"воскресенье", "понедельник", "вторник", "среда", "четверг", "пятница", "суббота"};
    private static final String[] MON_SHORT = {"янв", "фев", "мар", "апр", "мая", "июн", "июл", "авг", "сен", "окт", "ноя", "дек"};
    private static final String[] MON_LONG = {"января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря"};

    static boolean hasIqamah(int i) { return IQ[i] > 0; }
    static int iqMinutes(int i) { return IQ[i]; }

    static String name(int i, boolean crh) { return crh ? CRH[i] : RU[i]; }

    /** "пн, 14 дек" for the clock cell of 4x2. */
    static String dateShort(Calendar c) {
        return WD_SHORT[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + MON_SHORT[c.get(Calendar.MONTH)];
    }

    /** "понедельник, 14 декабря" for the date line of 4x3. */
    static String dateLong(Calendar c) {
        return WD_LONG[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + c.get(Calendar.DAY_OF_MONTH) + " " + MON_LONG[c.get(Calendar.MONTH)];
    }

    /** Minutes after midnight as "06:05". */
    static String hm(int minutes) {
        int h = (minutes / 60) % 24, m = minutes % 60;
        return (h < 10 ? "0" : "") + h + ":" + (m < 10 ? "0" : "") + m;
    }
}
