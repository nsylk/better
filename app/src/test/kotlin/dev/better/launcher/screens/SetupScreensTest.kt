package dev.better.launcher.screens

import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.pip.SlotId
import dev.better.core.shell.ShellState
import dev.better.core.shell.ShellState.UnavailableReason
import dev.better.launcher.setup.SetupState
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class SetupScreensTest(private val theme: ThemeCode) {

    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, shell: ShellState? = null, step: SetupState.() -> SetupState = { this }) {
        assumeTrue(Screens.filter?.matches(name) == true)
        val fixture = ShellFixture(theme, settings = { it.copy(setupDone = false) }) { it.withCanvasApps().withoutHome() }
        shell?.let { fixture.backend.mock.shell!!.setState(it) }
        compose.shoot(name, theme, fixture) { model.setup.update { SetupState().onShell(backend.shell.state.value).step() } }
    }

    @Test
    fun debugOff() = shot("Setup-Adb", ShellState.Unavailable(UnavailableReason.PORT_CLOSED))

    @Test
    fun checkedAndOff() = shot("Setup-Adb-Off", ShellState.Unavailable(UnavailableReason.PORT_CLOSED)) { checked() }

    @Test
    fun confirmKey() = shot("Setup-Key", ShellState.NeedsAuthorization)

    @Test
    fun keyDenied() = shot("Setup-Key-Denied", ShellState.Unavailable(UnavailableReason.AUTHORIZATION_DENIED))

    @Test
    fun rights() = shot("Setup-Rights")

    @Test
    fun apps() = shot("Setup-Apps") { next() }

    @Test
    fun picker() = shot("Setup-Picker") { next().pick(SlotId.A) }

    @Test
    fun car() = shot("Setup-Car") { next().pickCar(true) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeCode.entries
    }
}
