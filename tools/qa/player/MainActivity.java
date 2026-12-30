package dev.better.qa.player;

import android.app.Activity;
import android.content.ComponentName;
import android.media.browse.MediaBrowser;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

/** Экран только подключается к своей службе, как у настоящих плееров. Сам ничего не играет. */
public class MainActivity extends Activity {
    private MediaBrowser browser;

    private void log(String what) { Log.i(PlayerService.TAG, getPackageName() + " экран " + what + ", дисплей " + getDisplay().getDisplayId()); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText(getApplicationInfo().loadLabel(getPackageManager()));
        text.setTextSize(48);
        setContentView(text);
        browser = new MediaBrowser(this, new ComponentName(this, PlayerService.class), new MediaBrowser.ConnectionCallback(), null);
        log("создан");
    }

    @Override protected void onStart() { super.onStart(); browser.connect(); log("показан"); }
    @Override protected void onStop() { browser.disconnect(); log("скрыт"); super.onStop(); }
    @Override protected void onDestroy() { log("закрыт"); super.onDestroy(); }
}
