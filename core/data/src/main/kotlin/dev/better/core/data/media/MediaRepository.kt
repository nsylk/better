package dev.better.core.data.media

import android.graphics.Bitmap
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Музыка через системные медиасессии: мини-плеер при раскрытой карте и музыкальный виджет.
 *
 * Приложению не нужно окно в слоте. Если плеер не запущен, «играть» поднимает его без окна:
 * состояние проходит [MediaState.Starting].
 */
interface MediaRepository {
    /** Плеер, которым управляют кнопки. Какой именно, решает [select]. */
    val state: StateFlow<MediaState>

    /** Источники для выбора: установленные плееры, затем другие приложения с открытой сессией. */
    val players: StateFlow<List<MediaPlayer>>

    /** Когда плеер не запущен, запускает [MediaState.Idle.packageName] и включает музыку. */
    fun playPause()

    fun next()

    fun previous()

    fun seekTo(positionMs: Long)

    /**
     * Закрепляет источник, `null` возвращает выбор «сам»: играющий сейчас, иначе последний.
     * Ничего не запускает и не останавливает. Хранится в `WidgetSettings.player`.
     */
    fun select(packageName: String?)
}

data class MediaPlayer(
    val packageName: String,
    /** Для запуска на весь экран через `InstalledAppsRepository.launch`. `null` у приложения без значка. */
    val component: ComponentRef?,
    val isPlaying: Boolean,
    /** Плеер запущен и отвечает на кнопки. */
    val isReady: Boolean,
    /** Закреплён владельцем. */
    val isSelected: Boolean,
)

sealed interface MediaState {
    /** Нет доступа к уведомлениям. Действие: раздел «Доступ» в настройках. */
    data object NoAccess : MediaState

    /** Плеер не запущен. [packageName] запустит кнопка «играть», `null` — плееров на ГУ нет. */
    data class Idle(val packageName: String?) : MediaState

    /** Плеер поднимается без окна, обычно несколько секунд. */
    data class Starting(val packageName: String) : MediaState

    /** Плеер не поднялся. Действия: повторить через [MediaRepository.playPause] или открыть на весь экран. */
    data class Failed(val packageName: String, val reason: MediaFailure) : MediaState

    data class Active(
        val packageName: String,
        val title: String?,
        val artist: String?,
        val artwork: Bitmap?,
        val isPlaying: Boolean,
        val canSkipNext: Boolean,
        val canSkipPrevious: Boolean,
        /** `null`, если плеер не сообщает ни места, ни длины: прямой эфир, реклама. */
        val progress: MediaProgress? = null,
        val canSeek: Boolean = false,
    ) : MediaState
}

enum class MediaFailure {
    /** Нет канала, без него окно не спрятать. Действие: раздел «Доступ». */
    NO_CHANNEL,

    /** Плеер открылся, но на «играть» не ответил: нужен вход, выбор музыки или сеть. Действие: открыть его. */
    NO_ANSWER,
}

/** Ход трека. Плеер сообщает его только при переменах, поэтому между ними место считает экран. */
data class MediaProgress(
    val positionMs: Long,
    val durationMs: Long?,
    /** Ноль на паузе. */
    val speed: Float,
    /** `SystemClock.elapsedRealtime()` в момент [positionMs]. */
    val atElapsedMs: Long,
) {
    fun positionAt(elapsedMs: Long): Long {
        val moved = positionMs + ((elapsedMs - atElapsedMs).coerceAtLeast(0) * speed).toLong()
        return moved.coerceIn(0, durationMs ?: Long.MAX_VALUE)
    }
}

class MockMediaRepository : MediaRepository {
    private val tracks = listOf("Трек 1" to "Исполнитель А", "Трек 2" to "Исполнитель Б", "Трек 3" to "Исполнитель В")
    private var index = 0
    private var player = YOUTUBE_MUSIC
    private val _state = MutableStateFlow<MediaState>(active(isPlaying = true))
    override val state: StateFlow<MediaState> = _state.asStateFlow()

    private val _players = MutableStateFlow(players(selected = null, isPlaying = true))
    override val players: StateFlow<List<MediaPlayer>> = _players.asStateFlow()

    override fun playPause() {
        val isPlaying = (_state.value as? MediaState.Active)?.isPlaying == true
        show(isPlaying = !isPlaying)
    }

    override fun next() = move(1)

    override fun previous() = move(-1)

    override fun seekTo(positionMs: Long) {
        val current = _state.value as? MediaState.Active ?: return
        _state.value = current.copy(progress = current.progress?.copy(positionMs = positionMs))
    }

    override fun select(packageName: String?) {
        player = packageName ?: YOUTUBE_MUSIC
        _state.value = active(isPlaying = false)
        _players.value = players(packageName, isPlaying = false)
    }

    /** Для снимков: любой вид виджета. */
    fun setState(state: MediaState) {
        _state.value = state
    }

    fun setPlayers(players: List<MediaPlayer>) {
        _players.value = players
    }

    private fun move(step: Int) {
        index = Math.floorMod(index + step, tracks.size)
        show(isPlaying = true)
    }

    private fun show(isPlaying: Boolean) {
        _state.value = active(isPlaying)
        _players.value = players(_players.value.firstOrNull { it.isSelected }?.packageName, isPlaying)
    }

    private fun players(selected: String?, isPlaying: Boolean) = listOf(YOUTUBE_MUSIC, YANDEX_MUSIC).map {
        MediaPlayer(
            packageName = it,
            component = ComponentRef(it, "$it.Main"),
            isPlaying = isPlaying && it == player,
            isReady = it == player,
            isSelected = it == selected,
        )
    }

    private fun active(isPlaying: Boolean) = MediaState.Active(
        packageName = player,
        title = tracks[index].first,
        artist = tracks[index].second,
        artwork = null,
        isPlaying = isPlaying,
        canSkipNext = true,
        canSkipPrevious = true,
        // Время неподвижно: снимки экранов должны совпадать от запуска к запуску.
        progress = MediaProgress(positionMs = 74_000, durationMs = 213_000, speed = 0f, atElapsedMs = 0),
        canSeek = true,
    )

    private companion object {
        const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
        const val YANDEX_MUSIC = "ru.yandex.music"
    }
}
