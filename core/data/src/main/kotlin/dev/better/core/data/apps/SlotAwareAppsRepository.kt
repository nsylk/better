package dev.better.core.data.apps

import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Приложение, которое уже открыто в слоте, раскрывается вместе со своим текущим экраном
 * и потом возвращается в слот. Обычный запуск отобрал бы его у слота навсегда.
 */
internal class SlotAwareAppsRepository(
    private val installed: InstalledAppsRepository,
    private val slots: SlotController,
    private val scope: CoroutineScope,
    /** Выводит на весь экран плеер, который играет без окна. `false`, если это не он. */
    private val showHidden: suspend (String) -> Boolean = { false },
    private val isHidden: (String) -> Boolean = { false },
) : InstalledAppsRepository by installed {

    override fun launch(component: ComponentRef): Boolean {
        val slot = slots.states.value.entries
            .firstOrNull { (it.value as? SlotState.Running)?.app?.packageName == component.packageName }?.key
            ?: return launchHidden(component)
        slots.openInSystem(slot)
        return true
    }

    private fun launchHidden(component: ComponentRef): Boolean {
        if (!isHidden(component.packageName)) return installed.launch(component)
        scope.launch { if (!showHidden(component.packageName)) installed.launch(component) }
        return true
    }
}
