package dev.better.core.cluster

import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Вывод на приборную панель. Реализуется Этапом 4, см. `docs/05-cluster.md`. */
interface ClusterController {
    val state: StateFlow<ClusterState>
    suspend fun show(app: ComponentRef)
    suspend fun turnOff()
}

sealed interface ClusterState {
    /** Функция скрыта: дисплея проекции нет или вывод ещё не реализован. */
    data object Unsupported : ClusterState
    data object Off : ClusterState
    data class Showing(val app: ComponentRef) : ClusterState
}

/** Заглушка первой версии: приборка не затрагивается. */
class UnsupportedClusterController : ClusterController {
    override val state: StateFlow<ClusterState> = MutableStateFlow(ClusterState.Unsupported)
    override suspend fun show(app: ComponentRef) = Unit
    override suspend fun turnOff() = Unit
}
