package dev.better.launcher.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.design.component.SearchField
import dev.better.core.design.component.Segmented
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.component.selectedBorder
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.OpenMode
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.pages.bleedBottom
import dev.better.launcher.ui.AppIcon

enum class AppFilterChoice(val label: Int, val category: AppCategory?) {
    ALL(R.string.filter_all, null),
    MAPS(R.string.filter_maps, AppCategory.MAPS),
    MUSIC(R.string.filter_music, AppCategory.MUSIC),
    VIDEO(R.string.filter_video, AppCategory.VIDEO),
    SOCIAL(R.string.filter_social, AppCategory.SOCIAL),
}

/** Поиск по имени без учёта регистра и «ё». */
fun List<InstalledApp>.matching(query: String, category: AppCategory? = null): List<InstalledApp> {
    val needle = query.normalizedForSearch()
    return filter { app ->
        (category == null || app.category == category) &&
            (needle.isEmpty() || needle in app.label.normalizedForSearch())
    }
}

private fun String.normalizedForSearch() = trim().lowercase().replace('ё', 'е')

/** Выбор приложения для слота. [canType] выключается во время движения. */
@Composable
fun ColumnScope.AppPicker(
    apps: List<InstalledApp>?,
    current: ComponentRef?,
    lastOpenModes: Map<String, OpenMode>,
    canType: Boolean,
    onPick: (ComponentRef) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilterChoice.ALL) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        if (canType) SearchField(query, { query = it }, stringResource(R.string.search), Modifier.width(260.dp))
        Segmented(
            options = AppFilterChoice.entries,
            selected = filter,
            onSelect = { filter = it },
            label = stringResource(R.string.filter),
            modifier = Modifier.weight(1f),
        ) { stringResource(it.label) }
    }
    if (apps == null) {
        Row(Modifier.fillMaxWidth(), Arrangement.Center) { Spinner() }
        return
    }
    val found = remember(apps, query, filter, canType) { apps.matching(if (canType) query else "", filter.category) }
    if (found.isEmpty()) {
        Text(stringResource(R.string.nothing_found), Modifier.align(Alignment.CenterHorizontally), color = BetterTheme.colors.mute)
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(3),
        Modifier.weight(1f).bleedBottom(20.dp).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(found, key = { it.component.flatten() }) { app ->
            AppTile(app, app.component == current, lastOpenModes[app.component.packageName]) { onPick(app.component) }
        }
    }
}

@Composable
private fun AppTile(app: InstalledApp, isSelected: Boolean, lastMode: OpenMode?, onClick: () -> Unit) {
    Row(
        Modifier
            .tile(rememberInteraction(), 20.dp, onClick)
            .selectedBorder(isSelected, 20.dp)
            .fillMaxWidth()
            .height(96.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        AppIcon(app.component, size = 60.dp)
        Column(Modifier.weight(1f)) {
            Text(app.label, style = BetterTheme.type.strong)
            // Приложение ещё не открывали в слоте: обещать способ нечего.
            lastMode?.let { mode ->
                val (icon, text) = when (mode) {
                    OpenMode.IN_SLOT -> BetterIcon.WINDOW to R.string.opened_in_window
                    OpenMode.DILINK_SPLIT, OpenMode.ANDROID_SPLIT -> BetterIcon.SPLIT to R.string.opened_in_split
                    OpenMode.FULLSCREEN -> BetterIcon.EXPAND to R.string.opened_in_fullscreen
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, size = 20.dp, tint = BetterTheme.colors.mute)
                    Text(stringResource(text), style = BetterTheme.type.caption, color = BetterTheme.colors.mute)
                }
            }
        }
    }
}
