package com.noamtoder.browser;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** A search bar for the home screen: tap it to search, or the microphone to search by voice. */
public class SearchWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.search_widget);
            v.setOnClickPendingIntent(R.id.w_root, open(c, "com.noamtoder.browser.SEARCH", 1));
            v.setOnClickPendingIntent(R.id.w_mic, open(c, "com.noamtoder.browser.VOICE", 2));
            m.updateAppWidget(id, v);
        }
    }
    static PendingIntent open(Context c, String action, int code) {
        Intent i = new Intent(action).setClass(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
