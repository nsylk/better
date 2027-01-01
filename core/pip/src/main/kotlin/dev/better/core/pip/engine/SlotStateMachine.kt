package dev.better.core.pip.engine

import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotDisplay
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotsConfig
import dev.better.core.pip.appOrNull
import dev.better.core.shell.ComponentRef

internal sealed interface SlotEvent {
    data class Launch(val app: ComponentRef) : SlotEvent

    /** Приложение уже работало: ищем его задачу, а не запускаем с нуля. */
    data object Restore : SlotEvent
    data class Opened(val display: SlotDisplay?, val isDrawn: Boolean? = null) : SlotEvent
    data class OpenedElsewhere(val mode: OpenMode) : SlotEvent
    data class Failed(val reason: SlotFailure) : SlotEvent

    /** Задача исчезла с дисплея слота. */
    data object TaskGone : SlotEvent

    /** Система говорит, нарисовано ли окно приложения. */
    data class Drawn(val isDrawn: Boolean?) : SlotEvent
    data class Assigned(val app: ComponentRef, val autostart: Boolean) : SlotEvent
    data object Cleared : SlotEvent
    data object WidgetsShown : SlotEvent
}

/**
 * Раздел 5.3 спецификации: `Empty → Starting → Running → Lost → Restoring → Running`, отдельно `Fallback`.
 * Событие, которое в текущем состоянии не имеет смысла, состояние не меняет.
 */
internal object SlotStateMachine {

    fun reduce(state: SlotState, event: SlotEvent): SlotState = when (event) {
        SlotEvent.Cleared -> SlotState.Empty
        SlotEvent.WidgetsShown -> SlotState.Widgets
        is SlotEvent.Launch -> SlotState.Starting(event.app)
        is SlotEvent.Assigned ->
            if (event.autostart) SlotState.Starting(event.app) else SlotState.Lost(event.app, SlotFailure.NOT_STARTED)

        SlotEvent.Restore -> state.appOrNull?.let { SlotState.Restoring(it) } ?: state

        is SlotEvent.Opened -> state.launchingApp()?.let { SlotState.Running(it, event.display, event.isDrawn) }
            // Размер или масштаб сменился на ходу.
            ?: if (state is SlotState.Running) state.copy(display = event.display) else state

        is SlotEvent.OpenedElsewhere -> state.appOrNull?.let { SlotState.Fallback(it, event.mode) } ?: state
        is SlotEvent.Failed -> state.appOrNull?.let { SlotState.Lost(it, event.reason) } ?: state

        // Ответ о прежнем приложении запуску нового не мешает.
        is SlotEvent.Drawn -> if (state is SlotState.Running) state.copy(isDrawn = event.isDrawn) else state

        // Во время запуска задача может на мгновение пропасть: приложение открывает следующий экран.
        SlotEvent.TaskGone -> if (state is SlotState.Running) SlotState.Lost(state.app, SlotFailure.TASK_GONE) else state
    }

    private fun SlotState.launchingApp(): ComponentRef? = when (this) {
        is SlotState.Starting -> app
        is SlotState.Restoring -> app
        else -> null
    }
}

/**
 * Приложение, которое в прошлый раз не удержалось в слоте, само не запускается:
 * иначе оно закрывало бы лаунчер при каждом включении машины.
 */
internal fun SlotsConfig.startsByItself(slot: SlotId): Boolean {
    val saved = this[slot]
    val last = lastOpenModes[saved.app?.packageName]
    return saved.autostart && (saved.openMode != OpenMode.IN_SLOT || last == null || last == OpenMode.IN_SLOT)
}
