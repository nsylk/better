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
    private val networks get() = AllowedNetworks(file)

    @Test
    fun `network survives a restart and its address is not stored`() {
        networks.add(listOf("ap 02:15:b2:00:00:01", "net 10.0.2"))
        assertTrue(networks.contains(listOf("ap 02:15:b2:00:00:01", "net 10.0.2")))
        assertFalse("02:15" in file.readText())
        networks.remove(listOf("ap 02:15:b2:00:00:01", "net 10.0.2"))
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
}
