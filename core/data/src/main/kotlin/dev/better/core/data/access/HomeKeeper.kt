package dev.better.core.data.access

import dev.better.core.shell.ShellState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Что система думает о домашнем экране. Роль и привязка кнопки хранятся отдельно и расходятся. */
internal interface HomeStatus {
    /** Владелец назначил better и не выбирал другой экран. Роль при этом система могла снять, см. [HomeMemory]. */
    val isAssigned: Boolean

    /** Кнопка «Домой» открывает better, а не выбор из нескольких экранов. */
    val isBound: Boolean
}

internal val HomeStatus.state: HomeState
    get() = when {
        !isAssigned -> HomeState.OTHER
        isBound -> HomeState.BETTER
        else -> HomeState.YIELDED
    }

/**
 * Возвращает привязку, которую система сняла после сбоя или зависания. Если владелец выбрал
 * другой домашний экран, ничего не происходит.
 */
internal class HomeKeeper(
    private val shell: Flow<ShellState>,
    private val status: HomeStatus,
    private val isLooping: () -> Boolean,
    /** Где спрашивать систему: сразу после включения машины она отвечает долго. */
    private val reading: CoroutineContext = EmptyCoroutineContext,
    private val assign: suspend () -> Unit,
) {
    suspend fun run() = shell.map { it is ShellState.Ready }.distinctUntilChanged().collectLatest { isReady ->
        if (!isReady) return@collectLatest
        // Сбои подряд: сначала better должен поработать, иначе он отнял бы у владельца штатный экран.
        while (withContext(reading) { isLooping() }) delay(LOOP_CHECK_MS)
        if (withContext(reading) { status.isAssigned && !status.isBound }) assign()
    }

    companion object {
        const val LOOP_CHECK_MS = 30_000L
    }
}
