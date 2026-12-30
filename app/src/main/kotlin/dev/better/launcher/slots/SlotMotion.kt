package dev.better.launcher.slots

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.util.lerp
import dev.better.core.design.theme.BetterMotion
import dev.better.core.pip.SlotId

/** Место слота в области, dp. */
data class SlotPlace(val x: Float, val width: Float)

/** Места обоих слотов и полосы между ними. Скрытый слот остаётся на своём месте под раскрытым. */
data class SlotPlaces(val a: SlotPlace, val b: SlotPlace, val dividerX: Float) {
    operator fun get(slot: SlotId) = if (slot == SlotId.A) a else b

    companion object {
        fun of(geometry: SlotGeometry, expanded: SlotId?, areaWidth: Float): SlotPlaces {
            fun place(slot: SlotId) =
                if (slot == expanded) SlotPlace(0f, areaWidth) else SlotPlace(geometry.xOf(slot), geometry.widthOf(slot))
            return SlotPlaces(place(SlotId.A), place(SlotId.B), geometry.dividerX)
        }
    }
}

private fun lerp(from: SlotPlace, to: SlotPlace, part: Float) =
    SlotPlace(lerp(from.x, to.x, part), lerp(from.width, to.width, part))

/**
 * Движение слотов: смена пропорций, обмен, раскрытие, перетаскивание полосы.
 * Поверхности меняют размер один раз, когда слоты [isSettled].
 */
@Stable
class SlotMotion(start: SlotPlaces) {

    private class Run(val from: SlotPlaces, val to: SlotPlaces, val progress: Animatable<Float, *>)

    private var run by mutableStateOf(Run(start, start, Animatable(1f)))
    private var dragged by mutableStateOf<SlotPlaces?>(null)

    val isDragging: Boolean get() = dragged != null

    val places: SlotPlaces
        get() = dragged ?: run.let { run ->
            val part = run.progress.value
            SlotPlaces(
                lerp(run.from.a, run.to.a, part),
                lerp(run.from.b, run.to.b, part),
                lerp(run.from.dividerX, run.to.dividerX, part),
            )
        }

    /** `false` уже в том кадре, в котором [goal] изменился: движение ещё не началось, но размер менять рано. */
    fun isSettled(goal: SlotPlaces): Boolean = dragged == null && run.to == goal && run.progress.value == 1f

    fun drag(places: SlotPlaces) {
        dragged = places
    }

    /** Отпустили полосу: слоты доезжают до ближайшей пропорции. */
    suspend fun release(goal: SlotPlaces) = move(goal)

    suspend fun follow(goal: SlotPlaces) {
        if (dragged == null && run.to != goal) move(goal)
    }

    private suspend fun move(goal: SlotPlaces) {
        val next = Run(places, goal, Animatable(0f))
        run = next
        dragged = null
        next.progress.animateTo(1f, tween(BetterMotion.SLOT_RESIZE, easing = BetterMotion.EasingIn))
    }
}
