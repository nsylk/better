package dev.better.launcher.widgets

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import kotlin.math.sign

/** Палец лежит на элементе, который сдвиг вбок оставляет себе: ход трека, вкладки, сегменты. */
class SwipeGuard {
    var isHeld = false
        internal set
}

val LocalSwipeGuard = staticCompositionLocalOf { SwipeGuard() }

/** Сдвиг, начатый на этом элементе, карусель виджетов не листает. */
@Composable
fun Modifier.keepsSwipe(): Modifier {
    val guard = LocalSwipeGuard.current
    return pointerInput(guard) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            guard.isHeld = true
        }
    }
}

/** Первые 12 dp решают, чей жест: вбок листает карусель, вниз прокручивает содержимое. */
internal val DIRECTION_SLOP = 12.dp

/** Промежуток, с которым за пальцем идёт соседний виджет. */
internal val WIDGET_SPACING = 12.dp

/** С этого сдвига виджет перелистывается, даже если палец остановился. */
private val TURN_FROM = 64.dp

/** Быстрее этого, dp в секунду, — бросок: листает и короткий. */
private const val FLICK = 400f

/**
 * Листание пальцем. Направление решается один раз, по большей из осей: вбок ведёт карусель, вниз прокручивает
 * содержимое. Иначе при быстром косом махе, когда палец за один кадр проходит порог по обеим осям, содержимое
 * забирало бы жест первым, хотя палец шёл вбок.
 */
internal fun Modifier.carouselTouches(carousel: CarouselState, guard: SwipeGuard): Modifier = pointerInput(carousel, guard) {
    coroutineScope {
        val scope = this
        awaitEachGesture {
            // Проход «сверху вниз»: карусель видит палец раньше содержимого.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            guard.isHeld = false
            val first = awaitSideways(down) { guard.isHeld } ?: return@awaitEachGesture
            first.consume()
            val path = FingerPath(down.uptimeMillis)
            fun follow(change: PointerInputChange) =
                path.moveTo((change.position.x - down.position.x).toDp().value, change.uptimeMillis)
            follow(first)
            val drag = carousel.startDrag(scope, step = size.width + WIDGET_SPACING.toPx())
            // На выбор направления уходят ровно 12 dp, остальное виджет догоняет сразу.
            val passed = first.position.x - down.position.x
            drag.moveBy(passed - passed.sign * DIRECTION_SLOP.toPx())
            while (true) {
                val change = awaitChange(down.id)
                if (change == null) {
                    drag.release(turn = 0)
                    break
                }
                follow(change)
                drag.moveBy(change.position.x - change.previousPosition.x)
                change.consume()
                if (!change.pressed) {
                    drag.release(path.turn)
                    break
                }
            }
        }
    }
}

/**
 * Путь пальца вбок, в dp от места касания. Скорость считается по самому пути, а не счётчиком библиотеки:
 * когда события приходят с задержкой, тот на ровном движении влево иногда показывает скорость вправо.
 */
internal class FingerPath(private val startedAt: Long) {
    private var moved = 0f
    private var at = startedAt
    private var farthest = 0f
    private var farthestAt = startedAt

    fun moveTo(dp: Float, time: Long) {
        moved = dp
        at = time
        if (abs(dp) >= abs(farthest) || dp * farthest < 0) {
            farthest = dp
            farthestAt = time
        }
    }

    /** На сколько виджетов листает отпущенный палец: влево — к следующему. */
    val turn: Int
        get() {
            val back = abs(farthest) - abs(moved)
            val isThrownBack = back >= DIRECTION_SLOP.value && speed(back, farthestAt) >= FLICK
            val isEnough = abs(moved) >= TURN_FROM.value || speed(abs(moved), startedAt) >= FLICK
            return if (isEnough && !isThrownBack) -moved.sign.toInt() else 0
        }

    private fun speed(dp: Float, since: Long): Float = dp * 1_000 / (at - since).coerceAtLeast(1)
}

/** Касание, которое пошло вбок, или `null`: прокрутка, тап, чужой жест. */
private suspend fun AwaitPointerEventScope.awaitSideways(down: PointerInputChange, isHeld: () -> Boolean): PointerInputChange? {
    val slop = DIRECTION_SLOP.toPx()
    while (true) {
        val change = awaitChange(down.id)
        // Ручка слота забирает касание раньше.
        if (change == null || !change.pressed || change.isConsumed || isHeld()) return null
        val moved = change.position - down.position
        if (maxOf(abs(moved.x), abs(moved.y)) >= slop) return change.takeIf { abs(moved.x) > abs(moved.y) }
    }
}

private suspend fun AwaitPointerEventScope.awaitChange(id: PointerId): PointerInputChange? =
    awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id }
