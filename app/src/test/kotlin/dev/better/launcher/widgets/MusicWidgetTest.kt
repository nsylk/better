package dev.better.launcher.widgets

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.better.core.data.media.MediaPlayer
import dev.better.core.data.media.MediaProgress
import dev.better.core.data.media.MediaState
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
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ru-w1280dp-h720dp-land-hdpi")
class MusicWidgetTest {

    @get:Rule
    val compose = createComposeRule()

    private val youtube = player("music.yt", "YouTube Music", isSelected = true)
    private val yandex = player("music.ya", "Яндекс Музыка", isSelected = false)
    private val calls = mutableListOf<String>()
    private val seeks = mutableListOf<Long>()

    private var state by mutableStateOf<MusicState>(MusicState.Loading)
    private var canSeek by mutableStateOf(true)
    private var isChoosing by mutableStateOf(false)

    private val actions = object : MusicActions {
        override fun playPause() { calls += "playPause" }
        override fun next() { calls += "next" }
        override fun previous() { calls += "previous" }
        override fun seekTo(positionMs: Long) { seeks += positionMs }
        override fun select(source: MediaPlayer) { calls += "select ${source.packageName.substringAfter('.')}" }
        override fun openPlayer(source: MediaPlayer) { calls += "open ${source.packageName.substringAfter('.')}" }
        override fun allowAccess() { calls += "allow" }
        override fun setUpWidgets() { calls += "setUp" }
    }

    private fun player(pkg: String, name: String, isSelected: Boolean) =
        MediaPlayer(pkg, name, ComponentRef(pkg, "$pkg.Main"), isPlaying = false, isSelected)

    private fun track(progress: MediaProgress? = MediaProgress(50_000, 200_000, speed = 0f, atElapsedMs = 0)) = MusicState.Track(
        listOf(youtube, yandex), "Название", "Исполнитель", artwork = null, isPlaying = true, isBuffering = false,
        canPrevious = false, canNext = true, progress, canSeek = true,
    )

