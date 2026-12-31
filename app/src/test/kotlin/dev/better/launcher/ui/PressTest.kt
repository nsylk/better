package dev.better.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.press
import kotlin.math.abs
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Отклик на нажатие, когда касания приходят быстрее, чем главный поток их разбирает. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PressTest {

    /** Обычный диспетчер тестов запускает корутины мгновенно, на устройстве они ждут главный поток. */
    @get:Rule
    val compose = createComposeRule(effectContext = StandardTestDispatcher())

    private val interaction = MutableInteractionSource()
    private var isPressed = false
    private var clicks = 0

    /** Элемент в прокручиваемом списке внутри карусели, которая забирает сдвиг вбок. */
    private fun start() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            isPressed = interaction.collectIsPressedAsState().value
            Box(
                Modifier.size(200.dp).pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                            if (abs(change.position.x - down.position.x) > 12.dp.toPx()) change.consume()
                        } while (change.pressed)
                    }
                },
            ) {
                Box(Modifier.verticalScroll(rememberScrollState())) {
                    Box(Modifier.press(interaction, { clicks++ }).size(200.dp))
                }
            }
        }
        compose.mainClock.advanceTimeBy(100)
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) = compose.onRoot().performTouchInput(block)

    /** D37. Сдвиги разбираются одной пачкой: корутины между ними не работают. */
    @Test
    fun `element is not pressed after a pack of swipes`() {
        start()
        // Строка на касания отвечает: иначе проверка ниже ничего не значит.
        touch { down(Offset(150.dp.toPx(), 50.dp.toPx())) }
        compose.mainClock.advanceTimeBy(500)
        assertTrue(isPressed)
        touch { up() }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, clicks)

        for (count in 1..6) {
            touch {
                repeat(count) {
                    down(Offset(150.dp.toPx(), 50.dp.toPx()))
                    moveBy(Offset(-100.dp.toPx(), 0f), delayMillis = 0)
                    up()
                }
            }
            compose.mainClock.advanceTimeBy(1_000)
            assertFalse("после $count сдвигов", isPressed)
        }
        assertEquals(1, clicks)
    }
}
