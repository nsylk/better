package dev.better.launcher.slots

import kotlin.math.abs

/**
 * Что означает касание ручки слота. Под ней у приложения бывают вкладки и поиск, поэтому касание
 * держится у лаунчера, пока не станет ясно, кому оно: приложение не должно получить половину жеста.
 *
 * Координаты в dp от левого верхнего угла зоны: сверху [MARGIN] поля экрана, ниже часть внутри слота.
 */
class HandleGesture(private val startX: Float, private val startY: Float, private val overApp: Boolean) {

    enum class Verdict { WAIT, CONTROLS, APP, NOTHING }

    /** Начато в слоте над работающим приложением. Поле экрана приложению не принадлежит. */
    private val belongsToApp = overApp && startY >= MARGIN

    fun onMove(x: Float, y: Float): Verdict {
        val dx = x - startX
        val dy = y - startY
        return when {
            dy >= PULL && dy >= abs(dx) -> Verdict.CONTROLS
            abs(dx) >= SLOP || dy <= -SLOP -> if (belongsToApp) Verdict.APP else Verdict.NOTHING
            else -> Verdict.WAIT
        }
    }

    fun onHold(): Verdict = Verdict.CONTROLS

    fun onUp(): Verdict = if (belongsToApp) Verdict.APP else Verdict.CONTROLS

    companion object {
        const val WIDTH = 120
        const val HEIGHT = 56
        const val MARGIN = 16
        const val HOLD_MS = 500L
        private const val PULL = 12f

        /** Столько палец сдвигается и при обычном тапе. */
        private const val SLOP = 8f
    }
}