    private fun show(first: MusicState, cover: Bitmap? = null) {
        state = first
        compose.setContent {
            BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                Column(Modifier.size(344.dp, 592.dp), Arrangement.spacedBy(16.dp)) {
                    MusicWidget(
                        state, cover, actions, isWide = false, canSeek, isVisible = true, isChoosing, { isChoosing = it },
                    ) { title, extra ->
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
        show(MusicState.Choose(listOf(youtube, yandex), failed = youtube.packageName))
        compose.onNodeWithText("не отвечает").assertIsDisplayed()
        compose.onNodeWithText("YouTube Music").performClick()
        compose.onNodeWithText("Яндекс Музыка").performClick()
        assertEquals(listOf("open yt", "select ya"), calls)
    }

    @Test
    fun `second tap on a starting source goes to the player, not to the whole screen`() {
        show(MusicState.Choose(listOf(youtube, yandex), starting = youtube.packageName, failed = youtube.packageName))
        compose.onNodeWithText("не отвечает").assertDoesNotExist()
        compose.onNodeWithText("YouTube Music").performClick()
        assertEquals(listOf("select yt"), calls)
    }

    @Test
    fun `second tap on the source that is being started goes to the player`() {
        show(track().copy(isPlaying = false, starting = yandex.packageName))
        compose.onNodeWithText("Название").assertIsDisplayed()
        compose.onNodeWithContentDescription("Яндекс Музыка").performClick()
        compose.onNodeWithContentDescription("Играть").performClick()
        assertEquals(listOf("select ya", "playPause"), calls)
    }

    @Test
    fun `source with a warning opens the choice, the playing one leads back`() {
        show(track().copy(failed = yandex.packageName))
        compose.onNodeWithContentDescription("Яндекс Музыка").performClick()
        assertEquals("плеер ничего не запускает", emptyList<String>(), calls)
        compose.onNodeWithText("Выберите приложение").assertIsDisplayed()
        compose.onNodeWithText("играет").assertIsDisplayed()
        compose.onNodeWithText("Яндекс Музыка").performClick()
        compose.onNodeWithText("YouTube Music").performClick()
        assertEquals(listOf("open ya", "select yt"), calls)
        compose.onNodeWithText("Название").assertIsDisplayed()
    }

    @Test
    fun `choice over a track closes by itself in four seconds after the last touch`() {
        compose.mainClock.autoAdvance = false
        show(track().copy(failed = yandex.packageName))
        isChoosing = true
        fun wait(ms: Long) {
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(ms)
        }
        wait(3_500)
        compose.onNodeWithText("Выберите приложение").performTouchInput { click() }
        wait(3_500)
        compose.onNodeWithText("Выберите приложение").assertIsDisplayed()
        wait(1_000)
        compose.onNodeWithText("Выберите приложение").assertDoesNotExist()
        assertFalse(isChoosing)
    }

    @Test
    fun `choice disappears together with the failure`() {
        show(track().copy(failed = yandex.packageName))
        isChoosing = true
        compose.waitForIdle()
        state = track()
        compose.waitForIdle()
        compose.onNodeWithText("Название").assertIsDisplayed()
        assertFalse(isChoosing)
    }

    @Test
    fun `wide cover is cut to a square in the middle`() {
        // Красные поля по бокам, как у кадра 16:9 с картинкой в центре.
        val wide = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888)
        val paint = android.graphics.Paint()
        android.graphics.Canvas(wide).apply {
            drawColor(android.graphics.Color.RED)
            drawRect(350f, 0f, 1250f, 900f, paint.apply { color = android.graphics.Color.GREEN })
        }
        show(track(), cover = wide)
        val file = File("build/screens/wide-cover.png")
        compose.onNodeWithContentDescription("Обложка").captureRoboImage(file)
        val picture = checkNotNull(BitmapFactory.decodeFile(file.path))
        assertEquals(picture.width, picture.height)
        for (x in listOf(2, picture.width / 2, picture.width - 3)) {
            assertEquals("x = $x", android.graphics.Color.GREEN, picture.getPixel(x, picture.height / 2))
        }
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

    private fun active(progress: MediaProgress?) = MediaState.Active(
        "music.yt", "Название", null, artwork = null, isPlaying = true, canSkipNext = true, canSkipPrevious = true, progress,
    )

    private fun musicOf(media: MediaState, canStartHidden: Boolean = true) =
        musicState(media, listOf(youtube, yandex), canStartHidden)

    @Test
    fun `player states become widget states`() {
        assertEquals(MusicState.NoApps, musicOf(MediaState.Idle(null)))
        val choose = MusicState.Choose(listOf(youtube, yandex))
        assertEquals(choose, musicOf(MediaState.Idle("music.yt")))
        assertEquals(choose.copy(opensFullscreen = true), musicOf(MediaState.Idle("music.yt"), canStartHidden = false))
        assertEquals(choose.copy(starting = "music.ya"), musicOf(MediaState.Starting("music.ya")))
        assertEquals(choose.copy(failed = "music.yt"), musicOf(MediaState.Failed("music.yt")))
    }

    @Test
    fun `track of the first source stays while the second one starts or is silent`() {
        val first = active(progress = null).copy(isBuffering = true)
        val starting = musicOf(MediaState.Starting("music.ya", paused = first)) as MusicState.Track
        assertEquals("music.ya", starting.starting)
        assertEquals("music.yt", starting.selected?.packageName)
        // Плеер ещё не подтвердил паузу, а кнопка уже «Играть».
        assertFalse(starting.isPlaying || starting.isBuffering)

        val returned = musicOf(MediaState.Failed("music.ya", returned = first)) as MusicState.Track
        assertEquals("music.ya", returned.failed)
        assertTrue(returned.isPlaying)
        assertEquals(
            MusicState.Choose(returned.sources, failed = "music.ya", current = "music.yt", isCurrentPlaying = true),
            returned.choice,
        )
        assertEquals(null, starting.choice)
    }

    @Test
    fun `ring stands at the source whose track is shown`() {
        val second = musicOf(active(progress = null).copy(packageName = "music.ya")) as MusicState.Track
        assertEquals(listOf("music.ya"), second.sources.filter { it.isSelected }.map { it.packageName })
    }

    @Test
    fun `track without a length has no line`() {
        fun line(progress: MediaProgress?) = (musicOf(active(progress)) as MusicState.Track).progress
        assertEquals(null, line(null))
        assertEquals(null, line(MediaProgress(5_000, null, 1f, 0)))
        assertEquals(null, line(MediaProgress(0, 0, 1f, 0)))
        assertEquals(200_000L, line(MediaProgress(0, 200_000, 1f, 0))?.durationMs)
    }

    @Test
    fun `track time`() {
        assertEquals("0:00", trackTime(-5))
        assertEquals("0:09", trackTime(9_999))
        assertEquals("3:58", trackTime(238_000))
        assertEquals("1:02:05", trackTime(3_725_000))
    }
}
