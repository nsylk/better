package dev.better.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.Text
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class TextScaleTest {

    @get:Rule
    val compose = createComposeRule()

    private val short = "Слоты"
    private val long = "Машина и данные"

    private fun show(fontScale: Float, widthDp: Int) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(1.5f, fontScale)) {
            BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                SameTextScale {
                    Column(Modifier.width(widthDp.dp)) {
                        Text(short)
                        Text(long)
                    }
                }
            }
        }
    }

    private fun layout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single()
    }

    private fun size(text: String) = layout(text).layoutInput.style.fontSize.value

    @Test
    fun `labels of one group shrink together and stay whole`() {
        show(fontScale = 1.3f, widthDp = 180)
        val base = 20f
        assertFalse(layout(long).isLineEllipsized(0))
        assertEquals(size(long), size(short), 0f)
        assertTrue(size(long) < base && size(long) >= base / 1.3f)
    }

    @Test
    fun `labels grow fully when there is room`() {
        show(fontScale = 1.3f, widthDp = 600)
        assertEquals(20f, size(long), 0f)
    }
}
