package dev.better.launcher.widgets

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.theme.BetterMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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

/** С этого сдвига виджет перелистывается, даже если палец остановился. */
private val TURN_FROM = 64.dp

/** Быстрее этого, на dp в секунду, — бросок: листает и короткий. */
private val FLICK = 400.dp

/**
 * Листание пальцем. Направление решается один раз, по большей из осей: вбок ведёт карусель, вниз прокручивает
 * содержимое. Собственный жест пагера для этого не годится: при быстром косом махе палец за один кадр проходит
 * порог по обеим осям, и содержимое забирает жест первым, хотя палец шёл вбок.
 */
internal fun Modifier.carouselTouches(pager: PagerState, guard: SwipeGuard): Modifier = pointerInput(pager, guard) {
    coroutineScope {
        val scope = this
        awaitEachGesture {
            // Проход «сверху вниз»: карусель видит палец раньше содержимого.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            guard.isHeld = false
            val velocity = VelocityTracker().apply { addPointerInputChange(down) }
            val first = awaitSideways(down, velocity) { guard.isHeld } ?: return@awaitEachGesture
            first.consume()
            val drag = CarouselDrag(scope, pager)
            // На выбор направления уходят ровно 12 dp, остальное виджет догоняет сразу.
            val passed = first.position.x - down.position.x
            drag.moveBy(passed - passed.sign * DIRECTION_SLOP.toPx())
            while (true) {
                val change = awaitChange(down.id)
                if (change == null) {
                    drag.release(turn = 0)
                    break
                }
                velocity.addPointerInputChange(change)
                drag.moveBy(change.position.x - change.previousPosition.x)
                change.consume()
                if (!change.pressed) {
                    val moved = (change.position.x - down.position.x).toDp()
                    drag.release(turnAfter(moved, velocity.calculateVelocity().x.toDp()))
                    break
                }
            }
        }
    }
}

/** На сколько виджетов листает отпущенный палец: влево — к следующему. */
internal fun turnAfter(moved: Dp, perSecond: Dp): Int = when {
    // Бросок назад отменяет уже пройденный путь.
    abs(perSecond.value) >= FLICK.value -> if ((perSecond > 0.dp) == (moved > 0.dp)) direction(moved) else 0
    abs(moved.value) >= TURN_FROM.value -> direction(moved)
    else -> 0
}

private fun direction(moved: Dp): Int = if (moved < 0.dp) 1 else -1

/** Касание, которое пошло вбок, или `null`: прокрутка, тап, чужой жест. */
private suspend fun AwaitPointerEventScope.awaitSideways(
    down: PointerInputChange,
    velocity: VelocityTracker,
    isHeld: () -> Boolean,
): PointerInputChange? {
    val slop = DIRECTION_SLOP.toPx()
    while (true) {
        val change = awaitChange(down.id)
        // Ручка слота забирает касание раньше.
        if (change == null || !change.pressed || change.isConsumed || isHeld()) return null
        velocity.addPointerInputChange(change)
        val moved = change.position - down.position
        if (maxOf(abs(moved.x), abs(moved.y)) >= slop) return change.takeIf { abs(moved.x) > abs(moved.y) }
    }
}

private suspend fun AwaitPointerEventScope.awaitChange(id: PointerId): PointerInputChange? =
    awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == id }

/** Ведёт карусель за пальцем и доводит её до виджета. Кнопка меню прерывает и то и другое. */
private class CarouselDrag(scope: CoroutineScope, pager: PagerState) {
    private val moves = Channel<Float>(Channel.UNLIMITED)
    private var turn = 0

    init {
        // Второй взмах вдогонку: прежний виджет ещё доезжает, и считать надо от него.
        val from = pager.targetPage
        scope.launch {
            pager.scroll(MutatePriority.UserInput) {
                // Палец влево — следующий виджет, поэтому знак обратный.
                for (move in moves) scrollBy(-move)
                glideTo(pager, from + turn)
            }
            pager.dropFraction()
        }
    }

    fun moveBy(delta: Float) {
        moves.trySend(delta)
    }

    fun release(turn: Int) {
        this.turn = turn
        moves.close()
    }
}

/**
 * Листает до [page], даже если на карусели лежит палец: кнопка важнее. Обычная анимация пагера уступает и пальцу,
 * и доводке прерванного жеста, поэтому приоритет держится до самого конца.
 */
internal suspend fun PagerState.turnTo(page: Int) {
    if (layoutInfo.pageSize == 0) return scrollToPage(page)
    scroll(MutatePriority.PreventUserInput) { glideTo(this@turnTo, page) }
    dropFraction()
}

private suspend fun ScrollScope.glideTo(pager: PagerState, page: Int) {
    with(pager) { updateTargetPage(page) }
    val step = pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing
    val distance = (page - pager.currentPage - pager.currentPageOffsetFraction) * step
    var passed = 0f
    animate(0f, distance, animationSpec = tween(BetterMotion.PANEL, easing = BetterMotion.EasingIn)) { value, _ ->
        passed += scrollBy(value - passed)
    }
}

/** Доли пикселя, которые накопились за анимацию. */
private suspend fun PagerState.dropFraction() {
    if (currentPageOffsetFraction != 0f) scrollToPage(currentPage)
}
