package dev.better.core.design.component

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.better.core.design.theme.BetterTheme

/** Цвет текста и иконок внутри текущего элемента. */
val LocalContentColor = compositionLocalOf { Color.White }

/**
 * Высота строки ровно по стилю, как в CSS. Compose не делает строку ниже самих глифов,
 * и крупные числа занимали бы больше места, чем в макете.
 */
private fun Modifier.exactLineHeight(lineHeight: TextUnit): Modifier = if (!lineHeight.isSp) {
    this
} else {
    layout { measurable, constraints ->
        val height = lineHeight.roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
    }
}

/**
 * Текст в одну строку, если не указано иное: подписи в оболочке короткие и не переносятся.
 *
 * При крупном системном шрифте растёт, пока помещается, и не становится мельче обычного размера:
 * лучше подпись чуть меньше, чем обрезанная. Соседние подписи объединяет [SameTextScale].
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = BetterTheme.type.body,
    color: Color = LocalContentColor.current,
    align: TextAlign = TextAlign.Unspecified,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val fontScale = LocalDensity.current.fontScale
    val canGrow = fontScale > 1f && maxLines == 1
    // Группе с запасом [SameTextScale] разрешено уменьшать подписи и при обычном шрифте.
    val group = LocalTextScaleGroup.current.takeIf { canGrow || (it != null && it.smallest < 1f && maxLines == 1) }
    val autoSize = remember(style.fontSize, fontScale, canGrow, group) {
        if (canGrow && group == null) {
            TextAutoSize.StepBased(style.fontSize / fontScale, style.fontSize, 0.5.sp)
        } else {
            null
        }
    }
    val sized = if (group == null) modifier else modifier.reportFit(group, text, style)
    BasicText(
        text = text,
        modifier = if (maxLines == 1) sized.exactLineHeight(style.lineHeight) else sized,
        style = style.merge(
            color = color,
            fontSize = if (group == null) TextUnit.Unspecified else style.fontSize * group.scale,
            textAlign = align,
        ),
        overflow = overflow,
        softWrap = maxLines > 1,
        maxLines = maxLines,
        autoSize = autoSize,
    )
}
