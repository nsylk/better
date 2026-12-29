package dev.better.core.vehicle.source

import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.markedStale
import java.time.Duration
import java.time.Instant

/** Сколько показание считается свежим. Быстрые группы опрашиваются раз в секунду, медленные реже. */
data class StalenessPolicy(
    val fast: Duration = Duration.ofSeconds(5),
    val slow: Duration = Duration.ofSeconds(60),
)

internal fun VehicleState.withStaleness(now: Instant, policy: StalenessPolicy): VehicleState = copy(
    battery = battery.markedStale(now, policy.fast),
    charging = charging.markedStale(now, policy.fast),
    tyres = tyres.markedStale(now, policy.slow),
    doors = doors.markedStale(now, policy.fast),
    windows = windows.markedStale(now, policy.fast),
    climate = climate.markedStale(now, policy.fast),
    outsideTempC = outsideTempC.markedStale(now, policy.slow),
    drive = drive.markedStale(now, policy.fast),
    stats = stats.markedStale(now, policy.slow),
    technical = technical.markedStale(now, policy.slow),
    dayNight = dayNight.markedStale(now, policy.slow),
)
