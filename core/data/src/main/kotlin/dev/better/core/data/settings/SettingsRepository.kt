package dev.better.core.data.settings

import kotlinx.coroutines.flow.StateFlow

/** Настройки оболочки. */
interface SettingsRepository {

    /** До первого чтения с диска содержит значения по умолчанию. */
    val settings: StateFlow<LauncherSettings>

    /** `false`, пока прочитанное не появилось в [settings]. Первый кадр лучше придержать, чтобы тема не мигнула. */
    val isLoaded: StateFlow<Boolean>

    /** Когда вызов закончился, новое значение уже видно в [settings]. */
    suspend fun update(transform: (LauncherSettings) -> LauncherSettings)
}
