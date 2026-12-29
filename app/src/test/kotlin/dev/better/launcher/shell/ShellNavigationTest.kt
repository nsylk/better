package dev.better.launcher.shell

import dev.better.core.data.settings.VehicleTab
import dev.better.core.pip.SlotId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShellNavigationTest {

    private val desktop = ShellNavigation()

    @Test
    fun `second tap on the same menu button closes the page`() {
        val open = desktop.togglePage(SidePage.CHARGE)
        assertEquals(SidePage.CHARGE, open.page)
        assertNull(open.togglePage(SidePage.CHARGE).page)
    }

    @Test
    fun `another page replaces the content`() {
        val open = desktop.togglePage(SidePage.CHARGE).togglePage(SidePage.WEATHER)
        assertEquals(SidePage.WEATHER, open.page)
    }

    @Test
    fun `page and panel are never open together`() {
        val apps = desktop.togglePage(SidePage.VEHICLE).toggleApps()
        assertNull(apps.page)
        assertEquals(Panel.Apps(), apps.panel)
        val page = apps.togglePage(SidePage.STATIONS)
        assertNull(page.panel)
        assertEquals(SidePage.STATIONS, page.page)
    }

    @Test
    fun `opening a page hides slot controls and networks`() {
        val busy = desktop.toggleNetworks().showControls(SlotId.A)
        assertEquals(false, busy.networksOpen)
        assertNull(busy.togglePage(SidePage.CHARGE).controls)
    }

    @Test
    fun `back closes one level at a time`() {
        val shortcutMenu = desktop.copy(panel = Panel.Apps(menu = AppsMenu.Shortcut("music")))
        val apps = shortcutMenu.back()
        assertEquals(Panel.Apps(), apps?.panel)
        assertEquals(desktop, apps?.back())
        assertNull(apps?.back()?.back())
    }

    @Test
    fun `back leaves the picker before it leaves settings`() {
        val picker = desktop.openPicker(SlotId.B)
        val settings = picker.back()
        assertEquals(Panel.Settings(SettingsSection.SLOTS), settings?.panel)
        assertNull(settings?.back()?.panel)
    }

    @Test
    fun `back hides controls last`() {
        assertEquals(desktop, desktop.showControls(SlotId.B).back())
    }

    @Test
    fun `home closes everything but remembers the vehicle tab`() {
        val busy = desktop.togglePage(SidePage.VEHICLE).selectVehicleTab(VehicleTab.TRIP)
        assertEquals(ShellNavigation(vehicleTab = VehicleTab.TRIP), busy.home())
        assertEquals(VehicleTab.TRIP, busy.togglePage(SidePage.CHARGE).togglePage(SidePage.VEHICLE).vehicleTab)
    }
}
