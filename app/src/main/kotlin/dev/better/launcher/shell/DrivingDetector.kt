package dev.better.launcher.shell

import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest

private const val MOVING_KMH = 5f
private const val CONFIRM_MS = 2_000L

/**
 * Машина едет: скорость выше 5 км/ч дольше двух секунд. Пока скорость неизвестна, действуют правила стоянки.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun Flow<VehicleState>.isDriving(): Flow<Boolean> = this
    .map { (it.drive.freshOrNull()?.speedKmh ?: 0f) > MOVING_KMH }
    .distinctUntilChanged()
    .transformLatest { fast ->
        if (fast) delay(CONFIRM_MS)
        emit(fast)
    }
    .distinctUntilChanged()
