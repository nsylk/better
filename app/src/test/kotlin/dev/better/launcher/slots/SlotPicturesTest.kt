package dev.better.launcher.slots

import android.graphics.Color
import android.graphics.SurfaceTexture
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.test.core.app.ApplicationProvider
import dev.better.core.pip.SlotId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/** Копия кадра держит вызвавший поток, поэтому главный её не зовёт: на перегруженной машине он бы завис. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SlotPicturesTest {

    private val main = Looper.getMainLooper()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val threads = CopyOnWriteArrayList<Thread>()

    private val startedAt = CopyOnWriteArrayList<Long>()
    private var copyTakes = Duration.ZERO

    /** В поверхности ничего нет: приложение ещё запускается или само чёрное. */
    @Volatile
    private var isBlack = false
    private val isDrawn = MutableStateFlow<Boolean?>(null)

    private val pictures = SlotPictures { _, bitmap ->
        threads += Thread.currentThread()
        startedAt += SystemClock.uptimeMillis()
        ShadowSystemClock.advanceBy(copyTakes)
        if (isBlack) return@SlotPictures true
        bitmap.eraseColor(Color.RED)
        bitmap.setPixel(0, 0, Color.BLUE)
        true
    }

    private class ReadyView : SurfaceView(ApplicationProvider.getApplicationContext()) {
        private val ready = object : Surface(SurfaceTexture(0)) {
            override fun isValid() = true
        }
        override fun getHolder(): SurfaceHolder = object : SurfaceHolder by super.getHolder() {
            override fun getSurface() = ready
        }
    }

    private val view = ReadyView().apply { layout(0, 0, 800, 800) }

    @After
    fun tearDown() = scope.cancel()

    /** Время главного потока идёт вручную, а копия — в настоящем фоновом. */
    private fun waitFor(condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            shadowOf(main).idleFor(Duration.ofMillis(100))
            Thread.sleep(5)
        }
    }

    @Test
    fun `frame is copied off the main thread`() {
        scope.launch { pictures.awaitRedraw(SlotId.A, "app", view) }
        waitFor { !pictures.isRedrawing(SlotId.A) }
        assertFalse(pictures.isRedrawing(SlotId.A))
        assertTrue(threads.size >= 2)
        assertTrue("$threads", threads.none { it === main.thread })
    }

    /** Копию делает поток, который рисует сам экран: на неё уходит не больше половины его времени. */
    @Test
    fun `slow copy is asked for less often`() {
        copyTakes = Duration.ofMillis(600)
        scope.launch { pictures.awaitRedraw(SlotId.A, "app", view) }
        waitFor { startedAt.size >= 2 }
        assertTrue("$startedAt", startedAt[1] - startedAt[0] >= 1_200)
    }

    private fun wait(seconds: Int) = repeat(seconds * 10) {
        shadowOf(main).idleFor(Duration.ofMillis(100))
        Thread.sleep(2)
    }

    private fun isOpen() = !pictures.isRedrawing(SlotId.A)

    private fun launchBlack(drawn: Boolean?) {
        isBlack = true
        isDrawn.value = drawn
        scope.launch { pictures.awaitRedraw(SlotId.A, "app", view, isDrawn) }
    }

    @Test
    fun `app that has not drawn its window yet is waited for as long as it takes`() {
        launchBlack(drawn = false)
        wait(seconds = 90)
        assertFalse("слот открылся чёрным", isOpen())
        isBlack = false
        wait(seconds = 3)
        assertTrue(isOpen())
    }

    /** Долгий запуск проверяется реже, но первый же кадр ускоряет проверку: лишней секунды завеса не держится. */
    @Test
    fun `slot opens soon after the first frame of a slow app`() {
        launchBlack(drawn = false)
        wait(seconds = 40)
        isBlack = false
        val at = startedAt.size
        waitFor(::isOpen)
        val taken = startedAt.drop(at)
        assertTrue("$taken", taken[1] - taken[0] < 700)
    }

    /** Помощник отвечает не сразу: предел, который уже пошёл, снимается на ходу. */
    @Test
    fun `late answer of the system lifts the limit`() {
        launchBlack(drawn = null)
        wait(seconds = 10)
        isDrawn.value = false
        wait(seconds = 30)
        assertFalse("слот открылся чёрным", isOpen())
    }

    @Test
    fun `app that has drawn a black window is shown soon`() {
        launchBlack(drawn = false)
        wait(seconds = 20)
        isDrawn.value = true
        wait(seconds = 1)
        assertFalse(isOpen())
        wait(seconds = 2)
        assertTrue(isOpen())
    }

    @Test
    fun `when the system does not know, the old limit stays`() {
        launchBlack(drawn = null)
        wait(seconds = 14)
        assertFalse(isOpen())
        wait(seconds = 2)
        assertTrue(isOpen())
    }

    /** После смены размера окно уже есть, а перестроиться под новый приложение ещё не успело. */
    @Test
    fun `window drawn before the wait says nothing about the new size`() {
        launchBlack(drawn = true)
        wait(seconds = 14)
        assertFalse("слот открылся чёрным", isOpen())
        wait(seconds = 2)
        assertTrue(isOpen())
    }

    /** Медленный запуск не делает приложение «чёрным»: при следующей смене размера его снова ждут полный срок. */
    @Test
    fun `slow start does not shorten the next wait`() {
        launchBlack(drawn = false)
        wait(seconds = 30)
        isBlack = false
        wait(seconds = 3)
        launchBlack(drawn = null)
        wait(seconds = 10)
        assertFalse(isOpen())
    }

    @Test
    fun `tap opens the slot at any moment`() {
        launchBlack(drawn = false)
        wait(seconds = 5)
        pictures.reveal(SlotId.A)
        wait(seconds = 2)
        assertTrue(isOpen())
    }
}
