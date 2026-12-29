package dev.better.launcher.menu

import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSettings
import dev.better.launcher.menu.MenuLayout.Networks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuLayoutTest {

    private val default = MenuSettings().enabledItems

    @Test
    fun `default menu fills the work area exactly`() {
        val layout = MenuLayout.of(default, WORK_HEIGHT)
        assertEquals(WORK_HEIGHT, layout.heightDp)
        assertEquals(Networks.SEPARATE, layout.networks)
        assertEquals(listOf(MenuItem.VEHICLE, MenuItem.STATIONS), layout.sections)
    }

    @Test
    fun `third section collapses networks`() {
        val layout = MenuLayout.of(default + MenuItem.CAMERAS, WORK_HEIGHT)
        assertEquals(Networks.COLLAPSED, layout.networks)
        assertEquals(3, layout.sections.size)
        assertEquals(WORK_HEIGHT, layout.heightDp)
    }

    @Test
    fun `third section keeps separate networks when weather is off`() {
        val layout = MenuLayout.of(default - MenuItem.WEATHER + MenuItem.PHONE, WORK_HEIGHT)
        assertEquals(Networks.COLLAPSED, layout.networks)
        assertFalse(layout.showWeather)
    }

    @Test
    fun `fourth section never fits`() {
        val layout = MenuLayout.of(default + MenuItem.CAMERAS + MenuItem.PHONE, WORK_HEIGHT)
        assertEquals(listOf(MenuItem.VEHICLE, MenuItem.STATIONS, MenuItem.CAMERAS), layout.sections)
    }

    @Test
    fun `short window drops weather first and keeps the system capsule`() {
        val layout = MenuLayout.of(default, 540)
        assertFalse(layout.showWeather)
        assertTrue(layout.showCharge)
        assertEquals(Networks.COLLAPSED, layout.networks)
        assertTrue(layout.heightDp <= 540)
    }

    @Test
    fun `sections follow the order from settings`() {
        val layout = MenuLayout.of(listOf(MenuItem.CLOCK, MenuItem.STATIONS, MenuItem.VEHICLE), WORK_HEIGHT)
        assertEquals(listOf(MenuItem.STATIONS, MenuItem.VEHICLE), layout.sections)
        assertEquals(Networks.HIDDEN, layout.networks)
        assertFalse(layout.showCharge)
    }

    @Test
    fun `capsules follow the order from settings`() {
        val reordered = listOf(
            MenuItem.CLOCK, MenuItem.CHARGE, MenuItem.WEATHER, MenuItem.VEHICLE, MenuItem.CONNECTIVITY, MenuItem.STATIONS,
        )
        val layout = MenuLayout.of(reordered, WORK_HEIGHT)
        assertTrue(layout.chargeFirst)
        assertTrue(layout.sectionsFirst)
        // Капсула состояния 200, разделы 132 и два промежутка по 12.
        assertEquals(356, layout.networksTopDp)
        assertEquals(212, MenuLayout.of(default, WORK_HEIGHT).networksTopDp)
    }

    private companion object {
        const val WORK_HEIGHT = 632
    }
}
