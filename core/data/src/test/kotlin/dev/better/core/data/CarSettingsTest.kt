package dev.better.core.data

import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.PressureUnit.BAR
import dev.better.core.data.settings.PressureUnit.KPA
import dev.better.core.data.settings.PressureUnit.PSI
import dev.better.core.data.settings.VehicleSettings
import dev.better.core.data.settings.format
import dev.better.core.vehicle.car.CarCatalog
import dev.better.core.vehicle.car.CarField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Правила из `docs/06-ui-spec.md`, раздел 5.7, и проверки П1–П23 из `docs/TEST-REPORT.md`. */
class CarSettingsTest {

    private val car = CarSettings()

    private fun CarSettings.with(field: CarField, shown: Float, unit: PressureUnit = BAR) = edit(field, shown, unit)!!

    @Test
    fun `the only car is chosen by itself with catalog values`() {
        assertEquals("BYD Song Plus", car.model!!.name)
        assertEquals("Flagship 605 км", car.trim!!.name)
        assertEquals(listOf(87.04f, 140f, 7f, 605f, 2.1f), CarField.entries.map { car.shown(it, BAR) })
        assertFalse(car.hasEdits)
    }

    @Test
    fun `catalog is complete and its ids are unique`() {
        val trims = CarCatalog.models.flatMap { it.trims }
        assertEquals(trims.size, trims.map { it.id }.toSet().size)
        assertEquals(CarCatalog.models.size, CarCatalog.models.map { it.id }.toSet().size)
        trims.forEach { trim ->
            assertEquals(CarField.entries.toSet(), trim.sources.keys)
            CarField.entries.forEach { assertTrue("${trim.id} $it", it.format(BAR).toShown(trim.specs[it]) in it.format(BAR)) }
        }
    }

    @Test
    fun `typed capacity is kept without changes`() {
        listOf(71.8f, 87.05f, 87.5f, 87f).forEach {
            assertEquals(it, car.with(CarField.CAPACITY, it).specs!!.capacityKwh, 0f)
        }
    }

    @Test
    fun `limits are inclusive`() {
        fun accepted(field: CarField, unit: PressureUnit, vararg shown: Float) =
            shown.map { car.edit(field, it, unit) != null }
        val inside = listOf(false, true, true, false)
        assertEquals(inside, accepted(CarField.CAPACITY, BAR, 39.99f, 40f, 110f, 110.01f))
        assertEquals(inside, accepted(CarField.FAST_CHARGE, BAR, 29f, 30f, 300f, 301f))
        assertEquals(inside, accepted(CarField.HOME_CHARGE, BAR, 0.9f, 1f, 22f, 22.1f))
        assertEquals(inside, accepted(CarField.RATED_RANGE, BAR, 199f, 200f, 1000f, 1001f))
        assertEquals(inside, accepted(CarField.LOW_PRESSURE, BAR, 1.7f, 1.8f, 2.6f, 2.7f))
        assertEquals(inside, accepted(CarField.LOW_PRESSURE, KPA, 179f, 180f, 260f, 261f))
        assertEquals(inside, accepted(CarField.LOW_PRESSURE, PSI, 25f, 26f, 38f, 39f))
        assertNull(car.edit(CarField.CAPACITY, Float.NaN, BAR))
    }

    @Test
    fun `catalog number typed by hand is not an edit`() {
        val edited = car.with(CarField.CAPACITY, 71.8f)
        assertTrue(edited.isEdited(CarField.CAPACITY))
        assertEquals(car, edited.with(CarField.CAPACITY, 87.04f))
        // 2,1 бар видно как 30 psi.
        assertEquals(30f, car.shown(CarField.LOW_PRESSURE, PSI))
        assertEquals(car, car.with(CarField.LOW_PRESSURE, 30f, PSI))
    }

    @Test
    fun `changing the unit neither makes nor loses an edit`() {
        val edited = car.with(CarField.LOW_PRESSURE, 38f, PSI)
        assertEquals(listOf(2.6f, 262f, 38f), PressureUnit.entries.map { edited.shown(CarField.LOW_PRESSURE, it) })
        assertEquals(edited, edited.with(CarField.LOW_PRESSURE, 38f, PSI))
        assertFalse(car.isEdited(CarField.LOW_PRESSURE))
    }

    @Test
    fun `bars turn into whole kilopascals`() {
        // Иначе колесо с 230 кПа оказалось бы ниже предела 230,00002.
        listOf(1.8f to 180f, 1.9f to 190f, 2.3f to 230f, 2.6f to 260f).forEach { (bar, kpa) ->
            assertEquals(kpa, car.with(CarField.LOW_PRESSURE, bar).specs!!.lowPressureKpa, 0f)
        }
    }

    @Test
    fun `one field is reset alone and choosing a trim resets all`() {
        val edited = car.with(CarField.CAPACITY, 71.8f).with(CarField.HOME_CHARGE, 11f)
        val one = edited.reset(CarField.CAPACITY)
        assertEquals(87.04f, one.specs!!.capacityKwh, 0f)
        assertEquals(11f, one.specs!!.homeChargeKw, 0f)
        assertEquals(car, edited.choose(edited.trimId!!))
    }

    @Test
    fun `unknown car has no numbers`() {
        val none = CarSettings(trimId = null)
        assertNull(none.specs)
        assertNull(none.shown(CarField.CAPACITY, BAR))
        assertNull(none.edit(CarField.CAPACITY, 60f, BAR))
    }

    @Test
    fun `tyre warning follows the edited minimum`() {
        val vehicle = VehicleSettings(car = car.with(CarField.LOW_PRESSURE, 2.4f))
        assertEquals(240f, vehicle.alertThresholds.lowPressureKpa, 0f)
        assertNotNull(vehicle.car.specs)
    }
}
