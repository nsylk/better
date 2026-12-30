package dev.better.core.vehicle.car

import kotlinx.serialization.Serializable

/** Характеристики машины, от которых зависят расчёты заряда и предупреждение о шинах. */
data class CarSpecs(
    val capacityKwh: Float,
    /** Пик быстрой зарядки, который принимает машина. */
    val fastChargeKw: Float,
    /** Мощность зарядки дома от сети переменного тока. */
    val homeChargeKw: Float,
    /** Паспортный запас. Нужен, когда нет ни расхода, ни числа с приборки. */
    val ratedRangeKm: Float,
    /** Ниже этого давления колесо отмечается. */
    val lowPressureKpa: Float,
) {
    operator fun get(field: CarField): Float = when (field) {
        CarField.CAPACITY -> capacityKwh
        CarField.FAST_CHARGE -> fastChargeKw
        CarField.HOME_CHARGE -> homeChargeKw
        CarField.RATED_RANGE -> ratedRangeKm
        CarField.LOW_PRESSURE -> lowPressureKpa
    }

    fun with(field: CarField, value: Float): CarSpecs = when (field) {
        CarField.CAPACITY -> copy(capacityKwh = value)
        CarField.FAST_CHARGE -> copy(fastChargeKw = value)
        CarField.HOME_CHARGE -> copy(homeChargeKw = value)
        CarField.RATED_RANGE -> copy(ratedRangeKm = value)
        CarField.LOW_PRESSURE -> copy(lowPressureKpa = value)
    }
}

/** Порядок полей на экране настроек. */
@Serializable
enum class CarField { CAPACITY, FAST_CHARGE, HOME_CHARGE, RATED_RANGE, LOW_PRESSURE }
