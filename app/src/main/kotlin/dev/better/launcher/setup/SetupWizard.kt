package dev.better.launcher.setup

import dev.better.core.data.BackendServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ведёт мастер первого запуска: следит за каналом и движением, запоминает, что настройка пройдена. */
class SetupWizard(
    private val backend: BackendServices,
    private val scope: CoroutineScope,
    isDriving: Flow<Boolean>,
) {
    private val _state = MutableStateFlow(SetupState().onShell(backend.shell.state.value))
    val state: StateFlow<SetupState> = _state.asStateFlow()

    val isShown: Boolean get() = state.value.isShown(backend.settings.settings.value.setupDone)

    init {
        backend.shell.state.onEach { shell -> update { onShell(shell) } }.launchIn(scope)
        isDriving.filter { it }.onEach { update { postponed() } }.launchIn(scope)
    }

    fun update(transition: SetupState.() -> SetupState) = _state.update(transition)

    /** «Проверить». Дуга держится не меньше [MIN_CHECK_MS]: мгновенный ответ выглядел бы как не нажатая кнопка. */
    fun check() {
        if (state.value.isChecking) return
        update { checking() }
        scope.launch {
            try {
                coroutineScope {
                    launch { delay(MIN_CHECK_MS) }
                    backend.shell.reconnect()
                }
            } finally {
                update { onShell(backend.shell.state.value).checked() }
            }
        }
    }

    /** Владелец вернулся из инженерного меню. Висящий системный запрос повторная проверка закрыла бы. */
    fun onReturned() {
        if (isShown && state.value.step == SetupStep.ACCESS && !state.value.asksKey) check()
    }

    /** Инструкция, как включить отладку, из раздела «Доступ». */
    fun open() = update { openedFromSettings(backend.shell.state.value) }

    fun finish() {
        scope.launch { backend.settings.update { it.copy(setupDone = true) } }
    }

    private companion object {
        const val MIN_CHECK_MS = 600L
    }
}
