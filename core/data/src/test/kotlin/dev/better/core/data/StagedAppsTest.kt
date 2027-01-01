package dev.better.core.data

import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.apps.StagedApps
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StagedAppsTest {

    private fun app(name: String) = InstalledApp(ComponentRef("com.$name", "com.$name.Main"), name, AppCategory.OTHER, 1)
    private val maps = app("maps")
    private val all = listOf(maps, app("radio"), app("video"))
    private val changes = MutableSharedFlow<List<InstalledApp>>()
    private val screen = CompletableDeferred<Unit>()
    private var allReads = 0

    private fun TestScope.staged() = StagedApps(
        scope = backgroundScope,
        io = StandardTestDispatcher(testScheduler),
        readFew = { listOf(maps) },
        readAll = changes.onSubscription { allReads++; emit(all) },
        awaitTurn = { screen.await() },
    )

    @Test
    fun `slots and players are known before the full list`() = runTest {
        val apps = staged()
        assertNull(apps.known.value)
        runCurrent()
        assertEquals(listOf(maps), apps.known.value)
        advanceTimeBy(60_000)
        assertNull("список ждёт экрана", apps.all.value)
        assertEquals(0, allReads)

        screen.complete(Unit)
        runCurrent()
        assertEquals(all, apps.all.value)
        assertEquals(all, apps.known.value)
    }

    @Test
    fun `removed app leaves both lists`() = runTest {
        val apps = staged()
        screen.complete(Unit)
        runCurrent()
        changes.emit(all.drop(1))
        runCurrent()
        assertEquals(all.drop(1), apps.all.value)
        assertEquals(all.drop(1), apps.known.value)
    }
}
