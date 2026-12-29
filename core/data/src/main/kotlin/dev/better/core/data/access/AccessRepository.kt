package dev.better.core.data.access

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Разрешения и роли для раздела настроек «Доступ». Состояние канала отладки — в `BackendServices.shell`. */
interface AccessRepository {
    val state: StateFlow<Map<AccessItem, Boolean>>

    /** Перечитать состояние: система не сообщает о смене разрешений. Вызывайте при показе раздела. */
    fun refresh()

    /**
     * Выдать доступ через привилегированный канал. `false`, если канала нет или система отказала:
     * тогда нужны команды из `docs/SETUP_ADB.md`.
     */
    suspend fun grant(item: AccessItem): Boolean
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

    override fun refresh() = Unit

    override suspend fun grant(item: AccessItem): Boolean {
        _state.update { it + (item to true) }
        return true
    }
}
