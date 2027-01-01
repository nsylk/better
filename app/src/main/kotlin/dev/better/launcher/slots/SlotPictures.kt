package dev.better.launcher.slots

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.better.core.pip.SlotId
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Уменьшенные кадры слотов. Живое размытие `SurfaceView` внутри окна невозможно,
 * поэтому ореол и фон страниц берутся из снимка.
 */
@Stable
class SlotPictures(private val copier: SurfaceCopier = SurfaceCopier.System) {
    private val frames = mutableStateMapOf<SlotId, Bitmap>()

    /** Приложения, которые ещё не нарисовались в текущем размере. */
    private val drawn = mutableStateMapOf<SlotId, Unit>()

    /** Кадры перед сменой размера или приложения. */
    private val last = mutableMapOf<SlotId, OldFrame>()

    /** Чей кадр показан в слоте. */
    private val owners = mutableMapOf<SlotId, String>()

    private val limits = RedrawLimits()

    operator fun get(slot: SlotId): Bitmap? = frames[slot]

    fun isRedrawing(slot: SlotId): Boolean = slot !in drawn

    /** `false`, если кадра нет: поверхность не готова или приложение запрещает снимки. */
    suspend fun capture(slot: SlotId, app: String, view: SurfaceView): Boolean {
        val frame = copy(view) ?: return false
        val previous = frames[slot]
        val (isDrawn, isSame) = compare { frame.isDrawn() to (previous?.let(frame::isSameAs) == true) }
        // Пока кадр сравнивали, слот начал менять размер или приложение: этот кадр уже прежний.
        if (isRedrawing(slot)) return true
        if (isDrawn) {
            limits.onSeen(app)
            owners[slot] = app
        }
        // Неподвижному экрану новое размытие не нужно.
        if (!isSame) frames[slot] = frame
        return true
    }

    /** Слот начал менять размер: его кадр больше не годится, пока [awaitRedraw] не дождётся нового. */
    fun expectRedraw(slot: SlotId) {
        drawn.remove(slot)
    }

    /** Показать слот, не дожидаясь кадра. */
    fun reveal(slot: SlotId) {
        drawn[slot] = Unit
    }

    /** Запоминает кадр перед сменой размера: сразу после неё в поверхности какое-то время лежит он же. */
    suspend fun keepLast(slot: SlotId, view: SurfaceView) {
        val frame = copy(view)
        if (frame == null) last.remove(slot) else last[slot] = OldFrame(frame, owners[slot])
    }

    /**
     * Ждёт первый кадр приложения. Поверхность опрашивается: сначала в ней прежний кадр, затем чёрный цвет, пока
     * приложение перестраивается, и только потом новый.
     *
     * @param isDrawn нарисовало ли приложение своё нынешнее окно, по словам системы. `null` — она не знает
     */
    suspend fun awaitRedraw(slot: SlotId, app: String, view: SurfaceView, isDrawn: Flow<Boolean?> = flowOf(null)) {
        expectRedraw(slot)
        coroutineScope {
            val watch = launch { if (pollFrames(slot, app, view)) limits.onSeen(app) }
            val limit = launch {
                awaitLimit(app, isDrawn)
                limits.onExpired(app)
                watch.cancel()
            }
            watch.join()
            limit.cancel()
        }
        // Отменённое ожидание сюда не доходит: его место уже заняло следующее.
        drawn[slot] = Unit
        last.remove(slot)
    }

    /**
     * Чёрный кадр бывает и у приложения, которое ещё запускается, и у того, которое само чёрное. Первое ждём,
     * сколько нужно: показывать вместо него нечего. Второе — недолго. Если система не знает, которое из двух,
     * решает [RedrawLimits].
     *
     * «Нарисовано» с самого начала ничего не значит: после смены размера так говорят о прежнем кадре.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun awaitLimit(app: String, isDrawn: Flow<Boolean?>) {
        var wasBlank = false
        isDrawn.distinctUntilChanged().mapLatest { isReady ->
            if (isReady == false) {
                wasBlank = true
                awaitCancellation()
            }
            delay(if (isReady == true && wasBlank) RedrawLimits.SHORT_MS else limits.of(app))
        }.first()
    }

    /** Два годных кадра подряд отсекают случайное попадание между ними. `false`, если завесу убрали касанием. */
    private suspend fun pollFrames(slot: SlotId, app: String, view: SurfaceView): Boolean {
        val start = SystemClock.uptimeMillis()
        var good = 0
        var pause = REDRAW_POLL_MS
        while (good < GOOD_IN_A_ROW && isRedrawing(slot)) {
            delay(pause)
            val before = SystemClock.uptimeMillis()
            val frame = copy(view)
            val took = SystemClock.uptimeMillis() - before
            val waited = SystemClock.uptimeMillis() - start
            val old = last[slot]
            if (frame != null && compare { frame.isDrawn() && old?.isStill(frame, app, waited) != true }) {
                good++
                frames[slot] = frame
                owners[slot] = app
            } else {
                good = 0
            }
            // Копия занимает и поток, который рисует сам экран. Медленная не должна забрать его целиком,
            // а долгий запуск можно ждать и реже, пока не пришёл первый кадр.
            val isLong = good == 0 && waited >= RedrawLimits.FULL_MS
            pause = took.coerceIn(if (isLong) REDRAW_POLL_MAX_MS else REDRAW_POLL_MS, REDRAW_POLL_MAX_MS)
        }
        return good == GOOD_IN_A_ROW
    }

    /** Перебор точек идёт каждые 100 мс, пока приложения запускаются: главному потоку в это время не до него. */
    private suspend fun <T> compare(check: () -> T): T = withContext(Dispatchers.Default) { check() }

    /** Система держит вызвавший поток, пока копия не готова, а под нагрузкой это секунды. Поэтому поток свой. */
    private suspend fun copy(view: SurfaceView): Bitmap? {
        val width = view.width / FRAME_SCALE
        val height = view.height / FRAME_SCALE
        val surface = view.holder.surface
        if (width == 0 || height == 0 || surface?.isValid != true) return null
        return withContext(copyThread) {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.takeIf { copier.copy(surface, it) }
        }
    }

    private companion object {
        /** Кадр в 1/8 размера слота: для размытия больше не нужно. */
        const val FRAME_SCALE = 8
        const val REDRAW_POLL_MS = 100L
        const val REDRAW_POLL_MAX_MS = 1_000L
        const val GOOD_IN_A_ROW = 2
        val copyThread by lazy { copyHandler.asCoroutineDispatcher() }
    }
}

/** Снимок поверхности. `false`, если она уже закрыта или приложение запрещает снимки. */
fun interface SurfaceCopier {
    suspend fun copy(surface: Surface, into: Bitmap): Boolean

    companion object {
        val System = SurfaceCopier { surface, bitmap ->
            suspendCancellableCoroutine { continuation ->
                runCatching {
                    PixelCopy.request(surface, bitmap, { continuation.resume(it == PixelCopy.SUCCESS) }, copyHandler)
                }.onFailure { continuation.resume(false) }
            }
        }
    }
}

private val copyHandler by lazy { Handler(HandlerThread("slot-pictures").apply { start() }.looper) }

/** Картинка приложения, у которого нет живой поверхности: снимки экрана в тестах и превью. */
fun interface SlotPreviews {
    fun of(app: ComponentRef): Bitmap?
}

val LocalSlotPreviews = staticCompositionLocalOf { SlotPreviews { null } }
