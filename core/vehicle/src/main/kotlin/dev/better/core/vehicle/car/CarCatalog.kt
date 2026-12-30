package dev.better.core.vehicle.car

/** Модель и её комплектации. Имена показываются как есть. */
data class CarModel(val id: String, val name: String, val trims: List<CarTrim>)

/** [id] хранится в настройках, поэтому не меняется никогда. */
data class CarTrim(
    val id: String,
    val name: String,
    val specs: CarSpecs,
    val sources: Map<CarField, SpecSource>,
)

/** Откуда взято значение. В интерфейсе не показывается, нужно при пополнении каталога. */
data class SpecSource(val isConfirmed: Boolean, val note: String)

/** Новый автомобиль добавляется сюда, экраны при этом не меняются. */
object CarCatalog {

    val models: List<CarModel> = listOf(
        CarModel(
            id = "byd-song-plus",
            name = "BYD Song Plus",
            trims = listOf(
                CarTrim(
                    id = "byd-song-plus-ev-flagship-605",
                    name = "Flagship 605 км",
                    specs = CarSpecs(
                        capacityKwh = 87.04f,
                        fastChargeKw = 140f,
                        homeChargeKw = 7f,
                        ratedRangeKm = 605f,
                        lowPressureKpa = 210f,
                    ),
                    sources = mapOf(
                        CarField.CAPACITY to SpecSource(true, "CarNewsChina, auto-data.net"),
                        CarField.FAST_CHARGE to SpecSource(false, "CarNewsChina, Autocango; таблицы BYD нет"),
                        CarField.HOME_CHARGE to SpecSource(false, "Прямого источника нет"),
                        CarField.RATED_RANGE to SpecSource(true, "CarNewsChina, цикл CLTC"),
                        CarField.LOW_PRESSURE to SpecSource(false, "Подобрано под рекомендованные 2,4–2,5 бар"),
                    ),
                ),
            ),
        ),
    )

    /** Пока комплектация одна, выбирать не из чего: она выбрана сама. */
    val onlyTrim: CarTrim? = models.flatMap { it.trims }.singleOrNull()

    fun trim(id: String?): CarTrim? = models.firstNotNullOfOrNull { model -> model.trims.find { it.id == id } }

    fun modelOf(trimId: String?): CarModel? = models.find { model -> model.trims.any { it.id == trimId } }
}
