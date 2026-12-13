package ru.namaz.widget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Gets the installer's answer: either "ask the user" or the result of the update. Same as dom-phone. */
public final class InstallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        MainActivity screen = MainActivity.top;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null) {
                tell(c, screen, "Установщик Android не показал окно подтверждения.");
            } else if (screen != null) {
                // the settings screen opens the window itself: HyperOS drops windows opened from the background part of an app
                screen.confirmInstall(confirm);
            } else {
                try {
                    c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException e) {
                    Store.put(c, "install_msg", "Не удалось показать окно установки: " + e.getMessage());
                }
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            tell(c, screen, "Готово: обновление установлено.");
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            tell(c, screen, "Обновление отменено.");
        } else {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            tell(c, screen, "Обновление не установилось (" + status + ")" + (m == null ? "." : ": " + m));
        }
    }

    /** Shows the text at once when the settings screen is open, otherwise keeps it for the next time. */
    private static void tell(Context c, MainActivity screen, String text) {
        if (screen != null) screen.say(text);
        else Store.put(c, "install_msg", text);
    }
}
