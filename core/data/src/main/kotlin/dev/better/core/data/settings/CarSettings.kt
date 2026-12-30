package dev.better.core.data.settings

import dev.better.core.vehicle.car.CarCatalog
import dev.better.core.vehicle.car.CarField
import dev.better.core.vehicle.car.CarModel
import dev.better.core.vehicle.car.CarSpecs
import dev.better.core.vehicle.car.CarTrim
import kotlinx.serialization.Serializable

/**
 * Выбранная комплектация и правки владельца. Хранятся только правки: остальные поля
 * берутся из каталога и обновляются вместе с ним.
 *
 * Значение неизменяемое. «Вернуть» после сброса — это запись прежнего [CarSettings].
 */
@Serializable
data class CarSettings(
    /** `null` — машина не выбрана, а в каталоге их несколько. */
    val trimId: String? = CarCatalog.onlyTrim?.id,
    /** В единицах [CarSpecs]. Меняется через [edit] и [reset]. */
    val edits: Map<CarField, Float> = emptyMap(),
) {
    val model: CarModel? get() = CarCatalog.modelOf(trimId)
    val trim: CarTrim? get() = CarCatalog.trim(trimId)

    /** Правка или каталог. Другого места, где они складываются, нет. `null` — машина не выбрана. */
    val specs: CarSpecs?
        get() = trim?.specs?.let { edits.entries.fold(it) { specs, (field, value) -> specs.with(field, value) } }

    val hasEdits: Boolean get() = edits.isNotEmpty()

    fun isEdited(field: CarField): Boolean = field in edits

    /** Число для экрана в выбранных единицах, уже округлённое. */
    fun shown(field: CarField, unit: PressureUnit): Float? = specs?.let { field.format(unit).toShown(it[field]) }

    /** Выбор комплектации, в том числе той же самой, сбрасывает все правки. */
    fun choose(trimId: String): CarSettings = CarSettings(trimId)

    fun reset(field: CarField): CarSettings = copy(edits = edits - field)

    /**
     * Ввод владельца в показанных единицах. То же число, что в каталоге, правкой не считается.
     * `null`, если число вне границ или машина не выбрана.
     */
    fun edit(field: CarField, shown: Float, unit: PressureUnit): CarSettings? {
        val catalog = trim?.specs ?: return null
        val format = field.format(unit)
        if (shown !in format) return null
        val stored = format.toStored(shown)
        return if (format.toShown(stored) == format.toShown(catalog[field])) reset(field) else copy(edits = edits + (field to stored))
    }

    /** Комплектации больше нет в каталоге: правки были сделаны для другой машины. */
    internal fun normalized(): CarSettings =
        if (trim == null) CarSettings() else copy(edits = edits.filter { (field, value) -> field.accepts(value) })
}
