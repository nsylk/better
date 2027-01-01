package dev.better.qa.heavy;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Приложение с заданным поведением. Читает свойства при каждом создании экрана:
 * debug.qa.start_ms  держит главный поток в onCreate; debug.qa.draw_ms  не отдаёт первый кадр;
 * debug.qa.secure 1  запрещает снимки; debug.qa.crash_ms  падает через столько после показа.
 */
public class MainActivity extends Activity {
    private static int created;

    private static long prop(String name) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                Runtime.getRuntime().exec(new String[] {"getprop", "debug.qa." + name}).getInputStream()))) {
            String value = in.readLine();
            return value == null || value.isEmpty() ? 0 : Long.parseLong(value.trim());
        } catch (Exception error) { return 0; }
    }

    private static void log(String what) { Log.i("QaHeavy", what); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        created++;
        long startMs = prop("start_ms"), drawMs = prop("draw_ms"), crashMs = prop("crash_ms");
        log("создан " + created + ", дисплей " + getDisplay().getDisplayId() + ", старт " + startMs + ", кадр " + drawMs + ", падение " + crashMs);
        if (prop("secure") == 1) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (startMs > 0) SystemClock.sleep(startMs);
        TextView text = new TextView(this);
        text.setText("ТЯЖЁЛОЕ " + created);
        text.setTextSize(48);
        text.setTextColor(Color.BLACK);
        text.setBackgroundColor(0xFFF2F0F4);
        setContentView(text);
        if (drawMs > 0) {
            long readyAt = SystemClock.uptimeMillis() + drawMs;
            Handler main = new Handler(Looper.getMainLooper());
            text.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    if (SystemClock.uptimeMillis() >= readyAt) {
                        text.getViewTreeObserver().removeOnPreDrawListener(this);
                        log("первый кадр отдан");
                        return true;
                    }
                    main.postDelayed(text::invalidate, 200);
                    return false;
                }
            });
        }
        if (crashMs > 0) new Handler(Looper.getMainLooper()).postDelayed(() -> { throw new IllegalStateException("QaHeavy падает по заданию"); }, crashMs);
    }

    @Override protected void onResume() { super.onResume(); log("показан"); }
    @Override protected void onDestroy() { log("закрыт"); super.onDestroy(); }
}
