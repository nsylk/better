package dev.better.launcher.slots

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.shell.ComponentRef
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SlotVeilTest {

    @get:Rule
    val compose = createComposeRule()

    private val app = "app.maps"

    @Test
    fun `app that never shows a frame is waited for only once`() {
        val limits = RedrawLimits()
        assertEquals(RedrawLimits.FULL_MS, limits.of(app))
        limits.onExpired(app)
        assertEquals(RedrawLimits.SHORT_MS, limits.of(app))
        assertEquals(RedrawLimits.FULL_MS, limits.of("app.music"))
        limits.onSeen(app)
        assertEquals(RedrawLimits.FULL_MS, limits.of(app))
    }

    @Test
    fun `tap lifts the veil only after the spinner appears`() {
        var revealed = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                SlotVeil(ComponentRef(app, "$app.Main"), null, isShown = true, isWaiting = true) { revealed++ }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        tap()
        assertEquals(0, revealed)
        compose.mainClock.advanceTimeBy(1_000)
        tap()
        assertEquals(1, revealed)
    }

    private fun tap() {
        compose.onRoot().performTouchInput { click(Offset(100f, 100f)) }
        compose.mainClock.advanceTimeBy(100)
    }
}
