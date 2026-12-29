package dev.better.core.shell.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AdbKeysTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "adb/key") }

    @Test
    fun `key survives a restart`() {
        val created = AdbKeys.loadOrCreate(file).publicKeyLine()
        assertEquals(created, AdbKeys.loadOrCreate(file).publicKeyLine())
    }

    @Test
    fun `damaged key is replaced`() {
        val created = AdbKeys.loadOrCreate(file).publicKeyLine()
        file.writeText("мусор")
        val replaced = AdbKeys.loadOrCreate(file).publicKeyLine()
        assertNotEquals(created, replaced)
        assertEquals(replaced, AdbKeys.loadOrCreate(file).publicKeyLine())
    }

    /** Ожидаемая строка получена от `adb pubkey` из platform-tools 37 для этого же ключа. */
    @Test
    fun `public key matches the adb tool`() {
        val resource = { name: String -> javaClass.getResource("/adb/$name")!!.readBytes() }
        val expected = resource("test_key.pub").toString(Charsets.US_ASCII).substringBefore(' ')
        assertEquals(expected, AdbKeys.decode(resource("test_key.pk8")).publicKeyLine().substringBefore(' '))
    }
}
