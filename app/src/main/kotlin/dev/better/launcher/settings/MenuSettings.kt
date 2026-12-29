package dev.better.launcher.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSettings
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.settings.VehicleTab
import dev.better.core.design.component.Card
import dev.better.core.design.component.Switch
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.menu.MenuLayout
import dev.better.launcher.menu.menuItemIcon
import dev.better.launcher.menu.menuItemLabel
import dev.better.launcher.pages.tabIcon
import dev.better.launcher.pages.tabName

private val ROW = 62.dp

/** Можно ли включить пункт: четвёртый раздел в меню не помещается. */
fun MenuSettings.canToggle(item: MenuItem): Boolean {
    if (!item.canBeDisabled) return false
    val isOn = item in enabledItems
    if (isOn || item !in MenuLayout.SECTION_ITEMS) return true
    return enabledItems.count { it in MenuLayout.SECTION_ITEMS } < MenuLayout.MAX_SECTIONS
}

fun MenuSettings.toggled(item: MenuItem, on: Boolean): MenuSettings =
    copy(items = items.map { if (it.item == item) it.copy(enabled = on) else it })

/** «Время и дата» закреплены первыми. */
fun MenuSettings.moved(from: Int, to: Int): MenuSettings {
    if (from !in items.indices || to !in items.indices) return this
    return copy(items = items.toMutableList().apply { add(to, removeAt(from)) })
}

/** Последнюю вкладку выключить нельзя: странице «Машина» нечего было бы показать. */
fun List<Toggleable<VehicleTab>>.canToggle(tab: VehicleTab): Boolean =
    count { it.enabled } > 1 || none { it.item == tab && it.enabled }

/**
 * @param canReorder выключается во время движения
 * @param widgetLabel имя выбранного виджета Android, `null` — не выбран
 */
@Composable
fun ColumnScope.MenuSection(
    settings: LauncherSettings,
    available: Set<MenuItem>,
    canReorder: Boolean,
    widgetLabel: String?,
    onPickWidget: () -> Unit,
    onRemoveWidget: () -> Unit,
    onChange: ((LauncherSettings) -> LauncherSettings) -> Unit,
) {
    BoxWithConstraints(Modifier.weight(1f)) {
        val visible = maxHeight
        TwoColumns(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = visible).height(IntrinsicSize.Max),
            left = {
                Card(
                    Modifier.fillMaxWidth().weight(1f),
                    PaddingValues(start = 10.dp, top = 4.dp, end = 18.dp, bottom = 4.dp),
                    gap = 0.dp,
                ) { MenuItems(settings.menu, available, canReorder) { change -> onChange { it.copy(menu = change(it.menu)) } } }
            },
            right = {
                VehicleTabs(settings.vehiclePage.tabs) { tabs ->
                    onChange { it.copy(vehiclePage = it.vehiclePage.copy(tabs = tabs)) }
                }
                WidgetCard(widgetLabel, onPickWidget, onRemoveWidget, Modifier.weight(1f))
            },
        )
    }
}

@Composable
private fun MenuItems(
    menu: MenuSettings,
    available: Set<MenuItem>,
    canReorder: Boolean,
    onChange: ((MenuSettings) -> MenuSettings) -> Unit,
) {
    val shown = menu.items.filter { it.item in available }
    ReorderableRows(
        items = shown,
        keyOf = { it.item },
        rowHeight = ROW,
        firstMovable = 1,
        enabled = canReorder,
        // Индексы в показанном списке переводятся в индексы полного: часть пунктов может быть скрыта.
        onMove = { from, to ->
            onChange { current ->
                current.moved(
                    current.items.indexOfFirst { it.item == shown[from].item },
                    current.items.indexOfFirst { it.item == shown[to].item },
                )
            }
        },
    ) { entry, index, handle ->
        val item = entry.item
        val label = stringResource(menuItemSettingLabel(item))
        val canToggle = menu.canToggle(item)
        val set = { on: Boolean -> onChange { it.toggled(item, on) } }
        Row(
            Modifier
                .wholeRowSwitch(entry.enabled, canToggle, set)
                .fillMaxWidth()
                .height(ROW)
                .bottomLine(BetterTheme.colors.line, index != shown.lastIndex),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically,
        ) {
            val move = stringResource(R.string.menu_item_move, label)
            Box(
                handle.size(32.dp, 56.dp).alpha(if (index == 0 || !canReorder) 0.35f else 1f)
                    .semantics { contentDescription = move },
                Alignment.Center,
            ) { Icon(BetterIcon.GRIP, size = 26.dp, tint = BetterTheme.colors.mute) }
            Icon(menuItemIcon(item), size = 26.dp)
            Text(label, Modifier.weight(1f))
            if (item.canBeDisabled) {
                Switch(entry.enabled, set, label, Modifier.clearAndSetSemantics {}, enabled = canToggle)
            }
        }
    }
}

private fun menuItemSettingLabel(item: MenuItem): Int = when (item) {
    MenuItem.CLOCK -> R.string.menu_item_clock
    MenuItem.CONNECTIVITY -> R.string.menu_item_networks
    else -> menuItemLabel(item)
}

@Composable
private fun VehicleTabs(tabs: List<Toggleable<VehicleTab>>, onChange: (List<Toggleable<VehicleTab>>) -> Unit) {
    Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, top = 8.dp, end = 18.dp, bottom = 4.dp), gap = 0.dp) {
        Box(Modifier.height(44.dp), Alignment.CenterStart) {
            Text(stringResource(R.string.vehicle_page), style = BetterTheme.type.strong)
        }
        tabs.forEachIndexed { index, (tab, isOn) ->
            SwitchRow(
                stringResource(tabName(tab)),
                isOn,
                { on -> onChange(tabs.map { if (it.item == tab) it.copy(enabled = on) else it }) },
                icon = tabIcon(tab),
                height = 60.dp,
                last = index == tabs.lastIndex,
                enabled = tabs.canToggle(tab),
            )
        }
    }
}

@Composable
private fun WidgetCard(label: String?, onPick: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
    Card(modifier.fillMaxWidth(), PaddingValues(horizontal = 18.dp, vertical = 16.dp), gap = 12.dp) {
        Text(stringResource(R.string.android_widget), style = BetterTheme.type.strong)
        if (label != null) {
            SwitchRow(label, checked = true, onCheckedChange = { onRemove() }, last = true)
            return@Card
        }
        val shape = RoundedCornerShape(18.dp)
        val interaction = rememberInteraction()
        Row(
            Modifier
                .press(interaction, onPick)
                .pressEffect(interaction, shape)
                .border(2.dp, BetterTheme.colors.line, shape)
                .fillMaxWidth()
                .height(96.dp),
            Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            Icon(BetterIcon.PLUS, size = 26.dp)
            Text(stringResource(R.string.choose))
        }
    }
}
