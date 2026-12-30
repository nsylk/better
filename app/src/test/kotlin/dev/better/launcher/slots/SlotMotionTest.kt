package dev.better.launcher.slots

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotRatio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SlotMotionTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var scope: CoroutineScope

    private fun places(ratio: SlotRatio, expanded: SlotId? = null) =
        SlotPlaces.of(SlotGeometry.of(SlotLayout(ratio, first = SlotId.B), false, AREA, 12f), expanded, AREA)

    private fun start() {
        compose.mainClock.autoAdvance = false
        compose.setContent { scope = rememberCoroutineScope() }
    }

    @Test
    fun `new goal is unsettled at once and settles only at its place`() {
        start()
        val from = places(SlotRatio.ONE_TWO)
        val goal = places(SlotRatio.ONE_ONE)
        val motion = SlotMotion(from)
        assertTrue(motion.isSettled(from))
        // Движение ещё не началось, но размер поверхности менять уже рано.
        assertFalse(motion.isSettled(goal))

        scope.launch { motion.follow(goal) }
        compose.mainClock.advanceTimeBy(120)
        assertFalse(motion.isSettled(goal))
        assertTrue(motion.places[SlotId.B].width in from[SlotId.B].width..goal[SlotId.B].width)
        compose.mainClock.advanceTimeBy(400)
        assertTrue(motion.isSettled(goal))
        assertEquals(goal, motion.places)
    }

    @Test
    fun `finger wins over the settings until it is released`() {
        start()
        val motion = SlotMotion(places(SlotRatio.ONE_TWO))
        val underFinger = places(SlotRatio.TWO_ONE)
        motion.drag(underFinger)
        scope.launch { motion.follow(places(SlotRatio.ONE_ONE)) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(underFinger, motion.places)

        val goal = places(SlotRatio.ONE_ONE)
        scope.launch { motion.release(goal) }
        compose.mainClock.advanceTimeBy(500)
        assertFalse(motion.isDragging)
        assertTrue(motion.isSettled(goal))
    }

    @Test
    fun `expanded slot covers the area while its neighbour stays in place`() {
        val normal = places(SlotRatio.ONE_TWO)
        val expanded = places(SlotRatio.ONE_TWO, expanded = SlotId.A)
        assertEquals(SlotPlace(0f, AREA), expanded[SlotId.A])
        assertEquals(normal[SlotId.B], expanded[SlotId.B])
    }

    private companion object {
        const val AREA = 1164f
    }
}
