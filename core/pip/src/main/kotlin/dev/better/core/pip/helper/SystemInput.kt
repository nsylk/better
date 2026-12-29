package dev.better.core.pip.helper

import android.annotation.SuppressLint
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import dev.better.core.pip.input.TouchFrame

/** Ввод на дисплей слота. Разрешён только процессу под UID shell. */
@SuppressLint("PrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi", "DiscouragedPrivateApi")
internal class SystemInput {

    private val managerClass = Class.forName("android.hardware.input.InputManager")
    private val manager: Any? = managerClass.getDeclaredMethod("getInstance").invoke(null)
    private val inject = managerClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    private val setDisplayId = InputEvent::class.java.getDeclaredMethod("setDisplayId", Int::class.javaPrimitiveType)

    /** Начало текущего жеста на каждом дисплее. */
    private val downTimes = mutableMapOf<Int, Long>()

    fun touch(frame: TouchFrame) {
        val now = SystemClock.uptimeMillis()
        if (frame.action == MotionEvent.ACTION_DOWN) downTimes[frame.displayId] = now
        // Жест без начала бывает после перезапуска помощника посреди касания.
        val downTime = downTimes[frame.displayId] ?: return

        val properties = Array(frame.pointers.size) { index ->
            MotionEvent.PointerProperties().apply {
                id = frame.pointers[index].id
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coordinates = Array(frame.pointers.size) { index ->
            MotionEvent.PointerCoords().apply {
                x = frame.pointers[index].x
                y = frame.pointers[index].y
                pressure = 1f
                size = 1f
            }
        }
        val action = when (frame.action) {
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP ->
                frame.action or (frame.actionIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            else -> frame.action
        }
        val event = MotionEvent.obtain(
            downTime, now, action, frame.pointers.size, properties, coordinates,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        try {
            send(event, frame.displayId)
        } finally {
            event.recycle()
        }
        if (frame.action == MotionEvent.ACTION_UP || frame.action == MotionEvent.ACTION_CANCEL) {
            downTimes.remove(frame.displayId)
        }
    }

    fun key(displayId: Int, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            send(
                KeyEvent(
                    now, now, action, keyCode, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD,
                ),
                displayId,
            )
        }
    }

    private fun send(event: InputEvent, displayId: Int) {
        setDisplayId.invoke(event, displayId)
        inject.invoke(manager, event, INJECT_ASYNC)
    }

    private companion object {
        /** Не ждать, пока приложение обработает событие: зависшее приложение не должно задержать второй слот. */
        const val INJECT_ASYNC = 0
    }
}
