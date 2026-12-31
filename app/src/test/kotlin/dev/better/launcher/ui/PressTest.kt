package dev.better.launcher.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.design.component.pressedAsState
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PressTest {

    /** Обычный диспетчер тестов доставляет события мгновенно, на устройстве они ждут главный поток. */
    @get:Rule
    val compose = createComposeRule(effectContext = StandardTestDispatcher())

    /** Пачка взмахов на занятом процессоре: нажатий и отмен больше, чем помещается в очередь событий. */
    @Test
    fun `element does not stay pressed after a pack of cancelled touches`() {
        val interaction = MutableInteractionSource()
        var isPressed = false
        compose.mainClock.autoAdvance = false
        compose.setContent { isPressed = interaction.pressedAsState().value }
        compose.mainClock.advanceTimeBy(100)

        val first = PressInteraction.Press(Offset.Zero)
        compose.runOnUiThread { interaction.tryEmit(first) }
        compose.mainClock.advanceTimeBy(100)
        assertTrue(isPressed)

        compose.runOnUiThread {
            interaction.tryEmit(PressInteraction.Cancel(first))
            repeat(9) {
                val press = PressInteraction.Press(Offset.Zero)
                interaction.tryEmit(press)
                interaction.tryEmit(PressInteraction.Cancel(press))
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertFalse(isPressed)
    }
}
