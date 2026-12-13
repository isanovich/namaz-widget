package ru.namaz.widget;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

/**
 * "Обновить": the latest GitHub release of the project carries version.json {"code": 2, "name": "0.2.0"} and namaz.apk.
 * Every build is signed with the same key, so Android installs the new apk over the old one (after its own
 * confirmation window: an app that is not from a store cannot update itself silently). Same as dom-phone.
 */
final class Updater {
    private Updater() {}

    static final String LATEST = "https://github.com/isanovich/namaz-widget/releases/latest/download/";
    static final String APK = "namaz.apk";

    static final class Info {
        final long code;
        final String name;

        Info(long code, String name) {
            this.code = code;
            this.name = name;
        }
    }

    static Info latest() throws IOException {
        HttpURLConnection h = open(LATEST + "version.json", 10000);
        try (InputStream in = h.getInputStream()) {
            JSONObject j = new JSONObject(new String(read(in, 100_000), StandardCharsets.UTF_8));
            return new Info(j.optLong("code", 0), j.optString("name", "?"));
        } catch (org.json.JSONException e) {
            throw new IOException("непонятный ответ GitHub");
        } finally {
            h.disconnect();
        }
    }

    /** Downloads the latest apk into the app cache. */
    static File download(Context c) throws IOException {
        File out = new File(c.getCacheDir(), "update.apk");
        HttpURLConnection h = open(LATEST + APK, 30000);
        try (InputStream in = h.getInputStream(); OutputStream o = new FileOutputStream(out)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        } finally {
            h.disconnect();
        }
        return out;
    }

    /** Hands the file to the system installer; InstallReceiver gets its answer (the confirmation window, then the result). */
    static void install(Context c, File apk) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        // drop what earlier attempts left behind, so that only one update is ever waiting for an answer
        for (PackageInstaller.SessionInfo old : pi.getMySessions()) {
            try {
                pi.abandonSession(old.getSessionId());
            } catch (RuntimeException ignored) {
                // already gone
            }
        }
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(sp);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream o = s.openWrite(APK, 0, apk.length()); InputStream in = new FileInputStream(apk)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                s.fsync(o);
            }
            Intent back = new Intent(c, InstallReceiver.class).setAction("ru.namaz.widget.INSTALL");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, back, flags).getIntentSender());
        }
    }

    /** A short reason for the settings screen. */
    static String reason(Exception e) {
        if (e instanceof UnknownHostException) return "нет связи с интернетом";
        if (e instanceof SocketTimeoutException) return "GitHub долго не отвечает, попробуйте позже";
        String m = e.getMessage();
        return m == null || m.isEmpty() ? e.getClass().getSimpleName() : m;
    }

    static long versionCode(Context c) {
        PackageInfo p = info(c);
        if (p == null) return 0;
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : versionCodeOld(p);
    }

    @SuppressWarnings("deprecation")
    private static long versionCodeOld(PackageInfo p) {
        return p.versionCode;
    }

    static String versionName(Context c) {
        PackageInfo p = info(c);
        return p == null || p.versionName == null ? "?" : p.versionName;
    }

    private static PackageInfo info(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        } catch (Exception e) {
            return null;
        }
    }

    private static HttpURLConnection open(String url, int readTimeoutMs) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(readTimeoutMs);
        h.setInstanceFollowRedirects(true);
        h.setUseCaches(false);
        int code = h.getResponseCode();
        if (code != 200) {
            h.disconnect();
            throw new IOException(code == 404 ? "на GitHub ещё нет выпуска" : "GitHub ответил " + code);
        }
        return h;
    }

    private static byte[] read(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
            if (b.size() > limit) throw new IOException("слишком длинный ответ");
        }
        return b.toByteArray();
    }
}
