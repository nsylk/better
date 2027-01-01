package dev.better.core.shell.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AllowedNetworksTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "adb/networks") }
    private var boot = 1
    private val networks get() = allowed()
    private fun allowed(outlivesByDefault: Boolean = false) = AllowedNetworks(file, { boot }, outlivesByDefault)
    private val home = listOf("ap home", "net 192.168.1")

    @Test
    fun `network survives a restart of the launcher and its address is not stored`() {
        networks.add(listOf("ap 02:15:b2:00:00:01", "net 10.0.2"))
        assertTrue(networks.contains(listOf("ap 02:15:b2:00:00:01", "net 10.0.2")))
        assertFalse("02:15" in file.readText())
        networks.onAsked(listOf("ap 02:15:b2:00:00:01", "net 10.0.2"))
        assertFalse(networks.contains(listOf("ap 02:15:b2:00:00:01", "net 10.0.2")))
    }

    @Test
    fun `the most exact mark decides`() {
        networks.add(listOf("ap first", "net 172.20.10"))
        assertFalse("другой телефон с теми же адресами", networks.contains(listOf("ap second", "net 172.20.10")))
        assertTrue("геопозиция закрыта, известны только адреса", networks.contains(listOf("net 172.20.10")))
        assertFalse(networks.contains(emptyList()))
    }

    @Test
    fun `old networks give way to new ones`() {
        repeat(200) { networks.add(listOf("ap $it")) }
        assertEquals(64, file.readLines().size)
        assertTrue(networks.contains(listOf("ap 199")))
        assertFalse(networks.contains(listOf("ap 0")))
    }

    /** D48: Android 11 и 12 забывают «Always allow» при каждой перезагрузке. */
    @Test
    fun `permission is trusted only until a reboot`() {
        networks.add(home)
        assertTrue(networks.contains(home))
        boot = 2
        assertFalse(networks.contains(home))
        assertTrue(networks.knows(home))
        networks.onAsked(home)
        networks.add(home)
        assertTrue("разрешили снова", networks.contains(home))
        boot = 3
        assertFalse(networks.contains(home))
    }

    @Test
    fun `machine that did not ask after a reboot is trusted from then on`() {
        networks.add(home)
        networks.add(listOf("ap work"))
        boot = 2
        networks.onNotAsked(home)
        assertTrue("и для других сетей тоже", networks.contains(listOf("ap work")))
        boot = 3
        assertTrue(networks.contains(home))
        // Обновление прошивки вернуло ошибку.
        networks.onAsked(home)
        assertFalse(networks.contains(listOf("ap work")))
    }

    @Test
    fun `silence in the same boot proves nothing`() {
        networks.add(home)
        networks.onNotAsked(home)
        networks.onNotAsked(listOf("ap new"))
        boot = 2
        assertFalse(networks.contains(home))
    }

    @Test
    fun `newer android is trusted until it asks`() {
        allowed(outlivesByDefault = true).add(home)
        boot = 2
        assertTrue(allowed(outlivesByDefault = true).contains(home))
        allowed(outlivesByDefault = true).onAsked(home)
        allowed(outlivesByDefault = true).add(home)
        boot = 3
        assertFalse(allowed(outlivesByDefault = true).contains(home))
    }

    /** Файл прежней сборки: когда разрешили, неизвестно. */
    @Test
    fun `old file is read as allowed before a reboot`() {
        networks.add(home)
        file.writeText(file.readLines().joinToString("\n") { it.substringBefore(' ') })
        assertFalse(networks.contains(home))
        assertTrue(networks.knows(home))
    }
}
