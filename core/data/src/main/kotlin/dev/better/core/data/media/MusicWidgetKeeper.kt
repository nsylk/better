package dev.better.core.data.media

import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.SlotWidget
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotState
import dev.better.core.shell.ShellState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/**
 * Держит плеер готовым, пока в слоте есть музыкальный виджет. После сна DiLink все приложения остановлены,
 * поэтому плеер поднимается заново: молча или с музыкой, как выбрал владелец.
 */
internal class MusicWidgetKeeper(
    private val shell: Flow<ShellState>,
    private val slots: SlotController,
    private val settings: Flow<LauncherSettings>,
    private val installed: Flow<List<InstalledApp>?>,
    private val media: DefaultMediaRepository,
) {
    suspend fun run() {
        var wasShown = false
        // Продолжать музыку уместно после включения машины, а не когда владелец настраивает слот.
        var isFirstTime = true
        combine(slots.config, settings) { config, all ->
            config.widgetSlot != null && SlotWidget.MUSIC in all.widgets.enabledItems
        }.distinctUntilChanged().collectLatest { isShown ->
            val isFirst = isFirstTime.also { isFirstTime = false }
            if (isShown) {
                wasShown = true
                shell.first { it is ShellState.Ready }
                installed.first { it != null }
                awaitSlots()
                media.prepare(resume = isFirst && settings.first().widgets.resumeMusic)
            } else if (wasShown) {
                // Плеер мог возвращаться в слот: сначала он переезжает, потом убирается скрытый дисплей.
                awaitSlots()
                media.onWidgetRemoved()
                wasShown = false
            }
        }
    }

    /** Карты важнее: плеер поднимается, когда слоты уже запустились. */
    private suspend fun awaitSlots() {
        slots.states.first { all -> all.values.none { it is SlotState.Starting || it is SlotState.Restoring } }
    }
}
