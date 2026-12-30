package dev.better.launcher.widgets

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.SlotWidget
import dev.better.core.design.component.Text
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.pip.SlotId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Состояние доходит до карусели позже, чем палец начинает следующий сдвиг: так бывает на занятом процессоре. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w1280dp-h720dp-land-hdpi")
class CarouselRaceTest {

    @get:Rule
    val compose = createComposeRule()

    private var widgets by mutableStateOf(SlotWidgets(SlotId.B, SlotWidget.entries, SlotWidget.MUSIC, isPinned = false))
    private val reported = mutableListOf<SlotWidget>()

    private val actions = object : WidgetActions {
        override fun onShown(widget: SlotWidget) { reported += widget }
        override fun turnTo(widget: SlotWidget) = Unit
        override fun openControls() = Unit
        override fun onTouched() = Unit
    }

    private fun start() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                WidgetSlot(widgets, actions, gap = { 16.dp }, Modifier.size(384.dp, 632.dp)) { widget, _ -> Text("виджет $widget") }
            }
        }
        compose.mainClock.advanceTimeBy(500)
    }

    /** @param dx влево — к следующему */
    private fun swipe(dx: Int) {
        swipeWithoutWaiting(dx)
        compose.mainClock.advanceTimeBy(500)
    }

    private fun swipeWithoutWaiting(dx: Int) = compose.onRoot().performTouchInput {
        down(Offset(192.dp.toPx(), 300.dp.toPx()))
        repeat(10) { moveBy(Offset((dx / 10).dp.toPx(), 0f)) }
        up()
    }

    private fun arrives(widget: SlotWidget) {
        widgets = widgets.copy(shown = widget)
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(500)
    }

    @Test
    fun `late answer to the first swipe does not take the second one back`() {
        start()
        swipe(-150)
        swipe(-150)
        assertEquals(listOf(SlotWidget.CHARGE, SlotWidget.STATIONS), reported)
        arrives(SlotWidget.CHARGE)
        compose.onNodeWithText("виджет STATIONS").assertIsDisplayed()
        arrives(SlotWidget.STATIONS)
        compose.onNodeWithText("виджет STATIONS").assertIsDisplayed()
        assertEquals(listOf(SlotWidget.CHARGE, SlotWidget.STATIONS), reported)
    }

    @Test
    fun `command wins even if it names the widget that was left just now`() {
        start()
        swipe(-150)
        widgets = widgets.copy(shown = SlotWidget.MUSIC, turn = 1)
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("виджет MUSIC").assertIsDisplayed()
        // Дальше палец снова листает и сообщает.
        swipe(-150)
        assertEquals(listOf(SlotWidget.CHARGE, SlotWidget.CHARGE), reported)
    }

    /** Процессор занят, и взмахи обрабатываются подряд, прежде чем карусель тронется. */
    @Test
    fun `every swipe counts even if the carousel has not started to move`() {
        start()
        compose.onRoot().performTouchInput {
            repeat(3) {
                down(Offset(192.dp.toPx(), 300.dp.toPx()))
                repeat(10) { moveBy(Offset(-15.dp.toPx(), 0f)) }
                up()
                advanceEventTime(200)
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("виджет WEATHER").assertIsDisplayed()
        assertEquals(listOf(SlotWidget.WEATHER), reported)
        // И назад: два взмаха поверх ещё едущей карусели.
        swipeWithoutWaiting(150)
        compose.mainClock.advanceTimeBy(80)
        swipeWithoutWaiting(150)
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("виджет CHARGE").assertIsDisplayed()
    }

    @Test
    fun `swipe there and back is reported even before the first answer`() {
        start()
        swipe(-150)
        swipe(150)
        assertEquals(listOf(SlotWidget.CHARGE, SlotWidget.MUSIC), reported)
    }
}
