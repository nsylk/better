package dev.better.core.vehicle.model

/** Предупреждения для жёлтой точки на иконке машины и для вывода одной строкой на «Сводке». */
sealed interface VehicleAlert {
    data class OpenDoors(val openings: Set<Opening>) : VehicleAlert
    data class LowTyrePressure(val wheel: Wheel, val pressureKpa: Int) : VehicleAlert
    data class HotTyre(val wheel: Wheel, val temperatureC: Int) : VehicleAlert
    data class LowBattery(val socPercent: Float) : VehicleAlert
}

/** Пороги шин подобраны под рекомендованные 2,4–2,5 бар, на машине не проверены. */
data class AlertThresholds(
    val lowPressureKpa: Float = 210f,
    val hotTyreC: Int = 85,
    val lowSocPercent: Int = 20,
)

/** Устаревшие показания предупреждений не дают: по ним нельзя судить о текущем состоянии. */
fun VehicleState.alerts(thresholds: AlertThresholds = AlertThresholds()): List<VehicleAlert> = buildList {
    doors.freshOrNull()?.takeUnless { it.allClosed }?.let { add(VehicleAlert.OpenDoors(it.open)) }
    tyres.freshOrNull()?.let { tyres ->
        Wheel.entries.forEach { wheel ->
            val state = tyres[wheel]
            state.pressureKpa?.takeIf { it < thresholds.lowPressureKpa }
                ?.let { add(VehicleAlert.LowTyrePressure(wheel, it)) }
            state.temperatureC?.takeIf { it >= thresholds.hotTyreC }?.let { add(VehicleAlert.HotTyre(wheel, it)) }
        }
    }
    val isCharging = charging.freshOrNull()?.isCharging == true
    battery.freshOrNull()?.takeIf { !isCharging && it.socPercent <= thresholds.lowSocPercent }
        ?.let { add(VehicleAlert.LowBattery(it.socPercent)) }
}
