package dev.better.core.data.media

import dev.better.core.pip.HiddenApps
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Плееры, которые замолкают, когда их экран не виден. Обычно это версия без подписки. */
internal interface VisiblePlayers {
    operator fun contains(packageName: String): Boolean
    fun add(packageName: String)
}

/**
 * Поднимает плеер без окна и включает музыку.
 *
 * Порядок проверен на Android 12: скрытый дисплей включён, плеер запускает свою службу, получает «играть»,
 * затем дисплей гаснет. Если музыка от этого смолкла, дисплей включается обратно, и плеер запоминается.
 */
internal class WindowlessPlayer(
    private val hidden: HiddenApps,
    private val players: PlayerSessions,
    private val needsScreen: VisiblePlayers,
) {
    /** Приложение, которое сейчас на скрытом дисплее. */
    var current: String? = null
        private set

    /** Кто точно лежит сверху. `null`, если неизвестно: отменённый запуск мог успеть накрыть прежнего. */
    var top: String? = null
        private set

    /**
     * `true` — музыка играет. Отмена корутины означает, что владелец передумал: дисплей гаснет.
     *
     * @param attempts сколько раз пробовать, каждая попытка до 14 с
     */
    suspend fun play(app: ComponentRef, attempts: Int = 1): Boolean {
        if (!open(app)) return false
        val name = app.packageName
        try {
            if (!begin(name, attempts)) return false
            if (isPlaying(name)) dim(name)
            return true
        } catch (cancelled: CancellationException) {
            // «Играть» могло уже уйти: без этого музыка началась бы после отмены.
            if (!isPlaying(name)) session(name)?.pause()
            throw cancelled
        } finally {
            if (name !in needsScreen || !isPlaying(name)) hidden.setVisible(false)
        }
    }

    private suspend fun begin(packageName: String, attempts: Int): Boolean {
        repeat(attempts) {
            val session = awaitSession(packageName)
            if (session != null) {
                session.play()
                if (awaitPlaying(packageName)) return true
            }
            // Сессии нет или она не слушается: у части плееров отвечает только приёмник кнопок.
            if (players.pressPlay(packageName) && awaitPlaying(packageName)) return true
        }
        return false
    }

    /** Перед «играть» плееру, который без экрана замолчит. После тихой подготовки дисплей погашен. */
    fun show(packageName: String) {
        if (packageName == current && packageName in needsScreen) hidden.setVisible(true)
    }

    /** Открывает плеер на скрытом дисплее, например переносит из слота. Затем нужен [settle]. */
    suspend fun open(app: ComponentRef): Boolean {
        val before = current
        top = null
        // До ответа: отмена застаёт запуск на полпути, когда приложение уже могло переехать.
        current = app.packageName
        val isOpen = hidden.open(app)
        if (isOpen) top = app.packageName else current = before
        return isOpen
    }

    /** Ждёт, пока открытый плеер поднимет службу, и гасит дисплей. Молчащий не включает, играющий не прерывает. */
    suspend fun settle(packageName: String) {
        try {
            // Ответа никто не ждёт, а после сна машина занята и плеер поднимается дольше.
            awaitSession(packageName, SESSION_WAIT_MS * CALM_ATTEMPTS)
            if (isPlaying(packageName)) dim(packageName)
        } finally {
            if (packageName !in needsScreen || !isPlaying(packageName)) hidden.setVisible(false)
        }
    }

    /** На весь экран: владелец хочет выбрать музыку или войти. */
    suspend fun moveToMain(packageName: String): Boolean {
        if (current != packageName || !hidden.moveToMain(packageName)) return false
        current = null
        top = null
        hidden.setVisible(false)
        return true
    }

    /** Закрывает плеер и освобождает дисплей. */
    suspend fun release() {
        current = null
        top = null
        hidden.release()
    }

    /**
     * Гасит дисплей и слушает, не смолкла ли музыка. Одного раза мало: её мог прервать
     * голос навигатора. Смолкла дважды — этому плееру экран нужен.
     */
    private suspend fun dim(packageName: String) {
        if (packageName in needsScreen) return
        repeat(TRIALS) {
            // Службе нужно время, чтобы закрепиться в фоне.
            delay(SETTLE_MS)
            hidden.setVisible(false)
            if (!fallsSilent(packageName)) return
            // Звук забрал другой плеер, экран ни при чём.
            if (isInterrupted(packageName)) return
            hidden.setVisible(true)
            session(packageName)?.play() ?: players.pressPlay(packageName)
            if (!awaitPlaying(packageName)) return
        }
        needsScreen.add(packageName)
    }

    private suspend fun fallsSilent(packageName: String): Boolean = withTimeoutOrNull(SILENCE_WATCH_MS) {
        players.sessions.first { !isPlaying(packageName) }
    } != null

    private fun isInterrupted(packageName: String): Boolean {
        val startedAt = session(packageName)?.startedAtMs ?: return false
        return players.sessions.value.orEmpty().any { it.packageName != packageName && it.startedAtMs > startedAt }
    }

    private fun session(packageName: String): PlayerSession? =
        players.sessions.value?.find { it.packageName == packageName }

    private fun isPlaying(packageName: String): Boolean = session(packageName)?.isPlaying == true

    private suspend fun awaitSession(packageName: String, timeoutMs: Long = SESSION_WAIT_MS): PlayerSession? = withTimeoutOrNull(timeoutMs) {
        players.sessions.first { session(packageName) != null }
        session(packageName)
    }

    /** Ответ на «играть». Плеер, который заиграл и тут же уступил звук другому, тоже ответил. */
    suspend fun awaitPlaying(packageName: String, timeoutMs: Long = ANSWER_WAIT_MS): Boolean {
        val before = session(packageName)?.startedAtMs ?: 0
        return withTimeoutOrNull(timeoutMs) {
            players.sessions.first { isPlaying(packageName) || (session(packageName)?.startedAtMs ?: 0) > before }
        } != null
    }

    companion object {
        /** Попыток, когда музыку включает не владелец, а включение машины. */
        const val CALM_ATTEMPTS = 3
        /** Больше «играть» за один запуск плеер не получает: сразу, через дисплей и кнопкой. */
        const val COMMANDS = 3
        const val SESSION_WAIT_MS = 8_000L
        const val ANSWER_WAIT_MS = 3_000L
        const val SETTLE_MS = 2_000L
        const val SILENCE_WATCH_MS = 3_000L
        private const val TRIALS = 2
    }
}
