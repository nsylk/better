package dev.better.launcher.widgets

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Карусель на занятом процессоре: состояние приходит поздно, взмахи идут пачкой, лишней сборки нет. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w1280dp-h720dp-land-hdpi")
class CarouselTest {

    @get:Rule
    val compose = createComposeRule()

    private var widgets by mutableStateOf(SlotWidgets(SlotId.B, SlotWidget.entries, SlotWidget.MUSIC, isPinned = false))
    private val reported = mutableListOf<SlotWidget>()

    /** Сколько раз виджет собран с нуля. */
    private val built = mutableListOf<SlotWidget>()
    private val seen = mutableSetOf<SlotWidget>()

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
                WidgetSlot(widgets, actions, gap = { 16.dp }, Modifier.size(384.dp, 632.dp)) { widget, isVisible, _ ->
                    LaunchedEffect(Unit) { built += widget }
                    if (isVisible) SideEffect { seen += widget }
                    Text("виджет $widget")
                }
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

    @Test
    fun `widget is built once however many times it comes back`() {
        start()
        repeat(10) { swipe(-150) }
        assertEquals(SlotWidget.entries, built)
        assertEquals(10, reported.size)
        compose.onNodeWithText("виджет MUSIC").assertIsDisplayed()
        // Остальные живы, но не на экране: ни пальцу, ни чтецу экрана их нет.
        compose.onAllNodesWithText("виджет", substring = true).assertCountEquals(1)
    }

    @Test
    fun `other widgets are built one by one while nobody touches the carousel`() {
        start()
        assertEquals(listOf(SlotWidget.MUSIC), built)
        // При запуске невидимое ждёт: процессор нужен тому, что на экране.
        compose.mainClock.advanceTimeBy(14_000)
        assertEquals(1, built.size)
        compose.mainClock.advanceTimeBy(1_300)
        assertEquals(2, built.size)
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(SlotWidget.entries.toSet(), built.toSet())
        assertEquals(5, built.size)
        assertEquals("показывался только первый", setOf(SlotWidget.MUSIC), seen)
    }

    /** Пачка взмахов обработана между двумя кадрами: виджеты, через которые карусель пролетела бы, не собираются. */
    @Test
    fun `widgets between are not built for a pack of swipes`() {
        val carousel = CarouselState(SlotWidget.entries, SlotWidget.MUSIC) { reported += it }
        lateinit var scope: CoroutineScope
        compose.mainClock.autoAdvance = false
        compose.setContent {
            scope = rememberCoroutineScope()
            seen += SlotWidget.entries.filter(carousel::isAlive)
        }
        compose.runOnUiThread {
            repeat(3) {
                carousel.startDrag(scope, step = 100f).apply {
                    moveBy(-10f)
                    release(turn = 1)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(SlotWidget.WEATHER), reported)
        assertFalse("$seen", SlotWidget.STATIONS in seen)
    }
}
