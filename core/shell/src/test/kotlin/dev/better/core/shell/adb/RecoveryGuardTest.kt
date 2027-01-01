package dev.better.core.shell.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RecoveryGuardTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "adb/recovering") }

    /** Лаунчер или машина запустились заново. */
    private fun restarted() = RecoveryGuard(file)

    @Test
    fun `only a cut recovery counts`() {
        assertFalse(restarted().wasCut)
        restarted().run { begin(); end(isRestored = false) }
        assertFalse("не вышло, но ничего не упало", restarted().wasCut)
        restarted().begin()
        assertTrue(restarted().wasCut)
        assertTrue("и после следующей перезагрузки", restarted().wasCut)
    }

    @Test
    fun `cuts in a row add up until a recovery works`() {
        repeat(2) { restarted().begin() }
        assertTrue(restarted().wasCut)
        assertEquals("2", file.readText())
        restarted().run { begin(); end(isRestored = false) }
        assertTrue("неудача счёт не сбрасывает", restarted().wasCut)
        restarted().run { begin(); end(isRestored = true) }
        assertFalse(restarted().wasCut)
    }
}
