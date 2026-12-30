package dev.better.launcher.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class ChargeAdviceFitTest {

    @get:Rule
    val compose = createComposeRule()

    private val monday = LocalDate.of(2027, 1, 4)

    private val days = listOf(ChargeDay.Today, ChargeDay.Tomorrow) +
        (0L..6L).map { ChargeDay.Weekday(monday.plusDays(it)) } +
        (1..12).map { ChargeDay.OnDate(LocalDate.of(2027, it, 28)) }

    private fun check(fontScale: Float) {
        var day by mutableStateOf<ChargeDay>(ChargeDay.Today)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1.5f, fontScale)) {
                BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                    // Боковая страница 384 dp без полей.
                    Box(Modifier.width(344.dp)) { AdviceCard(day, isLow = false) }
                }
            }
        }
        for (next in days) {
            day = next
            compose.waitForIdle()
            val layout = mutableListOf<TextLayoutResult>()
            compose.onNode(hasText("Зарядить", substring = true)).fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult].action!!(layout)
            val text = layout.single().layoutInput.text.text
            assertFalse("$text при шрифте $fontScale", layout.single().isLineEllipsized(0))
        }
    }

    @Test
    fun `every day fits on the card`() = check(fontScale = 1f)

    @Test
    fun `every day fits with a large system font`() = check(fontScale = 1.3f)
}
