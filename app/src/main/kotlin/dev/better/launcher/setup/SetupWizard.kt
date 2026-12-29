package dev.better.launcher.setup

import dev.better.core.data.BackendServices
import dev.better.core.data.access.AccessItem
import kotlinx.coroutines.CoroutineScope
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

    /** Инструкция, как включить отладку, из раздела «Доступ». */
    fun open() = update { openedFromSettings(backend.shell.state.value) }

    /** Плеер разрешается вместе с каналом. Геопозицию и домашний экран владелец выдаёт сам. */
    suspend fun grantAutomatic() {
        backend.access.refresh()
        if (backend.access.state.value[AccessItem.MEDIA] != true) backend.access.grant(AccessItem.MEDIA)
    }

    fun finish() {
        scope.launch { backend.settings.update { it.copy(setupDone = true) } }
    }
}
