package dev.better.launcher.shell

import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.better.core.data.BackendServices
import dev.better.core.data.settings.SlotWidget
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.launcher.screens.ShellFixture
import dev.better.launcher.screens.ThemeCode
import dev.better.launcher.screens.advanceBoth
import dev.better.launcher.screens.showShell
import dev.better.launcher.screens.withCanvasApps
import dev.better.launcher.screens.withSlot
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Появление экрана по частям, раздел 5.12 UI-спеки. Малый слот с виджетами, большой с приложением. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w1280dp-h720dp-land-hdpi")
class ColdStartTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var shell: ShellFixture

    /** Медленный главный поток: каждый кадр занимает секунду, и частей в порции не прибавляется. */
    private fun startSlowly(shown: SlotWidget? = SlotWidget.WEATHER, adjust: (BackendServices) -> BackendServices = { it }) {
        shell = ShellFixture(ThemeCode.RD) { adjust(it.withCanvasApps()) }
        if (shown != null) shell.showWidgets(SlotId.B, shown, SlotWidget.entries, isPinned = false)
        var time = 0L
        compose.showShell(ThemeCode.RD, shell, buildClock = { time.also { time += 1_000_000_000L } })
    }

    private fun frame() = compose.mainClock.advanceTimeByFrame()

    /** Собранное заранее в дереве уже есть, но на экране ещё не стоит. */
    private fun SemanticsNodeInteractionCollection.isOnScreen() = fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
    private fun isShown(text: String) = compose.onAllNodesWithText(text).isOnScreen()
    private fun isNamed(name: String) = compose.onAllNodesWithContentDescription(name).isOnScreen()

    @After
    fun tearDown() = shell.close()

    @Test
    fun `first frame has the clock and empty places only`() {
        startSlowly()
        compose.onNodeWithText("09:41").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Настройки").assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Заряд").assertCountEquals(0)
        compose.onAllNodesWithText("Погода").assertCountEquals(0)
    }

    @Test
    fun `menu comes first, then the large slot, then the small one`() {
        startSlowly()
        val cameAt = mutableMapOf<String, Int>()
        repeat(80) { number ->
            frame()
            if (isNamed("Настройки")) cameAt.putIfAbsent("меню", number)
            if (isNamed("Показать контролы")) cameAt.putIfAbsent("слот", number)
            if (isShown("Погода")) cameAt.putIfAbsent("виджет", number)
        }
        assertEquals(listOf("меню", "слот", "виджет"), cameAt.entries.sortedBy { it.value }.map { it.key })
    }

    @Test
    fun `widget appears whole, not piece by piece`() {
        startSlowly()
        fun texts() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced }
            .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }.toSet()
        var before = emptySet<String>()
        generateSequence(1) { it + 1 }.first { if (!isShown("Погода")) before = texts(); frame(); isShown("Погода") || it > 100 }
        val came = texts() - before
        repeat(80) { frame() }
        assertTrue("$came", came.size > 5)
        assertEquals(emptySet<String>(), texts() - before - came)
    }

    /** Без поверхности приложение не запускается: ждать своего слота ему незачем. */
    @Test
    fun `app gets its surface together with the menu`() {
        startSlowly { it.withSlot(SlotId.A) { app -> SlotState.Starting(app) } }
        fun hasSurface() = WindowInspector.getGlobalWindowViews().any { it.has<SurfaceView>() }
        generateSequence(1) { it + 1 }.first { frame(); isNamed("Настройки") || it > 100 }
        assertTrue("поверхности нет", hasSurface())
        assertEquals("слот ещё не собран", false, isNamed("Показать контролы"))
    }

    private inline fun <reified T : View> View.has(): Boolean = has(T::class.java)
    private fun View.has(type: Class<*>): Boolean =
        type.isInstance(this) || this is ViewGroup && (0 until childCount).any { getChildAt(it).has(type) }

    @Test
    fun `menu appears at once, not button by button`() {
        startSlowly()
        val names = listOf("Заряд", "Машина", "Приложения", "Настройки")
        repeat(80) {
            frame()
            val shown = names.filter(::isNamed)
            assertTrue("кадр $it, видно: $shown", shown.isEmpty() || shown == names)
        }
        assertEquals(names.size, names.count(::isNamed))
    }

    @Test
    fun `nothing moves while the screen is being built`() {
        startSlowly()
        val first = compose.onNodeWithText("09:41").getUnclippedBoundsInRoot()
        repeat(80) { frame() }
        assertEquals(first, compose.onNodeWithText("09:41").getUnclippedBoundsInRoot())
        val button = compose.onNodeWithContentDescription("Настройки").getUnclippedBoundsInRoot()
        compose.advanceBoth(shell)
        assertEquals(button, compose.onNodeWithContentDescription("Настройки").getUnclippedBoundsInRoot())
    }

    @Test
    fun `button that is not visible yet does not catch the touch`() {
        startSlowly()
        val place = Offset(52f, 612f)
        fun tap() = compose.onRoot().performTouchInput {
            down(Offset(place.x.dp.toPx(), place.y.dp.toPx()))
            up()
        }
        tap()
        assertNull(shell.model.navigation.value.panel)
        compose.advanceBoth(shell)
        tap()
        compose.advanceBoth(shell)
        assertTrue(shell.model.navigation.value.panel is Panel.Settings)
    }

    @Test
    fun `slot that returns from under the expanded one is not built again`() {
        startSlowly()
        compose.advanceBoth(shell)
        repeat(80) { frame() }
        shell.backend.slots.expand(SlotId.A)
        compose.advanceBoth(shell)
        assertEquals(false, isShown("Погода"))
        shell.backend.slots.collapse()
        shell.advance(Duration.ofMillis(50))
        repeat(3) { frame() }
        assertEquals(true, isShown("Погода"))
    }

    @Test
    fun `slot with an app returns at once, without an empty frame`() {
        startSlowly(shown = null)
        compose.advanceBoth(shell)
        repeat(80) { frame() }
        assertTrue(isNamed("2ГИС"))
        shell.backend.slots.expand(SlotId.B)
        compose.advanceBoth(shell)
        assertEquals(false, isNamed("2ГИС"))
        shell.backend.slots.collapse()
        shell.advance(Duration.ofMillis(50))
        frame()
        assertTrue(isNamed("2ГИС"))
    }

    @Test
    fun `quick machine shows everything in a few frames`() {
        shell = ShellFixture(ThemeCode.RD) { it.withCanvasApps() }
        shell.showWidgets(SlotId.B, SlotWidget.WEATHER, SlotWidget.entries, isPinned = false)
        compose.showShell(ThemeCode.RD, shell)
        val frames = generateSequence(1) { it + 1 }.first { frame(); isShown("Погода") || it > 100 }
        // Каркас, меню, большой слот и четыре кадра виджета.
        assertTrue("кадров: $frames", frames <= 7)
    }
}
