package dev.better.launcher.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.vehicle.car.CarField
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w1280dp-h720dp-land-hdpi")
class CarCardTest {

    @get:Rule
    val compose = createComposeRule()

    private object Inert : CarActions {
        override fun pick() = Unit
        override fun edit(field: CarField, shown: Float) = Unit
        override fun reset(field: CarField) = Unit
    }

    private fun show(car: CarSettings) = compose.setContent {
        BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) { CarCard(car, PressureUnit.BAR, canType = true, Inert) }
    }

    private val values get() = compose.onAllNodes(hasContentDescription("изменить", substring = true))

    @Test
    fun `car that is not chosen has no specs`() {
        show(CarSettings(trimId = null))
        compose.onNodeWithText("Выберите автомобиль").assertExists()
        values.assertCountEquals(0)
    }

    @Test
    fun `chosen car shows every spec`() {
        show(CarSettings())
        compose.onNodeWithText("BYD Song Plus").assertExists()
        values.assertCountEquals(CarField.entries.size)
    }
}
