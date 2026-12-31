package dev.better.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BuildQueueTest {

    @get:Rule
    val compose = createComposeRule()

    private var time = 0L

    /** Сколько частей собрано в каждом кадре. */
    private fun partsPerFrame(frameCostMs: Long, parts: Int): List<Int> {
        var built = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalBuildClock provides { time.also { time += frameCostMs * 1_000_000 } }) {
                BuildInSteps {
                    val assembly = rememberAssembly(inPieces = true) { BuildStep.REST }
                    Column(assembly.modifier) {
                        assembly.Content { repeat(parts) { Part { SideEffect { built++ } } } }
                    }
                }
            }
        }
        return buildList {
            repeat(40) {
                val before = built
                compose.mainClock.advanceTimeByFrame()
                if (built > before) add(built - before)
            }
        }
    }

    @Test
    fun `slow thread builds one part per frame`() =
        assertEquals(List(6) { 1 }, partsPerFrame(frameCostMs = 900, parts = 6))

    @Test
    fun `quick thread takes more parts with every frame`() {
        val frames = partsPerFrame(frameCostMs = 2, parts = 14)
        assertEquals(14, frames.sum())
        assertTrue("$frames", frames.size <= 4 && frames == frames.sorted())
    }

    @Test
    fun `visible step is one frame however slow the thread is`() {
        val frames = mutableListOf<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalBuildClock provides { time.also { time += 1_000_000_000L } }) {
                BuildInSteps {
                    for (step in listOf(BuildStep.SMALL_SLOT, BuildStep.MENU, BuildStep.LARGE_SLOT)) {
                        val assembly = rememberAssembly { step }
                        assembly.Content { repeat(3) { Part { SideEffect { frames += step.name } } } }
                    }
                }
            }
        }
        val perFrame = buildList {
            repeat(12) {
                compose.mainClock.advanceTimeByFrame()
                if (frames.isNotEmpty()) add(frames.toList())
                frames.clear()
            }
        }
        assertEquals(listOf("MENU", "LARGE_SLOT", "SMALL_SLOT").map { step -> List(3) { step } }, perFrame)
    }

    /** Одним кадром виджет собирается дольше, чем система ждёт ответа, а по кускам он на экране не нужен. */
    @Test
    fun `visible widget is built in four frames and shown whole`() {
        val built = mutableListOf<String>()
        lateinit var widget: Assembly
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BuildInSteps {
                widget = rememberAssembly(inPieces = true) { BuildStep.SMALL_SLOT }
                widget.Content {
                    SideEffect { built += "лист" }
                    Part(hasParts = true) {
                        SideEffect { built += "страница" }
                        repeat(5) { Part { SideEffect { built += "$it" } } }
                    }
                }
            }
        }
        val frames = buildList {
            repeat(12) {
                compose.mainClock.advanceTimeByFrame()
                if (built.isNotEmpty()) add(built.joinToString(" ") to widget.isShown)
                built.clear()
            }
        }
        assertEquals(listOf("лист" to false, "страница" to false, "0 1 2" to false, "3 4" to true), frames)
    }
}
