package dev.better.launcher.widgets

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Text
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.shell.ComponentRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w1280dp-h720dp-land-hdpi")
class MusicWidgetTest {

    @get:Rule
    val compose = createComposeRule()

    private val youtube = MusicSource(ComponentRef("music.yt", "music.yt.Main"), "YouTube Music", isSelected = true)
    private val yandex = MusicSource(ComponentRef("music.ya", "music.ya.Main"), "Яндекс Музыка")
    private val calls = mutableListOf<String>()
    private val seeks = mutableListOf<Long>()

    private var state by mutableStateOf<MusicState>(MusicState.Loading)
    private var canSeek by mutableStateOf(true)

    private val actions = object : MusicActions {
        override fun playPause() { calls += "playPause" }
        override fun next() { calls += "next" }
        override fun previous() { calls += "previous" }
        override fun seekTo(positionMs: Long) { seeks += positionMs }
        override fun select(source: MusicSource) { calls += "select ${source.app.packageName.substringAfter('.')}" }
        override fun openPlayer(source: MusicSource) { calls += "open ${source.app.packageName.substringAfter('.')}" }
        override fun allowAccess() { calls += "allow" }
        override fun setUpWidgets() { calls += "setUp" }
    }

    private class Progress(override val durationMs: Long, private val positionMs: Long) : TrackProgress {
        override fun positionAt(now: Long) = positionMs
    }

    private fun track(progress: TrackProgress? = Progress(200_000, 50_000)) = MusicState.Track(
        listOf(youtube, yandex), "Название", "Исполнитель", artwork = null, isPlaying = true, isBuffering = false,
        canPrevious = false, canNext = true, progress, canSeek = true,
    )

    private fun show(first: MusicState) {
        state = first
        compose.setContent {
            BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                Column(Modifier.size(344.dp, 592.dp), Arrangement.spacedBy(16.dp)) {
                    MusicWidget(state, cover = null, actions, isWide = false, canSeek, isVisible = true) { title, extra ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(title)
                            extra()
                        }
                    }
                }
            }
        }
    }

    private fun line() = compose.onNodeWithContentDescription("Ход трека")

    @Test
    fun `player gets one seek when the finger is lifted`() {
        show(track())
        line().performTouchInput {
            down(centerLeft)
            repeat(10) { moveBy(Offset(width / 20f, 0f)) }
        }
        assertEquals(emptyList<Long>(), seeks)
        compose.onNodeWithText("1:40").assertIsDisplayed()
        line().performTouchInput { up() }
        assertEquals(1, seeks.size)
        assertTrue("${seeks.single()}", abs(seeks.single() - 100_000) < 2_000)
    }

    @Test
    fun `line only shows the position while driving`() {
        canSeek = false
        show(track())
        line().assertIsNotEnabled()
        line().performTouchInput {
            down(centerLeft)
            moveBy(Offset(width / 2f, 0f))
            up()
        }
        assertEquals(emptyList<Long>(), seeks)
        compose.onNodeWithText("0:50").assertIsDisplayed()
    }

    @Test
    fun `broadcast has no line`() {
        show(track(progress = null))
        line().assertDoesNotExist()
        compose.onNodeWithText("Исполнитель").assertIsDisplayed()
    }

    @Test
    fun `button of an impossible move is off`() {
        show(track())
        compose.onNodeWithContentDescription("Предыдущий").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Следующий").performClick()
        compose.onNodeWithContentDescription("Обложка").performClick()
        compose.onNodeWithContentDescription("Яндекс Музыка").performClick()
        assertEquals(listOf("next", "open yt", "select ya"), calls)
    }

    @Test
    fun `source that does not answer opens on the whole screen, the other one still starts`() {
        show(MusicState.Choose(listOf(youtube, yandex), failed = youtube.app))
        compose.onNodeWithText("не отвечает").assertIsDisplayed()
        compose.onNodeWithText("YouTube Music").performClick()
        compose.onNodeWithText("Яндекс Музыка").performClick()
        assertEquals(listOf("open yt", "select ya"), calls)
    }

    @Test
    fun `second tap on a starting source goes to the player, not to the whole screen`() {
        show(MusicState.Choose(listOf(youtube, yandex), starting = youtube.app, failed = youtube.app))
        compose.onNodeWithText("не отвечает").assertDoesNotExist()
        compose.onNodeWithText("YouTube Music").performClick()
        assertEquals(listOf("select yt"), calls)
    }

    @Test
    fun `old cover stays for a moment, the new one comes at once`() {
        val first = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val second = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        var artwork by mutableStateOf<Bitmap?>(first)
        var shown: Bitmap? = null
        compose.mainClock.autoAdvance = false
        compose.setContent { shown = rememberShownCover(artwork) }
        fun change(next: Bitmap?) {
            artwork = next
            Snapshot.sendApplyNotifications()
        }
        change(null)
        compose.mainClock.advanceTimeBy(250)
        assertEquals(first, shown)
        compose.mainClock.advanceTimeBy(150)
        assertEquals(null, shown)
        change(second)
        compose.mainClock.advanceTimeBy(50)
        assertEquals(second, shown)
    }

    @Test
    fun `second text is readable over any cover`() {
        val worst = mutableMapOf<String, Float>()
        compose.setContent {
            for (isLight in listOf(false, true)) {
                BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight)) {
                    val sheet = BetterTheme.colors.sheet.start.copy(alpha = coverSheetAlpha(isLight))
                    for (cover in listOf(Color.White, Color.Black)) {
                        worst["light=$isLight cover=$cover"] = contrast(BetterTheme.colors.mute, sheet.compositeOver(cover))
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals("$worst", 4, worst.size)
        // Норма для обычного текста 4,5. Хуже всего белая обложка в тёмной теме, там 4,59.
        assertTrue("$worst", worst.values.all { it >= 4.5f })
    }

    private fun contrast(text: Color, background: Color): Float {
        val (dark, light) = listOf(text.compositeOver(background).luminance(), background.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `track time`() {
        assertEquals("0:00", trackTime(-5))
        assertEquals("0:09", trackTime(9_999))
        assertEquals("3:58", trackTime(238_000))
        assertEquals("1:02:05", trackTime(3_725_000))
    }
}
