package dev.better.launcher.slots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class FrameCheckTest {

    private fun frame(width: Int, draw: Canvas.(Paint) -> Unit = {}) =
        Bitmap.createBitmap(width, HEIGHT, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.BLACK)
            Canvas(it).draw(Paint())
        }

    /** Белый экран с кнопкой у правого края, как у большинства приложений. */
    private fun app(width: Int, canvas: Int = width) = frame(canvas) { paint ->
        drawRect(0f, 0f, width.toFloat(), HEIGHT.toFloat(), paint.apply { color = Color.WHITE })
        drawRect(width - 12f, 4f, width - 4f, 12f, paint.apply { color = Color.RED })
    }

    @Test
    fun `black surface is not a frame, one line of text is`() {
        assertFalse(frame(72).isDrawn())
        assertTrue(frame(72) { drawRect(4f, 4f, 40f, 6f, it.apply { color = Color.WHITE }) }.isDrawn())
    }

    @Test
    fun `old frame is recognised by the empty place on the right`() {
        assertTrue(app(72, canvas = 108).isUnfilledAfter(app(72)))
        assertFalse(app(108).isUnfilledAfter(app(72)))
        assertFalse(frame(108).isUnfilledAfter(app(72)))
    }

    @Test
    fun `old frame is recognised by black bars around it`() {
        val wide = app(144)
        val boxed = frame(108) { drawBitmap(wide, null, Rect(0, 15, 108, 104), Paint(Paint.FILTER_BITMAP_FLAG)) }
        assertTrue(boxed.isUnfilledAfter(wide))
        // Фильм в новом слоте тоже с полосами, но это не прежний кадр.
        val film = frame(108) { drawRect(0f, 29f, 108f, 90f, it.apply { color = Color.BLUE }) }
        assertFalse(film.isUnfilledAfter(wide))
    }

    @Test
    fun `old frame is recognised stretched and cropped`() {
        val narrow = app(72)
        val wide = app(108)
        assertTrue(Bitmap.createScaledBitmap(narrow, 108, HEIGHT, true).looksLike(narrow))
        assertTrue(Bitmap.createBitmap(wide, 0, 0, 72, HEIGHT).looksLike(wide))
    }

    @Test
    fun `rebuilt screen does not look like the old one`() {
        assertFalse(app(108).looksLike(app(72)))
        assertFalse(app(72).looksLike(app(108)))
    }

    @Test
    fun `similar frame is doubted for a while, a frame of another app always`() {
        val old = OldFrame(app(72), "app.maps")
        assertTrue(old.isStill(app(72), "app.maps", waitedMs = 1_000))
        assertFalse(old.isStill(app(72), "app.maps", waitedMs = OldFrame.DOUBT_LIMIT_MS))
        assertTrue(old.isStill(app(72), "app.music", waitedMs = 10_000))
        // Незаполненное место выдаёт прежний кадр в любой момент.
        assertTrue(old.isStill(app(72, canvas = 108), "app.maps", waitedMs = 10_000))
    }

    private companion object {
        const val HEIGHT = 119
    }
}
