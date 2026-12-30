package dev.better.launcher.widgets

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.better.core.data.media.MediaState
import dev.better.core.data.settings.SlotWidget
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.launcher.screens.ShellFixture
import dev.better.launcher.screens.ThemeCode
import dev.better.launcher.screens.advanceBoth
import dev.better.launcher.screens.showShell
import dev.better.launcher.screens.withCanvasApps
import dev.better.launcher.shell.SidePage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Слот виджетов у меню, 384 dp: от 100 до 484 dp по горизонтали и от 16 dp сверху. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w1280dp-h720dp-land-hdpi")
class WidgetGestureTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var shell: ShellFixture
    private val shown get() = shell.model.widgets.value!!.shown

    private fun start(shown: SlotWidget = SlotWidget.CHARGE, all: List<SlotWidget> = SlotWidget.entries, isPinned: Boolean = false) {
        shell = ShellFixture(ThemeCode.RD) { it.withCanvasApps() }
        shell.showWidgets(SlotId.B, shown, all, isPinned)
        compose.showShell(ThemeCode.RD, shell)
        settle()
    }

    private fun settle() = compose.advanceBoth(shell)

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        compose.onRoot().performTouchInput(gesture)
        settle()
    }

    private fun TouchInjectionScope.at(x: Int, y: Int) = Offset(x.dp.toPx(), y.dp.toPx())

    /** Палец идёт кадр за кадром, а перед отпусканием замирает: броска нет. */
    private fun drag(fromX: Int, fromY: Int, dx: Int, dy: Int, steps: Int = 10) {
        compose.onRoot().performTouchInput { down(at(fromX, fromY)) }
        repeat(steps) {
            compose.onRoot().performTouchInput { moveBy(Offset((dx.toFloat() / steps).dp.toPx(), (dy.toFloat() / steps).dp.toPx())) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().performTouchInput {
            advanceEventTime(300)
            moveBy(Offset.Zero)
            up()
        }
        settle()
    }

    private fun controls() = compose.onAllNodesWithContentDescription("Закрепить виджет")

    @After
    fun tearDown() = shell.close()

    @Test
    fun `sideways drag turns the carousel past the threshold only`() {
        start()
        drag(300, 400, dx = -60, dy = 0)
        assertEquals(SlotWidget.CHARGE, shown)
        drag(300, 400, dx = -100, dy = 0)
        assertEquals(SlotWidget.STATIONS, shown)
        drag(200, 400, dx = 100, dy = 0)
        assertEquals(SlotWidget.CHARGE, shown)
    }

    @Test
    fun `direction is decided by the longer axis however fast the finger is`() {
        start(SlotWidget.STATIONS)
        // Быстрый косой мах: порог пройден по обеим осям уже первым движением.
        drag(fromX = 420, fromY = 440, dx = -173, dy = -100, steps = 2)
        assertEquals(SlotWidget.WEATHER, shown)
        drag(fromX = 200, fromY = 440, dx = 173, dy = 100, steps = 2)
        assertEquals(SlotWidget.STATIONS, shown)
        drag(fromX = 420, fromY = 560, dx = -100, dy = -173, steps = 2)
        assertEquals(SlotWidget.STATIONS, shown)
    }

    @Test
    fun `scrolling finger that turns sideways still scrolls`() {
        start(SlotWidget.STATIONS)
        compose.onRoot().performTouchInput {
            down(at(300, 560))
            repeat(10) { moveBy(Offset(0f, -10.dp.toPx())) }
            repeat(10) { moveBy(Offset(-20.dp.toPx(), 0f)) }
            up()
        }
        settle()
        assertEquals(SlotWidget.STATIONS, shown)
    }

    @Test
    fun `short quick flick turns the carousel`() {
        start(SlotWidget.CHARGE)
        touch { swipe(at(300, 400), at(250, 400), durationMillis = 60) }
        assertEquals(SlotWidget.STATIONS, shown)
    }

    @Test
    fun `sideways drag along the track line seeks and does not turn the carousel`() {
        start(SlotWidget.MUSIC)
        val line = compose.onNodeWithContentDescription("Ход трека")
        line.performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-10.dp.toPx(), 0f)) }
            up()
        }
        settle()
        assertEquals(SlotWidget.MUSIC, shown)
        val media = shell.backend.media.state.value as MediaState.Active
        assertTrue("${media.progress}", media.progress!!.positionMs < 60_000)
    }

    @Test
    fun `sideways drag from the tabs does not turn the carousel`() {
        start(SlotWidget.VEHICLE)
        drag(fromX = 420, fromY = 120, dx = -200, dy = 0)
        assertEquals(SlotWidget.VEHICLE, shown)
        // Рядом с вкладками тот же сдвиг листает.
        drag(fromX = 420, fromY = 400, dx = -200, dy = 0)
        assertEquals(SlotWidget.MUSIC, shown)
    }

    @Test
    fun `carousel has no end`() {
        start(SlotWidget.VEHICLE)
        drag(300, 600, dx = -120, dy = 0)
        assertEquals(SlotWidget.MUSIC, shown)
        drag(200, 600, dx = 120, dy = 0)
        assertEquals(SlotWidget.VEHICLE, shown)
    }

    @Test
    fun `drag down over the list does not turn the carousel`() {
        start(SlotWidget.STATIONS)
        drag(300, 500, dx = -40, dy = -200)
        assertEquals(SlotWidget.STATIONS, shown)
        compose.onNodeWithText("Станции").assertIsDisplayed()
    }

    @Test
    fun `handle opens the controls by a pull and by a hold`() {
        start()
        drag(292, 40, dx = 0, dy = 30)
        controls().assertCountEquals(1)
        assertEquals(SlotWidget.CHARGE, shown)
        shell.model.navigate { hideControls() }
        settle()
        touch {
            down(at(292, 40))
            advanceEventTime(700)
            up()
        }
        controls().assertCountEquals(1)
    }

    @Test
    fun `tap on the screen margin above the slot opens the controls`() {
        start()
        touch { down(at(292, 8)); up() }
        controls().assertCountEquals(1)
    }

    @Test
    fun `tap and sideways drag from the handle belong to the widget`() {
        start()
        touch { down(at(292, 40)); up() }
        controls().assertCountEquals(0)
        drag(320, 40, dx = -120, dy = 0)
        controls().assertCountEquals(0)
        assertEquals(SlotWidget.STATIONS, shown)
    }

    @Test
    fun `dots open the next widget`() {
        start()
        compose.onNodeWithContentDescription("Виджет 2 из 5, следующий").performClick()
        settle()
        assertEquals(SlotWidget.STATIONS, shown)
        compose.onNodeWithContentDescription("Виджет 3 из 5, следующий").assertIsDisplayed()
    }

    @Test
    fun `pinned widget does not move and has no dots`() {
        start(isPinned = true)
        drag(300, 400, dx = -150, dy = 0)
        assertEquals(SlotWidget.CHARGE, shown)
        compose.onAllNodesWithContentDescription("Виджет 2 из 5, следующий").assertCountEquals(0)
    }

    @Test
    fun `menu button turns the carousel to its section and back`() {
        start(SlotWidget.CHARGE)
        compose.onNodeWithContentDescription("Станции").performClick()
        settle()
        assertEquals(SlotWidget.STATIONS, shown)
        assertNull(shell.model.navigation.value.page)
        compose.onNodeWithContentDescription("Станции").performClick()
        settle()
        assertEquals(SlotWidget.CHARGE, shown)
    }

    @Test
    fun `menu button opens the page when the section is not in the slot`() {
        start(SlotWidget.CHARGE, listOf(SlotWidget.CHARGE, SlotWidget.WEATHER))
        compose.onNodeWithContentDescription("Станции").performClick()
        settle()
        assertEquals(SidePage.STATIONS, shell.model.navigation.value.page)
        // Раздел из набора убирает страницу, которая лежала поверх.
        shell.model.openPage(SidePage.CHARGE)
        settle()
        assertNull(shell.model.navigation.value.page)
        assertEquals(SlotWidget.CHARGE, shown)
    }

    @Test
    fun `page opens as usual while the other slot takes the whole area`() {
        start(SlotWidget.CHARGE)
        shell.backend.slots.expand(SlotId.A)
        settle()
        shell.model.openPage(SidePage.CHARGE)
        assertEquals(SidePage.CHARGE, shell.model.navigation.value.page)
    }

    @Test
    fun `widget survives ratio and side changes`() {
        start(SlotWidget.WEATHER)
        shell.backend.slots.setRatio(SlotRatio.TWO_ONE)
        settle()
        shell.backend.slots.swapSides()
        settle()
        assertEquals(SlotWidget.WEATHER, shown)
        compose.onNodeWithText("Погода").assertIsDisplayed()
    }

    @Test
    fun `pin button keeps the shown widget`() {
        start(SlotWidget.WEATHER)
        shell.model.navigate { showControls(SlotId.B) }
        settle()
        compose.onNodeWithContentDescription("Закрепить виджет").performClick()
        settle()
        assertEquals(true, shell.model.widgets.value!!.isPinned)
        assertEquals(SlotWidget.WEATHER, shown)
    }

    @Test
    fun `menu button wins over the finger on the carousel`() {
        start(SlotWidget.MUSIC)
        compose.onRoot().performTouchInput { down(at(300, 400)) }
        repeat(8) {
            compose.onRoot().performTouchInput { moveBy(Offset(-20.dp.toPx(), 0f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        shell.model.openPage(SidePage.WEATHER)
        settle()
        // Палец ещё на экране: его движение уже ничего не листает.
        compose.onRoot().performTouchInput { moveBy(Offset(-40.dp.toPx(), 0f)) }
        compose.onRoot().performTouchInput { up() }
        settle()
        assertEquals(SlotWidget.WEATHER, shown)
        compose.onNodeWithText("Погода").assertIsDisplayed()
    }

    @Test
    fun `menu button wins over a carousel that is still turning`() {
        start(SlotWidget.MUSIC)
        compose.onRoot().performTouchInput { down(at(300, 400)) }
        repeat(8) {
            compose.onRoot().performTouchInput { moveBy(Offset(-20.dp.toPx(), 0f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(48)
        shell.model.openPage(SidePage.WEATHER)
        settle()
        assertEquals(SlotWidget.WEATHER, shown)
        compose.onNodeWithText("Погода").assertIsDisplayed()
    }
}
