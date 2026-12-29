package dev.better.core.pip

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView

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

    init {
        holder.addCallback(this)
        isClickable = true
    }

    fun bind(controller: SlotController, slot: SlotId) {
        if (this.controller === controller && this.slot == slot) return
        detach()
        this.controller = controller
        this.slot = slot
        if (holder.surface?.isValid == true && width > 0 && height > 0) attach(width, height)
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = attach(width, height)

    override fun surfaceDestroyed(holder: SurfaceHolder) = detach()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val target = slot ?: return false
        return controller?.dispatchTouch(target, event) ?: false
    }

    private fun attach(width: Int, height: Int) {
        val target = slot ?: return
        controller?.attachSurface(target, holder.surface, width, height, resources.displayMetrics.densityDpi)
    }

    private fun detach() {
        slot?.let { controller?.detachSurface(it) }
    }
}
