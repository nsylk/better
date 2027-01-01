package dev.better.launcher.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.WidgetMode
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.design.component.Card
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.Segmented
import dev.better.core.design.component.Switch
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotId
import dev.better.launcher.R
import dev.better.launcher.ui.Part

/** Что показывает слот. */
private enum class SlotContent(val label: Int) {
    APP(R.string.slot_content_app),
    WIDGETS(R.string.slot_content_widgets),
}

/** Стоит в шапке выбора. Касание меняет содержимое слота сразу. */
@Composable
fun SlotContentSwitch(slot: SlotId, slots: SlotController) {
    val config by slots.config.collectAsStateWithLifecycle()
    Segmented(
        options = SlotContent.entries,
        selected = if (slot == config.widgetSlot) SlotContent.WIDGETS else SlotContent.APP,
        onSelect = { if (it == SlotContent.WIDGETS) slots.showWidgets(slot) else slots.showApp(slot) },
        label = stringResource(R.string.slot_content),
        modifier = Modifier.width(320.dp),
    ) { stringResource(it.label) }
}

fun widgetLabel(widget: SlotWidget): Int = when (widget) {
    SlotWidget.MUSIC -> R.string.widget_music
    SlotWidget.CHARGE -> R.string.charge_title
    SlotWidget.STATIONS -> R.string.stations_title
    SlotWidget.WEATHER -> R.string.weather_title
    SlotWidget.VEHICLE -> R.string.vehicle_title
}

fun widgetIcon(widget: SlotWidget): BetterIcon = when (widget) {
    SlotWidget.MUSIC -> BetterIcon.MUSIC
    SlotWidget.CHARGE -> BetterIcon.BOLT
    SlotWidget.STATIONS -> BetterIcon.STATION
    SlotWidget.WEATHER -> BetterIcon.SNOW
    SlotWidget.VEHICLE -> BetterIcon.CAR
}

val WidgetSettings.isSingle: Boolean get() = mode == WidgetMode.SINGLE

/** Последний включённый выключить нельзя: слоту нечего было бы показать. */
fun WidgetSettings.canToggle(widget: SlotWidget): Boolean = enabledItems != listOf(widget)

fun WidgetSettings.toggled(widget: SlotWidget, on: Boolean): WidgetSettings {
    if (!on && !canToggle(widget)) return this
    return copy(items = items.map { if (it.item == widget) it.copy(enabled = on) else it })
}

fun WidgetSettings.moved(from: Int, to: Int): WidgetSettings {
    if (from !in items.indices || to !in items.indices) return this
    return copy(items = items.toMutableList().apply { add(to, removeAt(from)) })
}

private fun WidgetSettings.show(single: Boolean) = copy(mode = if (single) WidgetMode.SINGLE else WidgetMode.CAROUSEL)

/** Набор и порядок виджетов. [canEdit] выключается во время движения. */
@Composable
fun ColumnScope.WidgetSetSettings(set: WidgetSettings, canEdit: Boolean, onChange: ((WidgetSettings) -> WidgetSettings) -> Unit) {
    SettingsBody {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(ColumnGap)) {
            Card(
                Modifier.width(480.dp),
                PaddingValues(start = if (set.isSingle) 18.dp else 10.dp, top = 4.dp, end = 18.dp, bottom = 4.dp),
                gap = 0.dp,
            ) {
                SameTextScale {
                    if (set.isSingle) {
                        PinnedChoice(set, canEdit) { widget -> onChange { it.copy(current = widget) } }
                    } else {
                        WidgetList(set, canEdit, onChange)
                    }
                }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(ColumnGap)) {
                Card(Modifier.fillMaxWidth()) {
                    ShowSwitch(set.isSingle) { single -> onChange { it.show(single) } }
                }
                if (SlotWidget.MUSIC in set.reachable) {
                    RowsCard {
                        SwitchRow(
                            stringResource(R.string.music_after_sleep),
                            set.resumeMusic,
                            { on -> onChange { it.copy(resumeMusic = on) } },
                            icon = BetterIcon.MUSIC,
                            last = true,
                        )
                    }
                }
            }
        }
    }
}

/** «Листать» или «Один». */
@Composable
fun ShowSwitch(isSingle: Boolean, onChange: (Boolean) -> Unit) = Segmented(
    options = listOf(false, true),
    selected = isSingle,
    onSelect = onChange,
    label = stringResource(R.string.widgets_show),
    modifier = Modifier.fillMaxWidth(),
) { single -> stringResource(if (single) R.string.widgets_single else R.string.widgets_carousel) }

