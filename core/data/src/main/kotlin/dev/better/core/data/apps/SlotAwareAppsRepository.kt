package dev.better.core.data.apps

import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef

/**
 * Приложение, которое уже открыто в слоте, раскрывается вместе со своим текущим экраном
 * и потом возвращается в слот. Обычный запуск отобрал бы его у слота навсегда.
 */
internal class SlotAwareAppsRepository(
    private val installed: InstalledAppsRepository,
    private val slots: SlotController,
) : InstalledAppsRepository by installed {

    override fun launch(component: ComponentRef): Boolean {
        val slot = slots.states.value.entries
            .firstOrNull { (it.value as? SlotState.Running)?.app?.packageName == component.packageName }?.key
            ?: return installed.launch(component)
        slots.openInSystem(slot)
        return true
    }
}
