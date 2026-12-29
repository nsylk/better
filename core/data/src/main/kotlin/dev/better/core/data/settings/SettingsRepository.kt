package dev.better.core.data.settings

import kotlinx.coroutines.flow.StateFlow

/** Настройки оболочки. Изменение видно в [settings] сразу после записи. */
interface SettingsRepository {

    /** До первого чтения с диска содержит значения по умолчанию. */
    val settings: StateFlow<LauncherSettings>

    /** `false`, пока настройки не прочитаны. Первый кадр лучше придержать, чтобы тема не мигнула. */
    val isLoaded: StateFlow<Boolean>

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings)
}
