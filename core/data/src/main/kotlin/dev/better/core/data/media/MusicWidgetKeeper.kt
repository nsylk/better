package dev.better.core.data.media

import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.SlotWidget
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotsConfig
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
    private val config: Flow<SlotsConfig>,
    private val states: Flow<Map<SlotId, SlotState>>,
    private val settings: Flow<LauncherSettings>,
    private val installed: Flow<List<InstalledApp>?>,
    private val media: DefaultMediaRepository,
    /** Виджет стоял в слоте ещё до запуска лаунчера. Читается с диска: потоки сначала отдают значения по умолчанию. */
    private val wasShownBefore: suspend () -> Boolean,
) {
    suspend fun run() {
        // Продолжать музыку уместно после включения машины, а не когда владелец настраивает слот.
        var mayResume = wasShownBefore()
        var wasShown = false
        combine(config, settings) { config, all -> hasMusic(config, all) }.distinctUntilChanged().collectLatest { isShown ->
            if (isShown) {
                wasShown = true
                shell.first { it is ShellState.Ready }
                installed.first { it != null }
                awaitSlots()
                media.prepare(resume = mayResume && settings.first().widgets.resumeMusic)
                mayResume = false
            } else if (wasShown) {
                mayResume = false
                // Плеер мог возвращаться в слот: сначала он переезжает, потом убирается скрытый дисплей.
                awaitSlots()
                media.onWidgetRemoved()
                wasShown = false
            }
        }
    }

    /** Карты важнее: плеер поднимается, когда слоты уже запустились. */
    private suspend fun awaitSlots() {
        states.first { all -> all.values.none { it is SlotState.Starting || it is SlotState.Restoring } }
    }

    companion object {
        /** «Музыку» можно увидеть в слоте. */
        fun hasMusic(config: SlotsConfig, settings: LauncherSettings): Boolean =
            config.widgetSlot != null && SlotWidget.MUSIC in settings.widgets.reachable
    }
}
