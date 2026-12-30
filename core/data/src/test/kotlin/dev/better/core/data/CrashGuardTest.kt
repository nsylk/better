package dev.better.core.data

import dev.better.core.data.access.CrashGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashGuardTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_000_000_000L
    private val outcomes = mutableListOf<String>()

    /** Каждый сбой видит новый процесс: общая у них только папка. */
    private fun guard(dir: File = folder.root) = CrashGuard(
        dir = dir,
        system = { _, _ -> outcomes += "system" },
        now = { now },
        restart = { outcomes += "restart" },
    )

    private fun crash(dir: File = folder.root) =
        guard(dir).uncaughtException(Thread.currentThread(), IllegalStateException("проверка"))

    @Test
    fun `single crash restarts quietly and keeps the trace`() {
        crash()
        assertEquals(listOf("restart"), outcomes)
        assertTrue("проверка" in File(folder.root, "last.txt").readText())
        assertFalse(guard().isLooping())
    }

    @Test
    fun `third crash in a row goes to the system`() {
        repeat(3) {
            crash()
            now += 10_000
        }
        assertEquals(listOf("restart", "restart", "system"), outcomes)
        assertTrue(guard().isLooping())
        now += CrashGuard.WINDOW_MS
        assertFalse(guard().isLooping())
    }

    @Test
    fun `rare crashes never add up`() {
        repeat(6) {
            crash()
            now += CrashGuard.WINDOW_MS / 2
        }
        assertEquals(List(6) { "restart" }, outcomes)
    }

    @Test
    fun `clock set back does not count old crashes`() {
        repeat(2) { crash() }
        now -= 3_600_000
        crash()
        assertEquals(List(3) { "restart" }, outcomes)
    }

    @Test
    fun `crash that cannot be counted goes to the system`() {
        val notFolder = folder.newFile("busy")
        crash(File(notFolder, "crash"))
        assertEquals(listOf("system"), outcomes)
    }
}
