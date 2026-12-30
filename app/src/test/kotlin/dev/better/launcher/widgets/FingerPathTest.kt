package dev.better.launcher.widgets

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** Куда листает отпущенный палец. Точки пути: сдвиг в dp и время в мс. */
class FingerPathTest {

    private fun turn(vararg points: Pair<Int, Int>): Int {
        val path = FingerPath(startedAt = 1_000)
        points.forEach { (dp, ms) -> path.moveTo(dp.toFloat(), 1_000L + ms) }
        return path.turn
    }

    @Test
    fun `slow finger turns from 64 dp`() {
        assertEquals(0, turn(-63 to 900))
        assertEquals(1, turn(-64 to 900))
        assertEquals(-1, turn(64 to 900))
    }

    @Test
    fun `short flick turns, short drag with a stop does not`() {
        assertEquals(1, turn(-20 to 20, -45 to 60, -50 to 80))
        assertEquals(0, turn(-20 to 20, -45 to 60, -50 to 80, -50 to 400))
    }

    @Test
    fun `finger thrown back cancels, finger moved back slowly does not`() {
        assertEquals(0, turn(-100 to 200, -200 to 400, -150 to 460))
        assertEquals(1, turn(-100 to 200, -200 to 400, -150 to 900))
        // Дрогнул при отпускании.
        assertEquals(1, turn(-200 to 400, -195 to 404))
    }

    @Test
    fun `finger that came back over the start turns the other way`() {
        assertEquals(-1, turn(-80 to 200, 0 to 400, 90 to 700))
    }

    /** Ровный сдвиг на 200 dp листает всегда, как бы неровно ни приходили события. */
    @Test
    fun `delayed and packed events never cancel a long swipe`() {
        val random = Random(1)
        repeat(5_000) {
            val count = random.nextInt(15, 40)
            var time = 0
            val points = (1..count).map { step ->
                // Задержка сдвигает одно событие вплотную к следующим.
                time = maxOf(time, step * 12 + if (random.nextInt(4) == 0) random.nextInt(10, 60) else 0)
                -200 * step / count to time
            }
            assertEquals("$points", 1, turn(*points.toTypedArray()))
        }
    }
}
