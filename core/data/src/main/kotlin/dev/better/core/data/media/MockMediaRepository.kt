package dev.better.core.data.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Виды музыкального виджета для снимков и показа. */
enum class MediaScene {
    PLAYING,
    PAUSED,

    /** Плеер не отдал обложку. */
    NO_ARTWORK,

    /** Эфир: длительности и перемотки нет. */
    LIVE,
    BUFFERING,
    STARTING,

    /** Источник не ответил. */
    FAILED,

    /** Второй источник не ответил, первый играет дальше. */
    RETURNED,

    /** Второй источник запускается, первый на паузе. */
    SWITCHING,

    /** Плееры есть, ничего не открыто. */
    IDLE,

    /** То же без канала ADB: источник откроется на весь экран. */
    NO_CHANNEL,
    NO_ACCESS,

    /** Ни один источник не установлен. */
    NO_PLAYERS,
}

class MockMediaRepository : MediaRepository {
    private val tracks = listOf("Трек 1" to "Исполнитель А", "Трек 2" to "Исполнитель Б", "Трек 3" to "Исполнитель В")
    private var index = 0
    private var player = MusicSources.all.first().packageName
    private var scene = MediaScene.PLAYING

    private val _state = MutableStateFlow(describe())
    override val state: StateFlow<MediaState> = _state.asStateFlow()

    private val _players = MutableStateFlow(listPlayers())
    override val players: StateFlow<List<MediaPlayer>> = _players.asStateFlow()

    private val _canStartHidden = MutableStateFlow(true)
    override val canStartHidden: StateFlow<Boolean> = _canStartHidden.asStateFlow()

    fun show(scene: MediaScene) {
        this.scene = scene
        _canStartHidden.value = scene != MediaScene.NO_CHANNEL
        _state.value = describe()
        _players.value = listPlayers()
    }

    override fun playPause() = show(if (isPlaying) MediaScene.PAUSED else MediaScene.PLAYING)

    override fun next() = move(1)

    override fun previous() = move(-1)

    override fun seekTo(positionMs: Long) {
        val current = _state.value as? MediaState.Active ?: return
        _state.value = current.copy(progress = current.progress?.copy(positionMs = positionMs))
    }

    override fun select(packageName: String) {
        // Повторное касание отменяет переключение.
        if (scene == MediaScene.SWITCHING && packageName != player) return show(MediaScene.PAUSED)
        player = packageName
        show(if (_state.value is MediaState.Active) scene else MediaScene.PLAYING)
    }

    /** Любое состояние целиком. */
    fun setState(state: MediaState) {
        _state.value = state
    }

    private val isPlaying: Boolean
        get() = when (val state = _state.value) {
            is MediaState.Active -> state.isPlaying
            is MediaState.Failed -> state.returned?.isPlaying == true
            else -> false
        }

    private fun move(step: Int) {
        index = Math.floorMod(index + step, tracks.size)
        show(MediaScene.PLAYING)
    }

    private fun describe(): MediaState = when (scene) {
        MediaScene.NO_ACCESS -> MediaState.NoAccess
        MediaScene.NO_PLAYERS -> MediaState.Idle(null)
        MediaScene.IDLE, MediaScene.NO_CHANNEL -> MediaState.Idle(player)
        MediaScene.FAILED -> MediaState.Failed(player)
        MediaScene.STARTING -> MediaState.Starting(player)
        // Играл первый источник, второй не ответил.
        MediaScene.RETURNED -> MediaState.Failed(other(), returned = track())
        MediaScene.SWITCHING -> MediaState.Starting(other(), paused = track())
        else -> track()
    }

    private fun other(): String = MusicSources.all.first { it.packageName != player }.packageName

    private fun track() = MediaState.Active(
        packageName = player,
        title = tracks[index].first,
        artist = tracks[index].second,
        artwork = if (scene == MediaScene.NO_ARTWORK) null else cover(index),
        isPlaying = scene != MediaScene.PAUSED && scene != MediaScene.SWITCHING,
        canSkipNext = true,
        canSkipPrevious = scene != MediaScene.LIVE,
        // Время неподвижно: снимки экранов должны совпадать от запуска к запуску.
        progress = MediaProgress(74_000, if (scene == MediaScene.LIVE) null else 213_000, speed = 0f, atElapsedMs = 0),
        canSeek = scene != MediaScene.LIVE,
        isBuffering = scene == MediaScene.BUFFERING,
    )

    private fun listPlayers(): List<MediaPlayer> =
        if (scene == MediaScene.NO_PLAYERS) emptyList() else MusicSources.all.map {
            MediaPlayer(
                packageName = it.packageName,
                name = it.name,
                component = ComponentRef(it.packageName, "${it.packageName}.Main"),
                isPlaying = isPlaying && it.packageName == player,
                isSelected = it.packageName == player,
            )
        }

    private companion object {
        const val SIZE = 720
        val COLORS = listOf(0xFF7B2FF7 to 0xFFF107A3, 0xFF0F2027 to 0xFF2C7DA0, 0xFFF7971E to 0xFFD7263D)
        val covers = arrayOfNulls<Bitmap>(COLORS.size)

        /** Одна и та же картинка на трек: новая при каждом вызове перерисовывала бы экран. */
        fun cover(index: Int): Bitmap? = covers[index] ?: draw(index).also { covers[index] = it }

        /** `null` в тестах без Android: там рисовать нечем. */
        private fun draw(index: Int): Bitmap? {
            val image: Bitmap = try {
                Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            } catch (_: RuntimeException) {
                null
            } ?: return null
            val (from, to) = COLORS[index]
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), from.toInt(), to.toInt(), Shader.TileMode.CLAMP)
            }
            Canvas(image).drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)
            return image
        }
    }
}
