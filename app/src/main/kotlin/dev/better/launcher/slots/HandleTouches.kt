package dev.better.launcher.slots

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Копит касание ручки, пока [HandleGesture] не решит, чьё оно, и отдаёт приложению целиком. */
internal class HandleTouches(private val scope: CoroutineScope, private val density: Float) {
    var onOpen: () -> Unit = {}
    var app: ((MotionEvent) -> Unit)? = null

    /** Угол зоны ручки относительно слота, px. */
    var origin = Offset.Zero

    private var gesture: HandleGesture? = null
    private var verdict = HandleGesture.Verdict.WAIT
    private val held = mutableListOf<MotionEvent>()
    private var hold: Job? = null

    fun onEvent(event: MotionEvent): Boolean {
        val x = event.x / density
        val y = event.y / density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                forget()
                gesture = HandleGesture(x, y, overApp = app != null)
                hold = scope.launch {
                    delay(HandleGesture.HOLD_MS)
                    decide(HandleGesture.Verdict.CONTROLS)
                }
            }

            MotionEvent.ACTION_CANCEL -> if (verdict == HandleGesture.Verdict.WAIT) return true.also { forget() }
        }
        if (verdict == HandleGesture.Verdict.APP) {
            pass(event)
        } else {
            held += MotionEvent.obtain(event)
            val current = gesture ?: return true
            if (verdict == HandleGesture.Verdict.WAIT) {
                decide(if (event.actionMasked == MotionEvent.ACTION_UP) current.onUp() else current.onMove(x, y))
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) forget()
        return true
    }

    private fun decide(result: HandleGesture.Verdict) {
        if (verdict != HandleGesture.Verdict.WAIT || result == HandleGesture.Verdict.WAIT) return
        verdict = result
        hold?.cancel()
        when (result) {
            HandleGesture.Verdict.CONTROLS -> onOpen()
            HandleGesture.Verdict.APP -> held.forEach(::pass)
            else -> Unit
        }
        clear()
    }

    private fun pass(event: MotionEvent) {
        val moved = MotionEvent.obtain(event)
        moved.offsetLocation(origin.x, origin.y)
        app?.invoke(moved)
        moved.recycle()
    }

    private fun forget() {
        hold?.cancel()
        gesture = null
        verdict = HandleGesture.Verdict.WAIT
        clear()
    }

    private fun clear() {
        held.forEach(MotionEvent::recycle)
        held.clear()
    }
}
