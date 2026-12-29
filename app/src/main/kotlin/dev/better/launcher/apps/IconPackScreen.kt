package dev.better.launcher.apps

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.design.component.Button
import dev.better.core.design.component.Card
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.SearchField
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.component.selectedBorder
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.apps.ShortcutList.withIcon
import dev.better.launcher.apps.icons.AppFilter
import dev.better.launcher.apps.icons.IconPackInfo
import dev.better.launcher.apps.icons.LocalIconPacks
import dev.better.launcher.apps.icons.ordered
import dev.better.launcher.pages.bleedBottom
import dev.better.launcher.settings.tile
import dev.better.launcher.ui.IconRequest
import dev.better.launcher.ui.ShortcutIcon
import dev.better.launcher.ui.rememberIcon
import dev.better.launcher.ui.shortcutLabel

/** Выбор иконки из набора. Подходящая приложению стоит первой и уже выбрана. */
@Composable
fun IconPackScreen(shortcut: ShortcutItem, canType: Boolean, onBack: () -> Unit, onDone: (IconSource) -> Unit) {
    val packs = LocalIconPacks.current
    val installed by produceState<List<IconPackInfo>?>(null, packs) { value = packs.installed() }
    var chosenPack by remember { mutableStateOf<String?>(null) }
    val current = shortcut.icon as? IconSource.IconPack
    val pack = chosenPack
        ?: current?.packPkg?.takeIf { pkg -> installed.orEmpty().any { it.packageName == pkg } }
        ?: installed?.firstOrNull()?.packageName
    val filter by produceState<AppFilter?>(null, pack) {
        value = null
        value = pack?.let { packs.filter(it) }
    }
    var picked by remember(pack) { mutableStateOf(current?.takeIf { it.packPkg == pack }?.drawableName) }
    val selected = picked ?: filter?.match(shortcut.component)
    var query by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            IconButton(BetterIcon.CHEVRON_LEFT, stringResource(R.string.action_back), onBack)
            Text(
                stringResource(R.string.shortcut_icon_pack),
                Modifier.weight(1f).semantics { heading() },
                BetterTheme.type.title,
            )
            Button(
                stringResource(R.string.done),
                { if (pack != null && selected != null) onDone(IconSource.IconPack(pack, selected)) },
                height = 56.dp,
                enabled = pack != null && selected != null,
            )
        }
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(260.dp).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
                installed.orEmpty().forEach { info -> PackButton(info, info.packageName == pack) { chosenPack = info.packageName } }
                Spacer(Modifier.weight(1f))
                Preview(shortcut, pack, selected)
            }
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(16.dp)) {
                when {
                    installed == null -> Centered { Spinner() }
                    installed.orEmpty().isEmpty() -> Centered {
                        Text(stringResource(R.string.icon_packs_empty), color = BetterTheme.colors.mute)
                    }

                    else -> {
                        if (canType) SearchField(query, { query = it }, stringResource(R.string.search), Modifier.fillMaxWidth())
                        PackGrid(shortcut, pack, filter, if (canType) query else "", selected) { picked = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), Alignment.Center) { content() }

@Composable
private fun PackButton(info: IconPackInfo, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .selectable(isSelected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
            .background(if (isSelected) BetterTheme.colors.control else Color.Transparent, RoundedCornerShape(18.dp))
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 16.dp),
        Alignment.CenterStart,
    ) { Text(info.label, style = if (isSelected) BetterTheme.type.strong else BetterTheme.type.body) }
}

/** Как ярлык будет выглядеть после «Готово». */
@Composable
private fun Preview(shortcut: ShortcutItem, pack: String?, drawable: String?) {
    val shown = if (pack != null && drawable != null) shortcut.withIcon(IconSource.IconPack(pack, drawable)) else shortcut
    Card(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShortcutIcon(shown)
            Text(shortcutLabel(shortcut), style = BetterTheme.type.strong)
        }
    }
}

@Composable
private fun PackGrid(
    shortcut: ShortcutItem,
    pack: String?,
    filter: AppFilter?,
    query: String,
    selected: String?,
    onPick: (String) -> Unit,
) {
    val names = remember(filter, query, shortcut.component) { filter?.ordered(shortcut.component, query) }
    if (names == null || pack == null) return
    if (names.isEmpty()) {
        Centered { Text(stringResource(R.string.nothing_found), color = BetterTheme.colors.mute) }
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(7),
        Modifier.bleedBottom(24.dp).fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        // Семь ячеек по 88 dp на ширину сетки 832 dp.
        horizontalArrangement = Arrangement.spacedBy(36.dp),
    ) {
        items(names, key = { it }) { name ->
            val isSelected = name == selected
            Box(
                Modifier
                    .tile(rememberInteraction(), 24.dp) { onPick(name) }
                    .semantics { contentDescription = name.replace('_', ' ') }
                    .selectedBorder(isSelected, 24.dp)
                    .aspectRatio(1f),
                Alignment.Center,
            ) {
                val size = if (shortcut.isMonochromeTint) 40.dp else 56.dp
                rememberIcon(IconRequest.Pack(pack, name), size)?.let { icon ->
                    val tint = BetterTheme.colors.ink.takeIf { shortcut.isMonochromeTint }
                    Image(icon, null, Modifier.size(size), colorFilter = tint?.let { ColorFilter.tint(it) })
                }
            }
        }
    }
}
