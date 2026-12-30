package dev.better.qa.player;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.media.MediaBrowserService;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/** Тестовый плеер без звука: сессия, обложка, ход трека, фоновая служба. Поведение задаётся в манифесте. */
public class PlayerService extends MediaBrowserService {
    static final String TAG = "QaPlayer";
    private static final int NOTE = 1;
    private static final long DURATION = 180_000;
    private static final long ACTIONS = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
            | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaSession session;
    private boolean playing;
    private int track;
    private long base;
    private long since;

    private boolean flag(String name) {
        try {
            Bundle meta = getPackageManager().getApplicationInfo(getPackageName(), 128).metaData;
            return meta != null && meta.getBoolean(name);
        } catch (Exception e) {
            return false;
        }
    }

    /** Один на всё время: новый запрос отобрал бы фокус у прежнего, и плеер прервал бы сам себя. */
    private final AudioFocusRequest focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener(change -> { if (change < 0 && playing) play(false); }, handler).build();

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        session = new MediaSession(this, TAG);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { answer(true); }
            @Override public void onPause() { answer(false); }
            @Override public void onStop() { play(false); }
            @Override public void onSkipToNext() { skip(1); }
            @Override public void onSkipToPrevious() { skip(-1); }
            @Override public void onSeekTo(long to) { base = to; since = SystemClock.elapsedRealtime(); publish(); }
        }, handler);
        Intent open = new Intent(this, MainActivity.class);
        session.setSessionActivity(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));
        setSessionToken(session.getSessionToken());
        session.setActive(!flag("lazySession"));
        publish();
        Log.i(TAG, getPackageName() + " служба создана");
    }

    private long position() {
        long at = playing ? base + SystemClock.elapsedRealtime() - since : base;
        return Math.min(at, DURATION);
    }

    private static PlayerService running;

    static void pauseHidden() {
        if (running != null && running.playing) running.play(false);
    }

    /** Плеер на занятой машине: жив, но до команд доходит позже, чем лаунчер перестаёт ждать. */
    private void answer(boolean start) {
        boolean isSlow = Log.isLoggable("QaSlow." + getPackageName(), Log.DEBUG);
        handler.postDelayed(() -> play(start), isSlow ? 14_000 : 0);
    }

    private void play(boolean start) {
        if (start && (Log.isLoggable("QaSilent", Log.DEBUG) || Log.isLoggable("QaSilent." + getPackageName(), Log.DEBUG))) {
            Log.i(TAG, getPackageName() + " не отвечает");
            return;
        }
        base = position();
        since = SystemClock.elapsedRealtime();
        playing = start;
        Log.i(TAG, getPackageName() + (start ? " играет" : " пауза") + ", место " + base / 1000 + " с");
        if (start) {
            session.setActive(true);
            getSystemService(AudioManager.class).requestAudioFocus(focus);
            try {
                startForegroundService(new Intent(this, PlayerService.class));
                startForeground(NOTE, note());
            } catch (RuntimeException e) {
                Log.e(TAG, getPackageName() + " система не дала играть в фоне: " + e);
            }
        } else {
            stopForeground(false);
        }
        publish();
    }

    private void skip(int step) {
        track = Math.floorMod(track + step, 3);
        base = 0;
        since = SystemClock.elapsedRealtime();
        publish();
    }

    private Bitmap cover() {
        Bitmap image = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.drawColor(new int[] {Color.rgb(200, 60, 40), Color.rgb(40, 120, 200), Color.rgb(60, 160, 90)}[track]);
        Paint paint = new Paint(1);
        paint.setColor(Color.WHITE);
        paint.setTextSize(240);
        canvas.drawText(String.valueOf(track + 1), 190, 340, paint);
        return image;
    }

    private void publish() {
        String app = getApplicationInfo().loadLabel(getPackageManager()).toString();
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, app + ", трек " + (track + 1))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Исполнитель " + (track + 1))
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "Альбом")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, DURATION)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover()).build());
        session.setPlaybackState(new PlaybackState.Builder().setActions(ACTIONS)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, position(), playing ? 1f : 0f).build());
    }

    private Notification note() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("play", "play", NotificationManager.IMPORTANCE_LOW));
        return new Notification.Builder(this, "play").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("QA")
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && Intent.ACTION_MEDIA_BUTTON.equals(intent.getAction())) {
            startForeground(NOTE, note());
            session.getController().dispatchMediaButtonEvent(intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT));
        }
        return START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent root) {
        Log.i(TAG, getPackageName() + " задача убрана, играет=" + playing);
        if (!playing) stopSelf();
    }

    @Override public void onDestroy() {
        Log.i(TAG, getPackageName() + " служба остановлена");
        running = null;
        session.release();
        super.onDestroy();
    }

    @Override public BrowserRoot onGetRoot(String client, int uid, Bundle hints) {
        boolean own = client.equals(getPackageName());
        Log.i(TAG, getPackageName() + " подключается " + client);
        return own || !flag("strictBrowser") ? new BrowserRoot("root", null) : null;
    }

    @Override public void onLoadChildren(String parent, Result<List<MediaBrowser.MediaItem>> result) {
        List<MediaBrowser.MediaItem> items = new ArrayList<>();
        items.add(new MediaBrowser.MediaItem(new MediaDescription.Builder().setMediaId("1").setTitle("Трек 1").build(), 2));
        result.sendResult(items);
    }
}
