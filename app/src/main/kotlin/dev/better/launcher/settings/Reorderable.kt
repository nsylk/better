package dev.better.launcher.settings

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/** Новое место строки, которую перетащили на [offset] пикселей. Строки до [firstMovable] закреплены. */
internal fun dropIndex(from: Int, offset: Float, rowPx: Float, count: Int, firstMovable: Int): Int =
    (from + (offset / rowPx).roundToInt()).coerceIn(firstMovable, count - 1)

/**
 * Список строк одной высоты, которые переставляются за ручку. Порядок сохраняется, когда палец отпущен.
 *
 * @param row последний параметр — модификатор ручки
 */
@Composable
fun <T> ReorderableRows(
    items: List<T>,
    keyOf: (T) -> Any,
    rowHeight: Dp,
    firstMovable: Int,
    enabled: Boolean,
    onMove: (from: Int, to: Int) -> Unit,
    row: @Composable (item: T, index: Int, handle: Modifier) -> Unit,
) {
    var dragged by remember { mutableIntStateOf(-1) }
    var offset by remember { mutableFloatStateOf(0f) }
    var rowPx by remember { mutableFloatStateOf(1f) }
    val move by rememberUpdatedState(onMove)
    val count by rememberUpdatedState(items.size)
    val target = if (dragged >= 0) dropIndex(dragged, offset, rowPx, items.size, firstMovable) else -1

    Column {
        items.forEachIndexed { index, item ->
            key(keyOf(item)) {
                val currentIndex by rememberUpdatedState(index)
                val shift = when {
                    dragged < 0 -> 0f
                    index == dragged -> offset
                    index in (dragged + 1)..target -> -rowPx
                    index in target until dragged -> rowPx
                    else -> 0f
                }
                val handle = if (!enabled || index < firstMovable) {
                    Modifier
                } else {
                    Modifier.pointerInput(Unit) {
                        rowPx = rowHeight.toPx()
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragged = currentIndex
                                offset = 0f
                            },
                            onDragEnd = {
                                val to = dropIndex(dragged, offset, rowPx, count, firstMovable)
                                if (dragged >= 0 && to != dragged) move(dragged, to)
                                dragged = -1
                                offset = 0f
                            },
                            onDragCancel = {
                                dragged = -1
                                offset = 0f
                            },
                        ) { change, amount ->
                            change.consume()
                            offset += amount
                        }
                    }
                }
                Box(
                    Modifier.zIndex(if (index == dragged) 1f else 0f).offset { IntOffset(0, shift.roundToInt()) },
                ) { row(item, index, handle) }
            }
        }
    }
}
