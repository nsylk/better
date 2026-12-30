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
    private var report: () -> File? = { File(folder.root, "crash.txt") }

    /** Каждый сбой видит новый процесс: общая у них только папка. */
    private fun guard(dir: File = folder.root) = CrashGuard(
        dir = dir,
        system = { _, _ -> outcomes += "system" },
        report = report,
        now = { now },
        restart = { outcomes += "restart" },
    )

    private fun crash(dir: File = folder.root) =
        guard(dir).uncaughtException(Thread.currentThread(), IllegalStateException("проверка"))

    @Test
    fun `single crash restarts quietly and keeps the trace`() {
        crash()
        assertEquals(listOf("restart"), outcomes)
        assertTrue("проверка" in File(folder.root, "crash.txt").readText())
        assertFalse(guard().isLooping())
    }

    @Test
    fun `crash is still quiet when its text has nowhere to go`() {
        report = { null }
        crash()
        report = { File(folder.newFile("busy"), "crash.txt") }
        crash()
        assertEquals(listOf("restart", "restart"), outcomes)
    }

    @Test
    fun `third crash in a row goes to the system`() {
        repeat(3) {
            crash()
            now += 100_000
        }
        assertEquals(listOf("restart", "restart", "system"), outcomes)
        assertTrue(guard().isLooping())
        // Пять минут отсчитываются от последнего сбоя, а не от первого.
        now += CrashGuard.WINDOW_MS - 100_001
        assertTrue(guard().isLooping())
        now += 1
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
