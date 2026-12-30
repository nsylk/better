package dev.better.core.data

import dev.better.core.data.access.HomeMemory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HomeMemoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val own = "dev.better.launcher"

    /** Каждый вызов — новый процесс: общая только метка на диске. */
    private fun assigned(isRoleHeld: Boolean, home: String?) =
        HomeMemory(File(folder.root, "home/assigned")).isAssigned(isRoleHeld, home, own)

    @Test
    fun `role taken by the system is still ours`() {
        assertTrue(assigned(isRoleHeld = true, home = own))
        // Android 11 после сбоя: роли нет, кнопка открывает выбор.
        assertTrue(assigned(isRoleHeld = false, home = HomeMemory.CHOOSER))
        assertTrue(assigned(isRoleHeld = false, home = null))
    }

    @Test
    fun `launcher never assigned does not ask for the button`() {
        assertFalse(assigned(isRoleHeld = false, home = HomeMemory.CHOOSER))
        assertFalse(assigned(isRoleHeld = false, home = "com.stock"))
    }

    @Test
    fun `choice of the owner is remembered too`() {
        assigned(isRoleHeld = true, home = own)
        assertFalse(assigned(isRoleHeld = false, home = "com.stock"))
        // Штатный экран потом тоже может слететь: это не повод забирать кнопку.
        assertFalse(assigned(isRoleHeld = false, home = HomeMemory.CHOOSER))
        assertTrue(assigned(isRoleHeld = true, home = own))
    }

    @Test
    fun `role without the button stays assigned`() {
        // Android 12 после сбоя.
        assertTrue(assigned(isRoleHeld = true, home = HomeMemory.CHOOSER))
    }
}
