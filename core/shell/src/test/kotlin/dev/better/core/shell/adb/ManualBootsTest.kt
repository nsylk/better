package dev.better.core.shell.adb

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ManualBootsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "adb/boots") }
    private var boot = 1

    /** Лаунчер каждый раз запускается заново. */
    private fun connect(byOwner: Boolean): Int = ManualBoots(file) { boot }.run {
        onConnected(byOwner)
        count.value
    }

    @Test
    fun `boots in a row that needed the button are counted`() {
        assertEquals(1, connect(byOwner = true))
        boot++
        assertEquals(2, connect(byOwner = true))
        assertEquals("счёт переживает перезапуск", 2, ManualBoots(file) { boot }.count.value)
        boot++
        assertEquals("вернулся сам", 0, connect(byOwner = false))
        boot++
        assertEquals(1, connect(byOwner = true))
    }

    @Test
    fun `first connection of a boot decides`() {
        connect(byOwner = true)
        assertEquals("лаунчер перезапустился, порт уже открыт", 1, connect(byOwner = false))
        boot++
        connect(byOwner = false)
        assertEquals("владелец нажал после обрыва", 0, connect(byOwner = true))
    }

    @Test
    fun `boot without the channel is skipped`() {
        connect(byOwner = true)
        boot += 3
        assertEquals(2, connect(byOwner = true))
    }

    @Test
    fun `damaged file starts from zero`() {
        file.parentFile!!.mkdirs()
        file.writeText("мусор")
        assertEquals(1, connect(byOwner = true))
    }
}
