package dev.better.core.design.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer

/**
 * Общий масштаб соседних подписей: наименьший из тех, при которых каждая помещается.
 * Доля от системного масштаба шрифта, 1 — подпись выросла полностью.
 */
@Stable
class TextScaleGroup internal constructor(internal val smallest: Float) {
    private val fits = mutableStateMapOf<Any, Float>()

    val scale: Float get() = fits.values.minOrNull() ?: 1f

    /** Только уменьшает: подпись, которой стало свободнее из-за соседней, не растёт обратно, и размер не качается. */
    internal fun report(key: Any, fit: Float) {
        if (fit < (fits[key] ?: Float.MAX_VALUE)) fits[key] = fit
    }

    internal fun forget(key: Any) {
        fits.remove(key)
    }
}

internal val LocalTextScaleGroup = compositionLocalOf<TextScaleGroup?> { null }

/**
 * Подписи внутри растут вместе с системным шрифтом одинаково.
 *
 * @param smallest до какой доли обычного размера они уменьшаются, если не помещаются и без увеличения
 */
@Composable
fun SameTextScale(smallest: Float = 1f, content: @Composable () -> Unit) {
    val group = remember(smallest) { TextScaleGroup(smallest) }
    CompositionLocalProvider(LocalTextScaleGroup provides group, content = content)
}

/** Сообщает группе, насколько подписи хватает места. */
@Composable
internal fun Modifier.reportFit(group: TextScaleGroup, text: String, style: TextStyle): Modifier {
    val fontScale = LocalDensity.current.fontScale
    val key = remember(group, text, style, fontScale) { Any() }
    DisposableEffect(group, key) { onDispose { group.forget(key) } }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val fits = remember(measurer, group, text, style, fontScale) { FitSearch(measurer, text, style, group.smallest / fontScale) }
    return layout { measurable, constraints ->
        group.report(key, if (constraints.hasBoundedWidth) fits.within(constraints.maxWidth) else 1f)
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

/**
 * Подбор масштаба измерением: ширина букв округляется до пикселя, и подпись, уменьшенная ровно
 * во столько раз, во сколько не помещалась, может снова не поместиться.
 */
private class FitSearch(
    private val measurer: TextMeasurer,
    private val text: String,
    private val style: TextStyle,
    private val smallest: Float,
) {
    private val natural = widthAt(1f)
    private var lastWidth = -1
    private var lastFit = 1f

    fun within(maxWidth: Int): Float {
        if (natural <= maxWidth) return 1f
        if (maxWidth != lastWidth) {
            lastWidth = maxWidth
            var scale = maxWidth.toFloat() / natural
            while (scale > smallest && widthAt(scale) > maxWidth) scale -= STEP
            lastFit = scale.coerceAtLeast(smallest)
        }
        return lastFit
    }

    private fun widthAt(scale: Float) =
        measurer.measure(text, style.copy(fontSize = style.fontSize * scale), softWrap = false, maxLines = 1).size.width

    private companion object {
        const val STEP = 0.02f
    }
}
