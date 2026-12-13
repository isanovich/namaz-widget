package ru.namaz.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/** Common part of the three widget sizes: any event redraws all widgets of the app (Render.all). */
public abstract class BaseWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        Render.all(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        Render.all(c); // the size changed: 4x3 may hide the date line, fonts adapt to narrow cells
    }

    @Override
    public void onDisabled(Context c) {
        Render.all(c); // the last widget of this size is gone: removes the alarm when no widgets are left at all
    }
}
