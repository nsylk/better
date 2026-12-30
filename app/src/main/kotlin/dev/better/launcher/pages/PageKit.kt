package dev.better.launcher.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.better.core.design.component.Card
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.component.LocalContentColor
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.theme.BetterTheme

/**
 * Содержимое страницы под шапкой. Если не помещается (крупный шрифт, низкое окно), прокручивается,
 * а [bottom] остаётся прижатым к низу, пока место есть.
 */
@Composable
fun ColumnScope.PageBody(
    gap: Dp = 16.dp,
    /** На сколько поднять содержимое к шапке: у крупного числа сверху много воздуха. */
    lift: Dp = 0.dp,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val visible = maxHeight
        Column(
            Modifier
                .bleed(top = HERO_LIFT, sides = SHEET_PADDING)
                .verticalScroll(rememberScrollState())
                .padding(start = SHEET_PADDING, top = HERO_LIFT, end = SHEET_PADDING, bottom = SHEET_PADDING)
                .heightIn(min = visible)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.fillMaxWidth().offset(y = -lift), Arrangement.spacedBy(gap), content = content)
            if (bottom != null) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap), content = bottom)
        }
    }
}

/** Две колонки широкого виджета. Прокручиваются вместе. [lift] поднимает только левую: крупное число стоит в ней. */
@Composable
fun ColumnScope.WideBody(
    gap: Dp = 16.dp,
    lift: Dp = 0.dp,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
) = PageBody(gap) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(24.dp)) {
        Column(Modifier.weight(1f).offset(y = -lift), Arrangement.spacedBy(gap), content = left)
        Column(Modifier.weight(1f), Arrangement.spacedBy(gap), content = right)
    }
}

/** Сообщение в широком виджете не растягивается: оно той же ширины, что на боковой странице. */
@Composable
fun ColumnScope.NarrowPart(isWide: Boolean, content: @Composable ColumnScope.() -> Unit) {
    if (isWide) Column(Modifier.weight(1f).width(PAGE_COLUMN), content = content) else content()
}

private val PAGE_COLUMN = 352.dp

/** Список прокручивается до самого края листа, а не до его внутреннего поля [by]. */
fun Modifier.bleedBottom(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxHeight = constraints.maxHeight + extra, minHeight = 0))
    layout(placeable.width, (placeable.height - extra).coerceIn(constraints.minHeight, constraints.maxHeight)) {
        placeable.place(0, 0)
    }
}

private val SHEET_PADDING = 20.dp

/**
 * Область прокрутки заходит на поля листа: она обрезает содержимое, а свечение кнопок
 * и метка на полосе заряда выступают за его границы.
 */
private fun Modifier.bleed(top: Dp, sides: Dp): Modifier = layout { measurable, constraints ->
    val topPx = top.roundToPx()
    val sidesPx = sides.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = 0,
            minHeight = 0,
            maxWidth = constraints.maxWidth + 2 * sidesPx,
            maxHeight = constraints.maxHeight + topPx + sidesPx,
        ),
    )
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-sidesPx, -topPx) }
}

/**
 * Число и единица мельче и спокойнее, на одной базовой линии.
 *
 * @param inline единица стоит в строке числа и, как в тексте, немного увеличивает её высоту
 */
@Composable
fun NumberWithUnit(
    number: String,
    unit: String,
    modifier: Modifier = Modifier,
    style: TextStyle = BetterTheme.type.number,
    unitStyle: TextStyle = BetterTheme.type.caption,
    color: Color = LocalContentColor.current,
    unitColor: Color = BetterTheme.colors.mute,
    gap: Dp = 4.dp,
    inline: Boolean = true,
) {
    // Центры строк разного кегля при общей базовой линии расходятся на эту долю разницы размеров.
    val drop = if (inline) with(LocalDensity.current) { (style.fontSize.toDp() - unitStyle.fontSize.toDp()) * 0.364f } else 0.dp
    Row(modifier.padding(bottom = drop), Arrangement.spacedBy(gap)) {
        Text(number, Modifier.alignByBaseline(), style, color)
        Text(unit, Modifier.alignByBaseline(), unitStyle, unitColor)
    }
}

/** Плитка в половину ширины страницы. */
@Composable
fun RowScope.StatTile(label: String, icon: BetterIcon? = null, about: String? = null, value: @Composable () -> Unit) {
    Card(Modifier.weight(1f).fillMaxHeight(), PaddingValues(horizontal = 16.dp, vertical = 14.dp), gap = 4.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(label, style = BetterTheme.type.caption, color = BetterTheme.colors.mute)
            icon?.let { Icon(it, Modifier.semantics { about?.let { text -> contentDescription = text } }, 24.dp, BetterTheme.colors.mute) }
        }
        value()
    }
}

@Composable
fun TileRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp), content = content)

/** Подпись слева, значение справа, по базовой линии. */
@Composable
fun LabeledValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = BetterTheme.type.action,
) {
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(label, Modifier.alignByBaseline(), color = BetterTheme.colors.mute)
        Text(value, Modifier.alignByBaseline(), style)
    }
}

@Composable
fun ListLine(label: String, value: String, last: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).bottomLine(BetterTheme.colors.line, !last),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        Text(label, color = BetterTheme.colors.mute)
        Text(value, style = BetterTheme.type.action)
    }
}

/** Мелкие значения через интервал, без точек-разделителей. */
@Composable
fun Values(values: List<String>, modifier: Modifier = Modifier, style: TextStyle = BetterTheme.type.caption) {
    Row(modifier, Arrangement.spacedBy(12.dp)) {
        values.forEach { Text(it, style = style, color = BetterTheme.colors.mute) }
    }
}

/** Крупное число поднимается к шапке. */
val HERO_LIFT = 8.dp
