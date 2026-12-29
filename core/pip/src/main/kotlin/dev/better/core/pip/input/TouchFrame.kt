package dev.better.core.pip.input

import android.view.MotionEvent
import dev.better.core.pip.display.PixelSize
import dev.better.core.pip.display.SlotGeometry

internal data class TouchPointer(val id: Int, val x: Float, val y: Float)

/** Касание в координатах дисплея слота, готовое к отправке помощнику. */
internal data class TouchFrame(
    val displayId: Int,
    /** `MotionEvent.getActionMasked()`. */
    val action: Int,
    val actionIndex: Int,
    val pointers: List<TouchPointer>,
) {
    val isMove: Boolean get() = action == MotionEvent.ACTION_MOVE

    /** Два движения можно заменить последним, если на экране те же пальцы. */
    fun canReplace(previous: TouchFrame): Boolean =
        isMove && previous.isMove && previous.displayId == displayId &&
            previous.pointers.size == pointers.size &&
            pointers.indices.all { previous.pointers[it].id == pointers[it].id }

    companion object {
        const val MAX_POINTERS = 10

        private val SUPPORTED = setOf(
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_MOVE,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_POINTER_UP,
        )

        /** `null` для событий, которые приложению не передаются: наведение, больше десяти пальцев. */
        fun from(event: MotionEvent, displayId: Int, view: PixelSize, display: PixelSize): TouchFrame? {
            if (event.actionMasked !in SUPPORTED || event.pointerCount !in 1..MAX_POINTERS) return null
            return TouchFrame(
                displayId = displayId,
                action = event.actionMasked,
                actionIndex = event.actionIndex,
                pointers = List(event.pointerCount) { index ->
                    TouchPointer(
                        id = event.getPointerId(index),
                        x = SlotGeometry.toDisplay(event.getX(index), view.width, display.width),
                        y = SlotGeometry.toDisplay(event.getY(index), view.height, display.height),
                    )
                },
            )
        }
    }
}

/**
 * Очередь касаний между главным потоком и отправкой. Если отправка отстаёт, промежуточные движения
 * заменяются последним: приложение видит текущее место пальца, а не догоняет старые.
 * Нажатия и отпускания не теряются никогда.
 */
internal class TouchQueue {
    private val frames = ArrayDeque<TouchFrame>()
    private val lock = Object()
    private var closed = false

    fun offer(frame: TouchFrame) = synchronized(lock) {
        if (closed) return@synchronized
        val last = frames.lastOrNull()
        if (last != null && frame.canReplace(last)) frames[frames.lastIndex] = frame else frames.addLast(frame)
        lock.notifyAll()
    }

    /** Ждёт следующее касание. `null` после [close]. */
    fun take(): TouchFrame? = synchronized(lock) {
        while (frames.isEmpty() && !closed) lock.wait()
        frames.removeFirstOrNull()
    }

    fun close() = synchronized(lock) {
        closed = true
        frames.clear()
        lock.notifyAll()
    }
}
