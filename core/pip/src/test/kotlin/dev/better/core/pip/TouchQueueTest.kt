package dev.better.core.pip

import android.view.MotionEvent
import dev.better.core.pip.input.TouchFrame
import dev.better.core.pip.input.TouchPointer
import dev.better.core.pip.input.TouchQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.concurrent.thread

class TouchQueueTest {

    private fun frame(action: Int, x: Float, displayId: Int = 2, ids: List<Int> = listOf(0)) =
        TouchFrame(displayId, action, 0, ids.map { TouchPointer(it, x, x) })

    private fun TouchQueue.drain(count: Int) = List(count) { take() }

    @Test
    fun `moves are merged but taps are kept`() {
        val queue = TouchQueue()
        val down = frame(MotionEvent.ACTION_DOWN, 1f)
        val lastMove = frame(MotionEvent.ACTION_MOVE, 9f)
        val up = frame(MotionEvent.ACTION_UP, 9f)
        queue.offer(down)
        (2..8).forEach { queue.offer(frame(MotionEvent.ACTION_MOVE, it.toFloat())) }
        queue.offer(lastMove)
        queue.offer(up)
        assertEquals(listOf(down, lastMove, up), queue.drain(3))
    }

    @Test
    fun `moves of different slots and finger sets are not mixed`() {
        val queue = TouchQueue()
        val frames = listOf(
            frame(MotionEvent.ACTION_MOVE, 1f, displayId = 2),
            frame(MotionEvent.ACTION_MOVE, 2f, displayId = 3),
            frame(MotionEvent.ACTION_MOVE, 3f, displayId = 3, ids = listOf(0, 1)),
            frame(MotionEvent.ACTION_MOVE, 4f, displayId = 3, ids = listOf(0, 2)),
        )
        frames.forEach(queue::offer)
        assertEquals(frames, queue.drain(4))
    }

    @Test
    fun `closing releases the sender`() {
        val queue = TouchQueue()
        var result: TouchFrame? = frame(MotionEvent.ACTION_UP, 0f)
        val sender = thread { result = queue.take() }
        Thread.sleep(50)
        queue.close()
        sender.join(1_000)
        assertNull(result)
        queue.offer(frame(MotionEvent.ACTION_DOWN, 1f))
        assertNull(queue.take())
    }
}
