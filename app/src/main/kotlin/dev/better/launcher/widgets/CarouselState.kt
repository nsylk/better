package dev.better.launcher.widgets

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.pager.PagerState
import dev.better.core.data.settings.SlotWidget
import dev.better.core.design.theme.BetterMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Куда едет карусель. Знать это нужно самой карусели: пагер узнаёт свою цель, только когда тронется, а состояние
 * экрана приходит ещё позже. На занятом процессоре за это время палец успевает сделать несколько взмахов.
 *
 * @param shown виджет на экране сейчас
 * @param onShown карусель доехала до виджета, до которого долистал палец
 */
internal class CarouselState(
    val pager: PagerState,
    private val all: List<SlotWidget>,
    shown: SlotWidget,
    private val onShown: (SlotWidget) -> Unit,
) {
    /** Страница, на которой карусель остановится. Меняется сразу, когда палец отпущен или пришла команда. */
    private var target = pager.currentPage

    /** Виджет, о котором карусель сообщила сама или который ей велели показать. */
    private var known = shown

    private var commands = 0
    private var isTurning = false

    private fun widgetAt(page: Int) = all[page % all.size]

    /** Команда: точки, кнопка меню или настройка. Она важнее пальца, который лежит на карусели. */
    suspend fun turnTo(widgets: SlotWidgets) {
        known = widgets.shown
        val steps = widgets.copy(shown = widgetAt(target)).stepsTo(widgets.shown)
        if (steps == 0) return
        target += steps
        commands++
        isTurning = true
        try {
            // Обычная анимация пагера уступает и пальцу, и доводке прерванного жеста, поэтому приоритет свой.
            pager.scroll(MutatePriority.PreventUserInput) { glide() }
            pager.scrollToPage(target)
        } finally {
            isTurning = false
        }
    }

    fun startDrag(scope: CoroutineScope): Drag = Drag().also { drag ->
        scope.launch {
            pager.scroll(MutatePriority.UserInput) {
                // Палец влево — следующий виджет, поэтому знак обратный.
                for (move in drag.moves) scrollBy(-move)
                glide()
            }
            // Доли пикселя, которые накопились за анимацию.
            pager.scrollToPage(target)
            val widget = widgetAt(target)
            if (widget != known) {
                known = widget
                onShown(widget)
            }
        }
    }

    /** Палец на карусели. Следующий взмах прерывает доводку прежнего, но не отменяет его шаг. */
    inner class Drag {
        internal val moves = Channel<Float>(Channel.UNLIMITED)
        private val startedAt = commands
        private val isIgnored = isTurning

        fun moveBy(delta: Float) {
            moves.trySend(delta)
        }

        /** @param turn на сколько виджетов листнул палец */
        fun release(turn: Int) {
            if (!isIgnored && startedAt == commands) target += turn
            moves.close()
        }
    }

    private suspend fun ScrollScope.glide() {
        with(pager) { updateTargetPage(target) }
        val step = pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing
        val distance = (target - pager.currentPage - pager.currentPageOffsetFraction) * step
        var passed = 0f
        animate(0f, distance, animationSpec = tween(BetterMotion.PANEL, easing = BetterMotion.EasingIn)) { value, _ ->
            passed += scrollBy(value - passed)
        }
    }
}
