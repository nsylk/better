package dev.better.launcher.slots

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HandleTouchesTest {

    private val passed = mutableListOf<String>()
    private var opened = 0

    private fun HandleTouches.prepared() = apply {
        origin = Offset(200f, -16f)
        app = { passed += "${MotionEvent.actionToString(it.action)} ${it.x.toInt()},${it.y.toInt()}" }
        onOpen = { opened++ }
    }

    private fun HandleTouches.send(action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(0, 0, action, x, y, 0)
        onEvent(event)
        event.recycle()
    }

    @Test
    fun `app gets the whole tap at the same place of the slot`() = runTest {
        val touches = HandleTouches(backgroundScope, density = 1f).prepared()
        touches.send(MotionEvent.ACTION_DOWN, 60f, 40f)
        assertEquals(emptyList<String>(), passed)
        touches.send(MotionEvent.ACTION_UP, 61f, 40f)
        assertEquals(listOf("ACTION_DOWN 260,24", "ACTION_UP 261,24"), passed)
        assertEquals(0, opened)
    }

    @Test
    fun `swipe reaches the app from its first point and goes on`() = runTest {
        val touches = HandleTouches(backgroundScope, density = 1f).prepared()
        touches.send(MotionEvent.ACTION_DOWN, 60f, 40f)
        touches.send(MotionEvent.ACTION_MOVE, 64f, 40f)
        touches.send(MotionEvent.ACTION_MOVE, 80f, 40f)
        touches.send(MotionEvent.ACTION_MOVE, 300f, 90f)
        touches.send(MotionEvent.ACTION_UP, 300f, 90f)
        assertEquals(
            listOf("ACTION_DOWN 260,24", "ACTION_MOVE 264,24", "ACTION_MOVE 280,24", "ACTION_MOVE 500,74", "ACTION_UP 500,74"),
            passed,
        )
    }

    @Test
    fun `hold opens the controls and the app gets nothing`() = runTest {
        val touches = HandleTouches(backgroundScope, density = 1f).prepared()
        touches.send(MotionEvent.ACTION_DOWN, 60f, 40f)
        advanceTimeBy(501)
        assertEquals(1, opened)
        touches.send(MotionEvent.ACTION_MOVE, 90f, 40f)
        touches.send(MotionEvent.ACTION_UP, 90f, 40f)
        assertEquals(1, opened)
        assertEquals(emptyList<String>(), passed)
    }

    @Test
    fun `next touch starts afresh`() = runTest {
        val touches = HandleTouches(backgroundScope, density = 1f).prepared()
        touches.send(MotionEvent.ACTION_DOWN, 60f, 8f)
        touches.send(MotionEvent.ACTION_UP, 60f, 8f)
        assertEquals(1, opened)
        touches.send(MotionEvent.ACTION_DOWN, 60f, 40f)
        touches.send(MotionEvent.ACTION_CANCEL, 60f, 40f)
        touches.send(MotionEvent.ACTION_DOWN, 60f, 40f)
        touches.send(MotionEvent.ACTION_UP, 60f, 40f)
        assertEquals(2, passed.size)
    }
}
