package dev.better.core.data.settings

import dev.better.core.pip.SlotStore
import dev.better.core.pip.SlotsConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Настройки без диска: превью и снимки экрана в тестах. */
class InMemorySettingsRepository(initial: LauncherSettings = LauncherSettings()) : SettingsRepository {
    private val _settings = MutableStateFlow(initial.normalized())
    override val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()
    override val isLoaded: StateFlow<Boolean> = MutableStateFlow(true)

    override suspend fun update(transform: (LauncherSettings) -> LauncherSettings) =
        _settings.update { transform(it).normalized() }
}

class InMemorySlotStore(initial: SlotsConfig = SlotsConfig()) : SlotStore {
    private val _config = MutableStateFlow(initial)
    override val config: StateFlow<SlotsConfig> = _config.asStateFlow()

    override suspend fun update(transform: (SlotsConfig) -> SlotsConfig) = _config.update(transform)
}
