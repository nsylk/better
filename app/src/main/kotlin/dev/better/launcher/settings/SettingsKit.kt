package dev.better.launcher.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Card
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.Switch
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.pages.bleedBottom

/** Содержимое раздела. Прокручивается, если не помещается. */
@Composable
fun ColumnScope.SettingsBody(gap: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .bleedBottom(PANEL_PADDING)
            .fillMaxWidth()
            // Поле, в которое вводят текст, прокручивается в оставшееся над клавиатурой место.
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = PANEL_PADDING),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/** Поле панели настроек. */
private val PANEL_PADDING = 20.dp

/** Карточка со строками настроек. */
@Composable
fun RowsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier.fillMaxWidth(), PaddingValues(horizontal = 18.dp), gap = 0.dp) { SameTextScale { content() } }

/** Подпись слева, элемент управления справа, линия снизу. */
@Composable
fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    icon: BetterIcon? = null,
    height: Dp = 64.dp,
    last: Boolean = false,
    labelColor: Color = BetterTheme.colors.ink,
    control: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().height(height).bottomLine(BetterTheme.colors.line, !last),
        // Без значка промежуток нужен только длинной подписи.
        Arrangement.spacedBy(if (icon == null) 8.dp else 14.dp),
        Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, size = 26.dp) }
        Text(label, Modifier.weight(1f), color = labelColor)
        control()
    }
}

/** Строка с тумблером. Нажимается целиком. */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: BetterIcon? = null,
    height: Dp = 64.dp,
    last: Boolean = false,
    enabled: Boolean = true,
) {
    SettingRow(label, modifier.wholeRowSwitch(checked, enabled, onCheckedChange), icon, height, last) {
        // Состояние объявляет строка, тумблер в ней только картинка. Своя широкая зона касания ему не нужна.
        Switch(checked, onCheckedChange, label, Modifier.clearAndSetSemantics {}.width(64.dp), enabled)
    }
}

fun Modifier.wholeRowSwitch(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) =
    toggleable(
        value = checked,
        interactionSource = null,
        indication = null,
        enabled = enabled,
        role = Role.Switch,
        onValueChange = onChange,
    )

/** Две настройки в одной строке. */
@Composable
fun PairRow(last: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).bottomLine(BetterTheme.colors.line, !last),
        Arrangement.spacedBy(40.dp),
        Alignment.CenterVertically,
        content,
    )
}

@Composable
fun RowScope.Half(label: String, modifier: Modifier = Modifier, control: @Composable () -> Unit) {
    Row(modifier.weight(1f), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label)
        control()
    }
}

/** Строка, которая открывает отдельный экран. */
@Composable
fun LinkRow(
    label: String,
    value: String?,
    onClick: () -> Unit,
    last: Boolean = true,
    enabled: Boolean = true,
    interaction: MutableInteractionSource = rememberInteraction(),
) {
    val mute = BetterTheme.colors.mute
    Row(
        Modifier
            .press(interaction, onClick, enabled)
            .pressEffect(interaction, RoundedCornerShape(12.dp))
            .fillMaxWidth()
            .height(64.dp)
            .bottomLine(BetterTheme.colors.line, !last),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = if (enabled) BetterTheme.colors.ink else mute)
        value?.let { Text(it, color = mute) }
        Icon(BetterIcon.CHEVRON_RIGHT, tint = mute)
    }
}

/** Слово и галочка: доступ есть. */
@Composable
fun PositiveStatus(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = BetterTheme.colors.mute)
        Icon(BetterIcon.CHECK, size = 26.dp, tint = BetterTheme.colors.okInk)
    }
}

/** Крупная плитка выбора: приложение, строка списка. */
@Composable
fun Modifier.tile(interaction: MutableInteractionSource, radius: Dp, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(radius)
    return press(interaction, onClick).pressEffect(interaction, shape).background(BetterTheme.colors.card, shape)
}

val ColumnGap = 12.dp

/** Две колонки одинаковой ширины. */
@Composable
fun TwoColumns(modifier: Modifier = Modifier, left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(ColumnGap)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(ColumnGap), content = left)
        Column(Modifier.weight(1f), Arrangement.spacedBy(ColumnGap), content = right)
    }
}
