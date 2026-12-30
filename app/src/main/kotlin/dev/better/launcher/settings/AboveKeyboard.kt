package dev.better.launcher.settings

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Строка с полем ввода видна целиком, её нижний край не ниже 16 dp над клавиатурой. Работает внутри прокрутки
 * с `imePadding`: сама система прокручивает только до строки текста, и низ поля с галочкой остались бы закрыты.
 */
@Composable
fun Modifier.aboveKeyboard(): Modifier {
    val view = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime.getBottom(density)
    LaunchedEffect(keyboard, size) {
        val margin = with(density) { 16.dp.toPx() }
        if (keyboard > 0) view.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + margin))
    }
    return bringIntoViewRequester(view).onSizeChanged { size = it }
}
