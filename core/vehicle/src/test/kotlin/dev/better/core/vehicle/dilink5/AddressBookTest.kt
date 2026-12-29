package dev.better.core.vehicle.dilink5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressBookTest {

    private fun catalog(name: String): FirmwareCatalog =
        FirmwareCatalog.parse(checkNotNull(javaClass.getResource("/dilink5/$name")).readText())

    private fun FirmwareCatalog.found(): Map<String, Int> =
        AddressBook.symbols.mapNotNull { symbol -> find(symbol)?.let { symbol to it } }.toMap()

    private val songPlus = AddressBook.resolve(catalog("catalog-songplus-dilink3.txt").found())
    private val leopard = AddressBook.resolve(catalog("catalog-leopard3-dilink5.txt").found())

    private fun Map<Signal, List<ResolvedAddress>>.first(signal: Signal) = getValue(signal).first()

    @Test
    fun `on the reference car the catalog confirms known constants`() {
        val moved = leopard.filterValues { variants -> variants.any { it.source == AddressSource.CATALOG && it.isMoved } }
        assertEquals(emptySet<Signal>(), moved.keys)
        assertEquals(SignalAddress(1014, 1246777400, Decode.FLOAT), leopard.first(Signal.SOC).address)
        // Имя говорит об устройстве OTA, но известный адрес читается с устройства кузова.
        assertEquals(1001, leopard.first(Signal.AUX_VOLTS).address.device)
    }

    @Test
    fun `on Song Plus addresses come from its own firmware`() {
        assertEquals(SignalAddress(1014, 1033543720, Decode.FLOAT), songPlus.first(Signal.SOC).address)
        assertEquals(SignalAddress(1001, 315621384, Decode.INT), songPlus.first(Signal.DOOR_FL).address)
        assertTrue(songPlus.first(Signal.DOOR_FL).isMoved)
        // Переехавший адрес принадлежит устройству, которое названо в имени.
        assertEquals(1032, songPlus.first(Signal.AUX_VOLTS).address.device)
    }

    @Test
    fun `missing signals are not replaced with addresses of another car`() {
        assertEquals(emptyList<ResolvedAddress>(), songPlus.getValue(Signal.TRUNK))
        assertEquals(emptyList<ResolvedAddress>(), songPlus.getValue(Signal.REMAIN_KWH))
        assertEquals(emptyList<ResolvedAddress>(), songPlus.getValue(Signal.DRIVER_SEAT_HEAT))
    }

    @Test
    fun `odometer unit depends on the address`() {
        assertEquals(1248.0, leopard.first(Signal.ODOMETER).decode(12480)!!, 0.001)
        assertEquals(12480.0, songPlus.first(Signal.ODOMETER).decode(12480)!!, 0.001)
    }

    @Test
    fun `without a catalog known constants are used and catalog-only signals are absent`() {
        val constants = AddressBook.resolve(null)
        assertEquals(AddressSource.KNOWN_CONSTANT, constants.first(Signal.SOC).source)
        assertEquals(emptyList<ResolvedAddress>(), constants.getValue(Signal.AC_REAR_DEFROST))
    }

    @Test
    fun `stub numbers are not addresses`() {
        val songCatalog = catalog("catalog-songplus-dilink3.txt")
        assertNull(songCatalog.find(WriteAction.WINDOW_FL.symbol))
        assertNotNull(songCatalog.find(WriteAction.WINDOW_FL_CTRL.symbol))
        assertNotNull(songCatalog.find(WriteAction.DRIVER_SEAT_SPARE.symbol))
        assertNull(songCatalog.find(WriteAction.DRIVER_SEAT_SWITCH.symbol))
    }

    /** Имена вложенных классов совпадают с именами SDK: так каталог читается в помощнике. */
    @Suppress("unused")
    private class FakeIds {
        class Ac {
            companion object {
                @JvmField val AC_CYCLE_MODE = 330301460
                const val AC_POWER_STATE = 330301456
            }
        }
        class Broken {
            companion object {
                @JvmField val VALUE: Int = error("сбой инициализации")
            }
        }
    }

    @Test
    fun `catalog is read by reflection and survives a broken class`() {
        val loaded = FirmwareCatalog.load { FakeIds::class.java }!!
        assertEquals(330301460, loaded.find("Ac.AC_CYCLE_MODE"))
        assertEquals(330301456, loaded.find("Ac.AC_POWER_STATE"))
        assertNull(loaded.find("Broken.VALUE"))
        assertNull(FirmwareCatalog.load { null })
    }

    @Test
    fun `flat catalog of old firmware is searched by field name`() {
        val flat = FirmwareCatalog.parse("BYDAutoFeatureIds.AC_CYCLE_MODE=330301460")
        assertEquals(330301460, flat.find("Ac.AC_CYCLE_MODE"))
    }
}
