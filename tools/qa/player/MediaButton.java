package dev.better.qa.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class MediaButton extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Log.i(PlayerService.TAG, context.getPackageName() + " получил кнопку");
        try {
            context.startForegroundService(new Intent(intent).setComponent(null).setClass(context, PlayerService.class));
        } catch (RuntimeException e) {
            Log.e(PlayerService.TAG, context.getPackageName() + " система не дала запуститься: " + e);
        }
    }
}
