package dev.better.core.data.apps

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * Приложения в два приёма: сразу несколько нужных первому экрану, все остальные после него.
 *
 * @param awaitTurn возвращается, когда можно читать полный список
 */
internal class StagedApps(
    scope: CoroutineScope,
    io: CoroutineDispatcher,
    readFew: () -> List<InstalledApp>,
    readAll: Flow<List<InstalledApp>>,
    awaitTurn: suspend () -> Unit,
) {
    val all: StateFlow<List<InstalledApp>?> = flow {
        awaitTurn()
        emitAll(readAll)
    }.flowOn(io).stateIn(scope, SharingStarted.Eagerly, null)

    val known: StateFlow<List<InstalledApp>?> = flow {
        emit(readFew())
        emitAll(all.filterNotNull())
    }.flowOn(io).stateIn(scope, SharingStarted.Eagerly, null)
}
