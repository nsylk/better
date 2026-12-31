package dev.better.launcher.widgets

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import dev.better.core.data.settings.SlotWidget
import dev.better.core.design.theme.BetterMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Замкнутая карусель. Виджетов не больше пяти, поэтому собранный остаётся жить: сдвиг двигает готовую картинку
 * и ничего не собирает заново.
 *
 * Куда едет карусель, знает только она: состояние экрана приходит позже, и на занятом процессоре за это время палец
 * успевает сделать несколько взмахов.
 *
 * @param shown виджет на экране сейчас
 * @param onShown карусель доехала до виджета, до которого долистал палец
 */
@Stable
internal class CarouselState(
    val all: List<SlotWidget>,
    shown: SlotWidget,
    private val onShown: (SlotWidget) -> Unit,
) {
    /** Место в карусели, между соседними виджетами дробное. Кругов сколько угодно, поэтому за границы [all] выходит. */
    private var position by mutableFloatStateOf(all.indexOf(shown).toFloat())

    /** Место, где карусель остановится. Меняется сразу, когда палец отпущен или пришла команда. */
    private var target = all.indexOf(shown)

    /** Виджет, о котором карусель сообщила сама или который ей велели показать. */
    private var known = shown

    private val motion = MutatorMutex()
    private var commands = 0
    private var isTurning = false

    var isMoving by mutableStateOf(false)
        private set

    /** Виден один виджет, а в движении два. */
    val visible: Set<SlotWidget> by derivedStateOf { all.filterTo(mutableSetOf()) { abs(offsetOf(it)) < 1f } }

    /** Собранные виджеты: те, что уже показывались, и те, что собраны заранее. */
    private var ready by mutableStateOf(setOf(shown))

    private var isStarting = true

    /** Виджет собран или понадобился сейчас. */
    fun isAlive(widget: SlotWidget): Boolean = widget in ready || widget in visible

    /** Виджет попал в кадр. Те, что карусель проскочила между кадрами, сюда не приходят и не собираются. */
    fun onBuilt(widget: SlotWidget) {
        ready += widget
    }

    /** Сколько раз менялся размер слота: по нему подготовка начинается заново. */
    var resizes by mutableIntStateOf(0)
        private set

    /** Где стоит виджет, в ширинах слота: 0 — на экране, 1 — следующий справа. Ближайшим путём по кругу. */
    fun offsetOf(widget: SlotWidget): Float {
        val ahead = (all.indexOf(widget) - position).mod(all.size.toFloat())
        return if (ahead > all.size / 2f) ahead - all.size else ahead
    }

    /** Слот меняет ширину: перестраивать на каждом кадре нужно только то, что видно. */
    fun onResized() {
        ready = visible
        resizes++
    }

    /** Собирает остальные виджеты по одному, пока карусель стоит. Первый сдвиг тогда такой же лёгкий, как десятый. */
    suspend fun prepare() {
        delay(if (isStarting) PREPARE_AFTER_START_MS else PREPARE_AFTER_MS)
        isStarting = false
        snapshotFlow { isMoving }.collectLatest { moving ->
            while (!moving) {
                delay(PREPARE_EVERY_MS)
                ready += all.filter { it !in ready }.minByOrNull { abs(offsetOf(it)) } ?: break
            }
        }
    }

    /** Команда: точки, кнопка меню или настройка. Она важнее пальца, который лежит на карусели. */
    suspend fun turnTo(widgets: SlotWidgets) {
        known = widgets.shown
        val steps = widgets.copy(shown = widgetAt(target)).stepsTo(widgets.shown)
        if (steps == 0) return
        target += steps
        commands++
        isTurning = true
        try {
            move(MutatePriority.PreventUserInput) { glide() }
        } finally {
            isTurning = false
        }
    }

    /** @param step расстояние между соседними виджетами в пикселях */
    fun startDrag(scope: CoroutineScope, step: Float): Drag = Drag().also { drag ->
        scope.launch {
            move(MutatePriority.UserInput) {
                // Палец влево — следующий виджет, поэтому знак обратный.
                for (shift in drag.shifts) position -= shift / step
                glide()
            }
            val widget = widgetAt(target)
            if (widget != known) {
                known = widget
                onShown(widget)
            }
        }
    }

    /** Палец на карусели. Следующий взмах прерывает доводку прежнего, но не отменяет его шаг. */
    inner class Drag {
        internal val shifts = Channel<Float>(Channel.UNLIMITED)
        private val startedAt = commands
        private val isIgnored = isTurning

        fun moveBy(shift: Float) {
            shifts.trySend(shift)
        }

        /** @param turn на сколько виджетов листнул палец */
        fun release(turn: Int) {
            if (!isIgnored && startedAt == commands) target += turn
            shifts.close()
        }
    }

    private fun widgetAt(place: Int) = all[place.mod(all.size)]

    private suspend fun move(priority: MutatePriority, action: suspend () -> Unit) = motion.mutate(priority) {
        isMoving = true
        try {
            action()
        } finally {
            isMoving = false
        }
    }

    private suspend fun glide() {
        val path = if (target > position) floor(position).toInt() + 1..target else target..ceil(position).toInt() - 1
        if (abs(target - position) > 1f && path.any { widgetAt(it) !in ready }) {
            // Несколько взмахов накопилось, а виджеты между ними не собраны: ради мелькания собирать их незачем.
            // Место меняется только с кадром, чтобы следующий взмах из той же пачки успел его отменить.
            withFrameNanos { position = target.toFloat() }
            return
        }
        animate(
            position,
            target.toFloat(),
            animationSpec = tween(BetterMotion.PANEL, easing = BetterMotion.EasingIn),
        ) { value, _ -> position = value }
        position = target.toFloat()
    }

    private companion object {
        /** Сразу после включения машины процессор занят всеми сразу, и невидимое может подождать. */
        const val PREPARE_AFTER_START_MS = 15_000L

        /** Смена размера успевает закончиться. */
        const val PREPARE_AFTER_MS = 3_000L
        const val PREPARE_EVERY_MS = 500L
    }
}