@Composable
private fun WidgetList(set: WidgetSettings, canEdit: Boolean, onChange: ((WidgetSettings) -> WidgetSettings) -> Unit) {
    ReorderableRows(
        items = set.items,
        keyOf = { it.item },
        rowHeight = ROW,
        firstMovable = 0,
        enabled = canEdit,
        onMove = { from, to -> onChange { it.moved(from, to) } },
    ) { (widget, isOn), index, handle ->
        val label = stringResource(widgetLabel(widget))
        val canToggle = canEdit && set.canToggle(widget)
        val toggle = { on: Boolean -> onChange { it.toggled(widget, on) } }
        Row(
            Modifier
                .wholeRowSwitch(isOn, canToggle, toggle)
                .fillMaxWidth()
                .height(ROW)
                .bottomLine(BetterTheme.colors.line, index != set.items.lastIndex),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically,
        ) {
            val move = stringResource(R.string.menu_item_move, label)
            Box(
                handle.size(32.dp, 56.dp).alpha(if (canEdit) 1f else 0.35f).semantics { contentDescription = move },
                Alignment.Center,
            ) { Icon(BetterIcon.GRIP, size = 26.dp, tint = BetterTheme.colors.mute) }
            Icon(widgetIcon(widget), size = 28.dp)
            Text(label, Modifier.weight(1f))
            Switch(isOn, toggle, label, Modifier.clearAndSetSemantics {}, canToggle)
        }
    }
}

/** Режим «Один»: выбирают из всех виджетов, и из тех, что в карусели выключены. */
@Composable
private fun PinnedChoice(set: WidgetSettings, canEdit: Boolean, onPick: (SlotWidget) -> Unit) {
    set.items.forEachIndexed { index, (widget, _) ->
        val isSelected = widget == set.current
        Row(
            Modifier
                .selectable(
                    selected = isSelected,
                    interactionSource = null,
                    indication = null,
                    enabled = canEdit,
                    role = Role.RadioButton,
                    onClick = { onPick(widget) },
                )
                .fillMaxWidth()
                .height(ROW)
                .bottomLine(BetterTheme.colors.line, index != set.items.lastIndex)
                .alpha(if (canEdit || isSelected) 1f else 0.45f),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically,
        ) {
            Icon(widgetIcon(widget), size = 28.dp)
            Text(
                stringResource(widgetLabel(widget)),
                Modifier.weight(1f),
                if (isSelected) BetterTheme.type.strong else BetterTheme.type.body,
            )
            if (isSelected) Icon(BetterIcon.CHECK, size = 28.dp, tint = BetterTheme.colors.okInk)
        }
    }
}

private val ROW = 72.dp

/** Карточка слота с виджетами в разделе «Слоты». Масштаб и автозапуск относятся к приложению, здесь их нет. */
@Composable
fun WidgetSlotRows(
    set: WidgetSettings,
    onOpen: () -> Unit,
    onChange: ((WidgetSettings) -> WidgetSettings) -> Unit,
) {
    Part {
        SlotWidgetsRow(onClick = onOpen)
        ShowSwitch(set.isSingle) { single -> onChange { it.show(single) } }
    }
    Part {
        Row(Modifier.fillMaxWidth().height(64.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            set.reachable.forEach { widget ->
                val label = stringResource(widgetLabel(widget))
                Box(Modifier.size(56.dp).semantics { contentDescription = label }, Alignment.Center) {
                    Icon(widgetIcon(widget), size = 30.dp)
                }
            }
        }
    }
}

/** Того же вида, что и [SlotAppRow]: вместо приложения в слоте виджеты. */
@Composable
fun SlotWidgetsRow(large: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (large) 20.dp else 18.dp)
    val gap = if (large) 16.dp else 14.dp
    val tile = if (large) 60.dp else 52.dp
    val interaction = rememberInteraction()
    Row(
        Modifier
            .press(interaction, onClick)
            .pressEffect(interaction, shape)
            .background(BetterTheme.colors.control, shape)
            .fillMaxWidth()
            .height(if (large) 88.dp else 80.dp)
            .padding(horizontal = gap),
        Arrangement.spacedBy(gap),
        Alignment.CenterVertically,
    ) {
        Box(
            Modifier.background(BetterTheme.colors.card, RoundedCornerShape(tile * BetterTheme.radii.tileFraction)).size(tile),
            Alignment.Center,
        ) { Icon(BetterIcon.WIDGET, size = if (large) 34.dp else 30.dp) }
        Text(
            stringResource(R.string.slot_content_widgets),
            Modifier.weight(1f),
            if (large) BetterTheme.type.action else BetterTheme.type.strong,
        )
        Icon(BetterIcon.CHEVRON_RIGHT, tint = BetterTheme.colors.mute)
    }
}
