package dev.better.core.vehicle.source

import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.markedStale
import java.time.Duration
import java.time.Instant

/**
 * Сколько показание считается свежим. Единственное место, где заданы эти пороги,
 * в том числе для погоды и станций.
 */
data class StalenessPolicy(
    /** Скорость, мощность, двери, окна, климат: по ним принимают решение прямо сейчас. */
    val live: Duration = Duration.ofSeconds(5),
    /**
     * Заряд, зарядка, запас хода, температура за бортом, итоги дня и техника. Зарядка меняется медленно,
     * и экран не должен прыгать между «Зарядкой» и «Зарядом» из-за одной задержки ответа.
     */
    val battery: Duration = Duration.ofMinutes(2),
    /** Датчики шин на стоянке молчат подолгу. */
    val tyres: Duration = Duration.ofMinutes(30),
    val stations: Duration = Duration.ofMinutes(5),
    val weather: Duration = Duration.ofHours(1),
) {
    companion object {
        val DEFAULT = StalenessPolicy()
    }
}

internal fun VehicleState.withStaleness(now: Instant, policy: StalenessPolicy): VehicleState = copy(
    battery = battery.markedStale(now, policy.battery),
    charging = charging.markedStale(now, policy.battery),
    tyres = tyres.markedStale(now, policy.tyres),
    doors = doors.markedStale(now, policy.live),
    windows = windows.markedStale(now, policy.live),
    climate = climate.markedStale(now, policy.live),
    outsideTempC = outsideTempC.markedStale(now, policy.battery),
    drive = drive.markedStale(now, policy.live),
    stats = stats.markedStale(now, policy.battery),
    powerKw = powerKw.markedStale(now, policy.live),
    technical = technical.markedStale(now, policy.battery),
    dayNight = dayNight.markedStale(now, policy.battery),
)
