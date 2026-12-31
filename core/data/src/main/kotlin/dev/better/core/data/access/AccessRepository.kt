package dev.better.core.data.access

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Разрешения и роли для раздела настроек «Доступ». Состояние канала отладки — в `BackendServices.shell`. */
interface AccessRepository {
    val state: StateFlow<Map<AccessItem, Boolean>>

    /** Подробнее, чем `state[HOME]`: тот отвечает `true` только для [HomeState.BETTER]. */
    val home: StateFlow<HomeState>

    /**
     * Перечитать состояние: система не сообщает о смене разрешений. Вызывайте при показе раздела.
     * Возвращается сразу, ответ системы придёт в [state] и [home].
     */
    fun refresh()

    /**
     * Выдать доступ через привилегированный канал. `false`, если канала нет или система отказала:
     * тогда нужны команды из `docs/SETUP_ADB.md`.
     */
    suspend fun grant(item: AccessItem): Boolean
}

/** Чья сейчас кнопка «Домой». */
enum class HomeState {
    /** Домашний экран — другое приложение. */
    OTHER,
    BETTER,

    /**
     * Владелец назначил better, но после сбоев подряд система отдала кнопку себе.
     * Через пять минут работы без сбоев better вернёт её сам. «Назначить» возвращает сразу.
     */
    YIELDED,
}

enum class AccessItem {
    /** better — домашний экран. */
    HOME,

    /** Геопозиция: погода и расстояние до станций. */
    LOCATION,

    /** Чтение текущего плеера и управление им. */
    MEDIA,
}

class MockAccessRepository : AccessRepository {
    private val _state = MutableStateFlow(AccessItem.entries.associateWith { it != AccessItem.LOCATION })
    override val state: StateFlow<Map<AccessItem, Boolean>> = _state.asStateFlow()

    private val _home = MutableStateFlow(HomeState.BETTER)
    override val home: StateFlow<HomeState> = _home.asStateFlow()

    fun setHome(home: HomeState) {
        _home.value = home
        _state.update { it + (AccessItem.HOME to (home == HomeState.BETTER)) }
    }

    override fun refresh() = Unit

    override suspend fun grant(item: AccessItem): Boolean {
        if (item == AccessItem.HOME) setHome(HomeState.BETTER) else _state.update { it + (item to true) }
        return true
    }
}
