package dev.better.core.data.media

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Пустая служба: сам факт доступа к уведомлениям открывает список плееров. Уведомления не читаются.
 *
 * Живёт в отдельном процессе. Система поднимает её при загрузке и ждёт ответа 20 с, а главный поток лаунчера
 * в это время рисует первый кадр: зависшим считался бы лаунчер.
 */
class MediaAccessService : NotificationListenerService() {

    /** Доступ выдан или вернулся. Лаунчера может ещё не быть: он прочитает список сам. */
    override fun onListenerConnected() {
        sendBroadcast(Intent(ACTION_CONNECTED).setPackage(packageName))
    }

    internal companion object {
        const val ACTION_CONNECTED = "dev.better.core.data.MEDIA_ACCESS"
    }
}

/**
 * Следит за всеми открытыми плеерами через `MediaSessionManager`.
 *
 * Работает в своём потоке. Каждый плеер — это несколько запросов к системе, а сразу после включения машины
 * она отвечает секундами: в главном потоке один такой запрос держал бы экран.
 */
internal class SystemPlayerSessions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val artwork: ArtworkLoader,
) : PlayerSessions {

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, MediaAccessService::class.java)
    private val handler = Handler(HandlerThread("BetterPlayers").apply { start() }.looper)
    private val thread = handler.asCoroutineDispatcher()
    private var isListening = false
    private var tracked: List<Tracked> = emptyList()

    private val _sessions = MutableStateFlow<List<PlayerSession>?>(null)
    override val sessions: StateFlow<List<PlayerSession>?> = _sessions.asStateFlow()

    private val _isRead = MutableStateFlow(false)
    override val isRead: StateFlow<Boolean> = _isRead.asStateFlow()

    /** Пустой список приходит и тогда, когда доступ отняли: отказ виден, только если спросить самим. */
    private val changed = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        if (list.isNullOrEmpty()) readAll() else track(list)
    }

    init {
        val onConnected = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = reload()
        }
        ContextCompat.registerReceiver(
            context, onConnected, IntentFilter(MediaAccessService.ACTION_CONNECTED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        reload()
    }

    /** Вызывается и после выдачи доступа: до неё подписка на плееры запрещена. Результат виден в [sessions]. */
    fun reload() {
        handler.post {
            readAll()
            _isRead.value = true
        }
    }

    private fun readAll() {
        val controllers = try {
            if (!isListening) {
                manager.addOnActiveSessionsChangedListener(changed, listener, handler)
                isListening = true
            }
            manager.getActiveSessions(listener)
        } catch (_: SecurityException) {
            // Система подписку уже сняла. Без этого повторная, когда доступ вернут, молча пропускается.
            manager.removeOnActiveSessionsChangedListener(changed)
            isListening = false
            tracked.forEach { it.release() }
            tracked = emptyList()
            _sessions.value = null
            return
        }
        track(controllers)
    }

    private fun track(controllers: List<MediaController>) {
        val next = controllers.map { controller ->
            tracked.find { it.controller.sessionToken == controller.sessionToken } ?: Tracked(controller)
        }.filterNot { it.isDead }
        (tracked - next.toSet()).forEach { it.release() }
        tracked = next
        publish()
    }

    /** Каждый раз новые снимки: по ним видно, что переменилось. */
    private fun publish() {
        _sessions.value = tracked.map(::Snapshot)
    }

    override fun pressPlay(packageName: String): Boolean {
        val button = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(packageName)
        val receiver = context.packageManager.queryBroadcastReceivers(button, 0).firstOrNull()?.activityInfo ?: return false
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            context.sendBroadcast(
                Intent(button)
                    .setClassName(packageName, receiver.name)
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY)),
            )
        }
        return true
    }

    private inner class Tracked(val controller: MediaController) : MediaController.Callback() {
        // Каждое чтение у системы приносит новую копию обложки, поэтому сведения о треке хранятся здесь.
        var info = read(controller.metadata)
        var playback: PlaybackState? = controller.playbackState

        /** По часам самого плеера: до занятого лаунчера сообщение доходит с опозданием. */
        var startedAtMs = if (playback.isPlaying) startOf(playback) else 0L
            private set

        /** Система ещё называет закрытую сессию в списке, но она уже пуста. */
        var isDead = false
        private var loading: Job? = null

        init {
            controller.registerCallback(this, handler)
            loadArtwork()
        }

        fun release() {
            loading?.cancel()
            controller.unregisterCallback(this)
        }

        /** Трек виден сразу, крупная обложка приходит следом. */
        private fun loadArtwork() {
            loading?.cancel()
            val uri = info.artworkUri ?: return
            val side = info.artwork?.let { minOf(it.width, it.height) } ?: 0
            if (side >= ArtworkLoader.ENOUGH_PX) return
            loading = scope.launch(thread) {
                val image = artwork.load(uri) ?: return@launch
                info = info.copy(artwork = image)
                publish()
            }
        }

        private fun startOf(state: PlaybackState?): Long {
            val now = SystemClock.elapsedRealtime()
            return state?.lastPositionUpdateTime?.takeIf { it in 1..now } ?: now
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // Каждое начало новое, даже если плеер повторил прежнее время.
            if (state.isPlaying && !playback.isPlaying) startedAtMs = maxOf(startOf(state), startedAtMs + 1)
            playback = state
            publish()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val next = read(metadata)
            // Тот же трек с той же ссылкой: загруженная обложка остаётся, экран не мигает.
            val isSame = next.artworkUri != null && next.artworkUri == info.artworkUri
            info = if (isSame) next.copy(artwork = info.artwork ?: next.artwork) else next
            if (!isSame) loadArtwork()
            publish()
        }

        override fun onSessionDestroyed() {
            isDead = true
            readAll()
        }
    }

    private fun read(metadata: MediaMetadata?) = TrackInfo(
        title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
        artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
        artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
        artworkUri = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI),
        durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 },
    )

    private class Snapshot(source: Tracked) : PlayerSession {
        private val controls = source.controller.transportControls
        private val info = source.info
        private val playback = source.playback
        override val packageName: String = source.controller.packageName
        private val isBuffering = playback.isWaiting
        override val isPlaying: Boolean = playback.isPlaying
        override val startedAtMs: Long = source.startedAtMs
        override val hasTrack: Boolean = info.title != null

        override fun describe(): MediaState.Active {
            val actions = playback?.actions ?: 0
            return MediaState.Active(
                packageName = packageName,
                title = info.title,
                artist = info.artist,
                artwork = info.artwork,
                isPlaying = isPlaying,
                canSkipNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
                canSkipPrevious = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
                progress = progress(),
                isBuffering = isBuffering,
                canSeek = info.durationMs != null && actions and PlaybackState.ACTION_SEEK_TO != 0L,
            )
        }

        private fun progress(): MediaProgress? {
            val position = playback?.position?.takeIf { it != PlaybackState.PLAYBACK_POSITION_UNKNOWN } ?: return null
            val isMoving = playback.state == PlaybackState.STATE_PLAYING
            return MediaProgress(
                positionMs = position,
                durationMs = info.durationMs,
                speed = if (isMoving) playback.playbackSpeed else 0f,
                atElapsedMs = playback.lastPositionUpdateTime,
            )
        }

        override fun play() = controls.play()
        override fun pause() = controls.pause()
        override fun next() = controls.skipToNext()
        override fun previous() = controls.skipToPrevious()
        override fun seekTo(positionMs: Long) = controls.seekTo(positionMs)
    }
}

private val PlaybackState?.isWaiting: Boolean
    get() = this?.state == PlaybackState.STATE_BUFFERING || this?.state == PlaybackState.STATE_CONNECTING

private val PlaybackState?.isPlaying: Boolean get() = this?.state == PlaybackState.STATE_PLAYING || isWaiting
