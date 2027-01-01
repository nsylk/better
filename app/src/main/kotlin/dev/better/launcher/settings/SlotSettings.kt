package dev.better.launcher.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.design.component.Card
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.Segmented
import dev.better.core.design.component.Stepper
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.component.selectedBorder
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotsConfig
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.slots.SlotGeometry
import dev.better.launcher.ui.AppIcon
import dev.better.launcher.ui.LocalAppCatalog
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.percentText
import kotlin.math.roundToInt

@Composable
fun ColumnScope.SlotSettings(
    config: SlotsConfig,
    slots: SlotController,
    menuOnRight: Boolean,
    widgets: WidgetSettings,
    onWidgetsChange: ((WidgetSettings) -> WidgetSettings) -> Unit,
    onPickApp: (SlotId) -> Unit,
) {
    val visible = SlotGeometry.visibleRatio(config.layout.ratio, menuOnRight)
    SettingsBody {
        Part {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                SlotRatio.entries.forEach { ratio ->
                    RatioCard(ratio, ratio == visible) {
                        slots.setRatio(SlotGeometry.visibleRatio(ratio, menuOnRight))
                    }
                }
                SwapButton(slots::swapSides)
            }
        }
        // Карточки стоят в том же порядке, что и слоты на экране.
        val order = if (menuOnRight) config.layout.order.reversed() else config.layout.order
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            order.forEach { slot ->
                Part(hasParts = true) {
                    SlotCard(slot == config.layout.small, Modifier.weight(1f).fillMaxHeight()) {
                        if (slot == config.widgetSlot) {
                            WidgetSlotRows(widgets, { onPickApp(slot) }, onWidgetsChange)
                        } else {
                            AppSlotRows(slot, config[slot], slots) { onPickApp(slot) }
                        }
                    }
                }
            }
        }
    }
}

/** Рисунок пропорции и подпись. */
@Composable
private fun RowScope.RatioCard(ratio: SlotRatio, isSelected: Boolean, onClick: () -> Unit) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(20.dp)
    val interaction = rememberInteraction()
    val color = if (isSelected) colors.selected else colors.mute
    val name = "${ratio.first}:${ratio.second}"
    Row(
        Modifier
            .weight(1f)
            .press(interaction, onClick, role = Role.RadioButton)
            .semantics { selected = isSelected }
            .pressEffect(interaction, shape)
            .background(colors.control, shape)
            .selectedBorder(isSelected, 20.dp)
            .height(88.dp)
            .padding(horizontal = 18.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).height(48.dp), Arrangement.spacedBy(5.dp)) {
            Bar(ratio.first, color.copy(alpha = if (isSelected) 1f else 0.7f))
            Bar(ratio.second, color.copy(alpha = if (isSelected) 0.45f else 0.35f))
        }
        Text(name, style = BetterTheme.type.strong)
    }
}

@Composable
private fun RowScope.Bar(share: Int, color: Color) =
    Box(Modifier.weight(share.toFloat()).fillMaxHeight().background(color, RoundedCornerShape(8.dp)))

@Composable
private fun SwapButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = rememberInteraction()
    val label = stringResource(R.string.slot_swap)
    Box(
        Modifier
            .press(interaction, onClick)
            .semantics { contentDescription = label }
            .pressEffect(interaction, shape)
            .background(BetterTheme.colors.control, shape)
            .size(88.dp),
        Alignment.Center,
    ) { Icon(BetterIcon.SWAP_SIDES, size = 32.dp) }
}

/** Как открывать, коротко: оба вида деления экрана — один способ. */
private enum class OpenChoice(val label: Int, val mode: OpenMode) {
    WINDOW(R.string.open_mode_window, OpenMode.IN_SLOT),
    SPLIT(R.string.open_mode_split, OpenMode.DILINK_SPLIT),
    SCREEN(R.string.open_mode_screen, OpenMode.FULLSCREEN),
    ;

    companion object {
        fun of(mode: OpenMode) = when (mode) {
            OpenMode.IN_SLOT -> WINDOW
            OpenMode.DILINK_SPLIT, OpenMode.ANDROID_SPLIT -> SPLIT
            OpenMode.FULLSCREEN -> SCREEN
        }
    }
}

@Composable
private fun SlotCard(isSmall: Boolean, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier, PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 4.dp), gap = 12.dp) {
        Text(stringResource(if (isSmall) R.string.slot_small else R.string.slot_large), color = BetterTheme.colors.mute)
        content()
    }

@Composable
private fun AppSlotRows(slot: SlotId, config: SlotConfig, slots: SlotController, onPickApp: () -> Unit) {
    Part { SlotAppRow(config.app, onClick = onPickApp) }
    Part {
        Segmented(
            options = OpenChoice.entries,
            selected = OpenChoice.of(config.openMode),
            onSelect = { choice -> slots.configure(slot) { it.copy(openMode = choice.mode) } },
            label = stringResource(R.string.open_mode),
            modifier = Modifier.fillMaxWidth(),
        ) { stringResource(it.label) }
    }
    Part { SlotRows(slot, config, slots) }
}

@Composable
private fun SlotRows(slot: SlotId, config: SlotConfig, slots: SlotController) {
    SameTextScale {
        Column {
            SettingRow(stringResource(R.string.slot_scale)) {
                val percent = (config.scale * 100).roundToInt()
                fun set(value: Int): (() -> Unit)? =
                    if (value !in SCALE_RANGE) null else ({ slots.configure(slot) { it.copy(scale = value / 100f) } })
                Stepper(
                    percentText(percent),
                    onDecrease = set(percent - SCALE_STEP),
                    onIncrease = set(percent + SCALE_STEP),
                    decreaseLabel = stringResource(R.string.action_decrease),
                    increaseLabel = stringResource(R.string.action_increase),
                )
            }
            SwitchRow(
                stringResource(R.string.slot_autostart),
                config.autostart,
                { on -> slots.configure(slot) { it.copy(autostart = on) } },
            )
            SwitchRow(
                stringResource(R.string.slot_restore_after_sleep),
                config.restoreAfterSleep,
                { on -> slots.configure(slot) { it.copy(restoreAfterSleep = on) } },
                last = true,
            )
        }
    }
}

private val SCALE_RANGE = 75..125
private const val SCALE_STEP = 5

/** Приложение слота, по касанию меняется. [large] — размер для мастера первого запуска. */
@Composable
fun SlotAppRow(app: ComponentRef?, large: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (large) 20.dp else 18.dp)
    val gap = if (large) 16.dp else 14.dp
    val style = if (large) BetterTheme.type.action else BetterTheme.type.strong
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
        if (app == null) {
            Icon(BetterIcon.PLUS, size = 26.dp)
            Text(stringResource(R.string.slot_app_none), Modifier.weight(1f), style)
        } else {
            AppIcon(app, size = if (large) 60.dp else 52.dp)
            Text(LocalAppCatalog.current.label(app), Modifier.weight(1f), style)
        }
        Icon(BetterIcon.CHEVRON_RIGHT, tint = BetterTheme.colors.mute)
    }
}
