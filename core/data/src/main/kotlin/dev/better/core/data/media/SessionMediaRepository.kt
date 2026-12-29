package dev.better.core.data.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Пустая служба: сам факт доступа к уведомлениям открывает список плееров. Уведомления не читаются. */
class MediaAccessService : NotificationListenerService() {
    override fun onListenerConnected() {
        onConnected?.invoke()
    }

    internal companion object {
        @Volatile
        var onConnected: (() -> Unit)? = null
    }
}

/** Следит за активными плеерами через `MediaSessionManager`. На машине не проверено. */
class SessionMediaRepository(context: Context) : MediaRepository {

    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, MediaAccessService::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var isListening = false

    private val _state = MutableStateFlow<MediaState>(MediaState.NoAccess)
    override val state: StateFlow<MediaState> = _state.asStateFlow()

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { select(it.orEmpty()) }

    private val callback = object : MediaController.Callback() {
        // Другой плеер мог начать играть без изменения списка, поэтому выбор повторяется.
        override fun onPlaybackStateChanged(state: PlaybackState?) = reload()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = reload()
    }

    init {
        MediaAccessService.onConnected = { handler.post(::reload) }
        reload()
    }

    /** Вызывается и после выдачи доступа: до неё подписка на плееры запрещена. */
    fun reload() {
        val sessions = try {
            if (!isListening) {
                manager.addOnActiveSessionsChangedListener(sessionsChanged, listener, handler)
                isListening = true
            }
            manager.getActiveSessions(listener)
        } catch (_: SecurityException) {
            isListening = false
            attach(null)
            _state.value = MediaState.NoAccess
            return
        }
        select(sessions)
    }

    override fun playPause() {
        val active = controller ?: return
        if (active.playbackState.isPlaying()) active.transportControls.pause() else active.transportControls.play()
    }

    override fun next() {
        controller?.transportControls?.skipToNext()
    }

    override fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    /** Система ставит последний активный плеер первым. Играющий важнее стоящего на паузе. */
    private fun select(sessions: List<MediaController>) {
        attach(sessions.firstOrNull { it.playbackState.isPlaying() } ?: sessions.firstOrNull())
        publish()
    }

    private fun attach(next: MediaController?) {
        if (controller?.sessionToken == next?.sessionToken) return
        controller?.unregisterCallback(callback)
        controller = next
        next?.registerCallback(callback, handler)
    }

    private fun publish() {
        val active = controller
        if (active == null) {
            _state.value = MediaState.Idle
            return
        }
        val metadata = active.metadata
        val actions = active.playbackState?.actions ?: 0
        _state.value = MediaState.Active(
            packageName = active.packageName,
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
            isPlaying = active.playbackState.isPlaying(),
            canSkipNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            canSkipPrevious = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
        )
    }

    private fun PlaybackState?.isPlaying(): Boolean =
        this?.state == PlaybackState.STATE_PLAYING || this?.state == PlaybackState.STATE_BUFFERING
}
