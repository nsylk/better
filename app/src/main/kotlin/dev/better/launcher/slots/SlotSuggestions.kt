package dev.better.launcher.slots

import androidx.compose.runtime.staticCompositionLocalOf
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.pip.SlotsConfig
import dev.better.core.shell.ComponentRef

private const val COUNT = 3

/** Три приложения для пустого слота: сначала музыка и карты, затем всё остальное. Занятые другим слотом пропускаются. */
fun slotSuggestions(apps: List<InstalledApp>, config: SlotsConfig): List<ComponentRef> {
    val taken = setOfNotNull(config.a.app?.packageName, config.b.app?.packageName)
    val hasMaps = apps.any { it.category == AppCategory.MAPS && it.component.packageName in taken }
    val order = if (hasMaps) {
        listOf(AppCategory.MUSIC, AppCategory.VIDEO, AppCategory.MAPS)
    } else {
        listOf(AppCategory.MAPS, AppCategory.MUSIC, AppCategory.VIDEO)
    }
    return apps
        .filter { it.component.packageName !in taken }
        .sortedBy { app -> order.indexOf(app.category).let { if (it < 0) order.size else it } }
        .take(COUNT)
        .map { it.component }
}

val LocalSlotSuggestions = staticCompositionLocalOf { emptyList<ComponentRef>() }
