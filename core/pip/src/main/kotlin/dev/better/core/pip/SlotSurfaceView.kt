package dev.better.core.pip

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import dev.better.core.pip.display.SlotGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Живая картинка слота. В Compose вставляется через `AndroidView`:
 *
 * ```
 * AndroidView(factory = ::SlotSurfaceView, update = { it.bind(controller, slot) })
 * ```
 *
 * Сама сообщает контроллеру о поверхности, размере и касаниях. Скругление и рамку рисует интерфейс.
 */
@SuppressLint("ViewConstructor")
class SlotSurfaceView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    private var controller: SlotController? = null
    private var slot: SlotId? = null
    private var scale = 1f
    private var watching: Job? = null
    private var scope: CoroutineScope? = null

    init {
        holder.addCallback(this)
        isClickable = true
    }

    fun bind(controller: SlotController, slot: SlotId) {
        if (this.controller === controller && this.slot == slot) return
        detach()
        this.controller = controller
        this.slot = slot
        watchScale()
        attach()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scope = CoroutineScope(Dispatchers.Main.immediate)
        watchScale()
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }

    private fun watchScale() {
        val source = controller ?: return
        val target = slot ?: return
        watching?.cancel()
        watching = scope?.launch {
            source.config.map { it[target].scale to (it.widgetSlot == target) }.distinctUntilChanged()
                .collect { (value, hasWidgets) ->
                    scale = value
                    fitBuffer(width, height)
                    // Дисплей слота освобождался под виджеты: та же поверхность подключается заново.
                    if (!hasWidgets) attach()
                }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitBuffer(w, h)
    }

    /** Буфер поверхности равен виртуальному дисплею, на размер слота его растягивает система. */
    private fun fitBuffer(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val size = SlotGeometry.displaySize(width, height, scale)
        holder.setFixedSize(size.width, size.height)
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = attach()

    override fun surfaceDestroyed(holder: SurfaceHolder) = detach()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val target = slot ?: return false
        return controller?.dispatchTouch(target, event) ?: false
    }

    private fun attach() {
        val target = slot ?: return
        if (holder.surface?.isValid != true || width <= 0 || height <= 0) return
        controller?.attachSurface(target, holder.surface, width, height, resources.displayMetrics.densityDpi)
    }

    private fun detach() {
        slot?.let { controller?.detachSurface(it, holder.surface ?: return) }
    }
}
