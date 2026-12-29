package dev.better.launcher.pages

import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.stations.StationItem
import dev.better.core.data.stations.StationsState
import java.time.Instant

data class StationsPageState(
    val isLoading: Boolean,
    /** Ближайшая свободная, крупно. */
    val featured: StationItem?,
    val others: List<StationItem>,
    val isRefreshing: Boolean,
    /** Обновить не удалось или данные старые: список приглушён, места не обещаются. */
    val outdatedSince: Instant?,
    val isOffline: Boolean,
    val canEnableWifi: Boolean,
) {
    val isEmpty: Boolean get() = !isLoading && featured == null && others.isEmpty()
}

fun stationsPageState(state: StationsState, wifi: RadioState): StationsPageState {
    val outdated = state.hasError || state.isStale
    val sorted = state.stations.orEmpty().sortedBy {
        when {
            it.status.hasFree -> 0
            !it.status.isOffline -> 1
            else -> 2
        }
    }
    // Сортировка устойчивая: внутри групп остаётся порядок по расстоянию.
    val featured = sorted.firstOrNull { it.status.hasFree }.takeUnless { outdated }
    return StationsPageState(
        isLoading = state.stations == null && !state.hasError,
        featured = featured,
        others = sorted.filter { it != featured },
        isRefreshing = state.isRefreshing,
        outdatedSince = state.updatedAt.takeIf { outdated },
        isOffline = outdated,
        canEnableWifi = outdated && wifi == RadioState.OFF,
    )
}
