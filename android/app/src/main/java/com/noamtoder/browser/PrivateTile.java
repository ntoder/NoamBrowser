package com.noamtoder.browser;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** A Quick Settings tile (swipe down from the top of the screen): opens a private tab. */
public class PrivateTile extends TileService {
    @SuppressWarnings("deprecation")
    @Override
    public void onClick() {
        Intent i = new Intent("com.noamtoder.browser.PRIVATE_TAB").setClass(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        else startActivityAndCollapse(i);
    }
}
