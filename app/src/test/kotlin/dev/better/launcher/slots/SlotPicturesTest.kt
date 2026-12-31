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

    private val pictures = SlotPictures { _, bitmap ->
        threads += Thread.currentThread()
        startedAt += SystemClock.uptimeMillis()
        ShadowSystemClock.advanceBy(copyTakes)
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
}
