package dev.better.core.vehicle.mock

import kotlinx.serialization.Serializable

/** Ситуации, которые интерфейс обязан уметь показать. Выбираются в настройках или параметром запуска. */
@Serializable
enum class VehicleScenario(val key: String) {
    NORMAL("normal"),
    CHARGING("charging"),
    LOW_BATTERY("low_battery"),
    DOOR_OPEN("door_open"),
    LOW_TYRE("low_tyre"),
    NO_DATA("no_data"),
    STALE("stale"),
    ;

    companion object {
        fun fromKey(key: String?): VehicleScenario? = entries.firstOrNull { it.key == key }
    }
}
