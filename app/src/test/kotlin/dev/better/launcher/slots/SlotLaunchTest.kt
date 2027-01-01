package dev.better.launcher.slots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.pip.SlotDisplay
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import dev.better.launcher.ui.AppCatalog
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.LocalAppCatalog
import dev.better.launcher.ui.rememberAssembly
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/** Приложение открыто в слоте, но ещё ничего не нарисовало. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w800dp-h720dp-land-hdpi")
class SlotLaunchTest {

    @get:Rule
    val compose = createComposeRule()

    private val app = ComponentRef("app.maps", "app.maps.Main")
    private var state by mutableStateOf<SlotState>(SlotState.Starting(app))
    private val name = "2ГИС"
    private val catalog = AppCatalog(listOf(InstalledApp(app, name, AppCategory.MAPS, versionCode = 1)))
    private var reveals = 0
    private val noActions = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SlotActions::class.java)) { self, method, args ->
        when (method.name) {
            "equals" -> self === args[0]
            "hashCode" -> 0
            else -> null
        }
    } as SlotActions

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                CompositionLocalProvider(LocalAppCatalog provides catalog) {
                    SlotFrame(
                        slot = SlotId.A,
                        state = state,
                        isWide = true,
                        picture = null,
                        isResizing = false,
                        isRedrawing = true,
                        onReveal = { reveals++ },
                        actions = noActions,
                        assembly = rememberAssembly { BuildStep.LARGE_SLOT },
                    ) {}
                }
            }
        }
        state = SlotState.Running(app, SlotDisplay(2, 1152, 948, 240))
        compose.mainClock.advanceTimeBy(60_000)
    }

    @Test
    fun `slot shows the start for as long as the app draws nothing`() {
        compose.onNodeWithText(name).assertIsDisplayed()
    }

    @Test
    fun `tap opens the slot`() {
        compose.onRoot().performTouchInput { click(Offset(100f, 300f)) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, reveals)
    }

    /** Без предела ожидания вечная дуга была бы тупиком. */
    @Test
    fun `app that closed meanwhile is reported at once`() {
        state = SlotState.Lost(app, SlotFailure.TASK_GONE)
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("$name закрылся").assertIsDisplayed()
        compose.onAllNodesWithText(name).assertCountEquals(0)
    }
}
