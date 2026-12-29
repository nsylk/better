package dev.better.core.design.component

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.better.core.design.theme.BetterTheme

/** Цвет текста и иконок внутри текущего элемента. */
val LocalContentColor = compositionLocalOf { Color.White }

/** Текст в одну строку, если не указано иное: подписи в оболочке короткие и не переносятся. */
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
    BasicText(
        text = text,
        modifier = modifier,
        style = style.merge(color = color, textAlign = align),
        overflow = overflow,
        softWrap = maxLines > 1,
        maxLines = maxLines,
    )
}
