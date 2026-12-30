package dev.better.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.SurfaceFill

/** Боковая страница или панель. [backdrop] — размытая копия того, что под ней; без неё лист непрозрачный. */
@Composable
fun Sheet(
    title: String,
    modifier: Modifier = Modifier,
    fill: SurfaceFill = BetterTheme.colors.sheet,
    backdrop: ImageBitmap? = null,
    /** На сколько [backdrop] больше листа с каждой стороны. */
    backdropBleed: Dp = 0.dp,
    padding: Dp = 20.dp,
    gap: Dp = 16.dp,
    /** Боковая страница лежит в плоскости слота и тени на соседний не бросает. */
    hasShadow: Boolean = true,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.sheet)
    Box(
        modifier
            .then(if (hasShadow) Modifier.softShadow(shape, BetterTheme.effects.shadow) else Modifier)
            .clip(shape)
            .background(colors.background)
            .drawBehind {
                if (backdrop != null) {
                    val bleed = backdropBleed.roundToPx()
                    drawImage(
                        backdrop,
                        dstOffset = IntOffset(-bleed, -bleed),
                        dstSize = IntSize(size.width.toInt() + 2 * bleed, size.height.toInt() + 2 * bleed),
                        filterQuality = FilterQuality.High,
                    )
                }
            }
            .background(if (backdrop == null && colors.sheetOpaque != null) SolidColor(colors.sheetOpaque) else fill.brush)
            .border(1.dp, colors.sheetBorder, shape)
            // Касания по пустому месту страницы не должны уходить в приложение под ней.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .semantics { paneTitle = title },
    ) {
        Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.spacedBy(gap), content = content)
        overlay()
    }
}

/** Шапка страницы: заголовок, действия и крестик. */
@Composable
fun SheetHeader(
    title: String,
    closeLabel: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().height(56.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Text(title, Modifier.weight(1f).semantics { heading() }, style = BetterTheme.type.title)
        actions()
        IconButton(BetterIcon.CLOSE, closeLabel, onClose)
    }
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    gap: Dp = 8.dp,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .background(BetterTheme.colors.card, RoundedCornerShape(BetterTheme.radii.card))
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap, verticalAlignment),
        content = content,
    )
}

/** Плавающая панель контролов поверх чужого окна. */
@Composable
fun FloatingBar(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(8.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.menu)
    Row(
        modifier
            .softShadow(shape, BetterTheme.effects.shadow)
            .background(colors.floating.brush, shape)
            .border(1.dp, colors.sheetBorder, shape)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .padding(padding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Капсула меню. [isFloating] — раскрыта поверх страницы или окна: непрозрачная, с тенью. */
@Composable
fun Capsule(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(vertical = 8.dp),
    gap: Dp = 4.dp,
    isFloating: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.menu)
    Column(
        modifier
            .then(if (isFloating) Modifier.softShadow(shape, BetterTheme.effects.shadow) else Modifier)
            .background(if (isFloating) colors.floating.brush else colors.menu.brush, shape)
            .border(1.dp, if (isFloating) colors.sheetBorder else colors.menuBorder, shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** Метка с коротким значением: разъём, мощность. */
@Composable
fun Chip(text: String, modifier: Modifier = Modifier, icon: BetterIcon? = null) {
    Row(
        modifier
            .background(BetterTheme.colors.control, RoundedCornerShape(BetterTheme.radii.chip))
            .height(36.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, size = 20.dp) }
        Text(text, style = BetterTheme.type.caption)
    }
}

/** Линия по нижнему краю строки списка. */
fun Modifier.bottomLine(color: Color, visible: Boolean = true): Modifier = if (!visible) {
    this
} else {
    drawBehind {
        val width = 1.dp.toPx()
        drawLine(color, Offset(0f, size.height - width / 2), Offset(size.width, size.height - width / 2), width)
    }
}

/** Плитка с буквой на месте иконки, которую не удалось прочитать. */
@Composable
fun LetterTile(letter: String, tone: Int, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val (background, foreground) = LetterTones[Math.floorMod(tone, LetterTones.size)] to Color.White
    Box(
        modifier.background(background, RoundedCornerShape(size * BetterTheme.radii.tileFraction)).size(size),
        contentAlignment = Alignment.Center,
    ) {
        with(androidx.compose.ui.platform.LocalDensity.current) {
            Text(
                letter,
                style = BetterTheme.type.strong.copy(
                    fontSize = (size * 0.42f).toSp(),
                    lineHeight = (size * 0.5f).toSp(),
                    fontWeight = FontWeight.SemiBold,
                ),
                color = foreground,
            )
        }
    }
}

val LetterTones = listOf(Color(0xFF3F4754), Color(0xFF4E4458), Color(0xFF38524C), Color(0xFF57483C))

/** Рамка выбранного элемента. */
@Composable
fun Modifier.selectedBorder(selected: Boolean, radius: Dp, brush: Brush? = null): Modifier =
    if (selected) {
        border(3.dp, brush ?: SurfaceFill(BetterTheme.colors.selected).brush, RoundedCornerShape(radius))
    } else {
        this
    }
