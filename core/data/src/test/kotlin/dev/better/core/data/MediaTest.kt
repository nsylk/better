package dev.better.core.data

import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.media.DefaultMediaRepository
import dev.better.core.data.media.MediaFailure
import dev.better.core.data.media.MediaProgress
import dev.better.core.data.media.MediaState
import dev.better.core.data.media.PlayerSession
import dev.better.core.data.media.PlayerSessions
import dev.better.core.data.media.VisiblePlayers
import dev.better.core.data.media.WindowlessPlayer
import dev.better.core.pip.HiddenApps
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Плееры ведут себя как настоящие: сессия появляется не сразу, часть замолкает без экрана. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaTest {

    private class FakePlayer(
        val name: String,
        /** Сессия видна только после первого «играть». */
        val isShy: Boolean = false,
        /** Без видимого экрана музыка прерывается. */
        val needsScreen: Boolean = false,
        val answers: Boolean = true,
    ) {
        var isOpen = false
        var isPlaying = false
        var hasPlayed = false
    }

    private val youtube = "com.youtube.music"
    private val yandex = "ru.yandex.music"

    private inner class World(private val test: TestScope, vararg players: FakePlayer) : PlayerSessions, HiddenApps, VisiblePlayers {
        val all = players.associateBy { it.name }
        val log = mutableListOf<String>()
        var hasChannel = true
        var isScreenOn = false
        val remembered = mutableSetOf<String>()
        override val sessions = MutableStateFlow<List<PlayerSession>?>(emptyList())

        fun publish() {
            sessions.value = all.values.filter { it.isOpen && (!it.isShy || it.hasPlayed) }.map(::Session)
        }

        fun set(player: FakePlayer, isPlaying: Boolean) {
            if (isPlaying && !player.answers) return
            // Аудиофокус один: второй плеер замолкает.
            if (isPlaying) all.values.forEach { it.isPlaying = false }
            player.isPlaying = isPlaying
            player.hasPlayed = player.hasPlayed || isPlaying
            publish()
        }

        inner class Session(private val player: FakePlayer) : PlayerSession {
            override val packageName = player.name
            override val isPlaying = player.isPlaying
            override fun describe() = MediaState.Active(packageName, "Трек", null, null, isPlaying, true, true)
            override fun play() = set(player, true)
            override fun pause() = set(player, false)
            override fun next() { log += "next $packageName" }
            override fun previous() { log += "previous $packageName" }
            override fun seekTo(positionMs: Long) { log += "seek $packageName $positionMs" }
        }

        override fun pressPlay(packageName: String): Boolean {
            log += "press $packageName"
            all[packageName]?.takeIf { it.isOpen }?.let { set(it, true) }
            return true
        }

        override suspend fun open(app: ComponentRef): Boolean {
            if (!hasChannel) return false
            log += "open ${app.packageName}"
            isScreenOn = true
            test.backgroundScope.launch {
                kotlinx.coroutines.delay(2_000)
                all.getValue(app.packageName).isOpen = true
                publish()
            }
            return true
        }

        override fun setVisible(isVisible: Boolean) {
            isScreenOn = isVisible
            if (!isVisible) all.values.filter { it.needsScreen && it.isPlaying }.forEach { set(it, false) }
        }

        override suspend fun moveToMain(packageName: String) = true
        override suspend fun release() { log += "release" }
        override fun contains(packageName: String) = packageName in remembered
        override fun add(packageName: String) { remembered += packageName }
    }

    private val selected = MutableStateFlow<String?>(null)
    private val inSlot = mutableSetOf<String>()

    private fun app(name: String, category: AppCategory = AppCategory.MUSIC) =
        InstalledApp(ComponentRef(name, "$name.Main"), name, category, 1)

    private fun TestScope.repository(world: World) = DefaultMediaRepository(
        scope = backgroundScope,
        sessions = world,
        windowless = WindowlessPlayer(world, world, world),
        needsScreen = world,
        installed = MutableStateFlow(listOf(app("com.maps", AppCategory.MAPS), app(youtube), app(yandex))),
        selected = selected,
        persistSelected = { selected.value = it },
        isInSlot = { it in inSlot },
    )

    private fun test(block: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { block() }

    @Test
    fun `play starts the player without a window and turns the display off`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        assertEquals(MediaState.Idle(youtube), media.state.value)
        media.playPause()
        assertEquals(MediaState.Starting(youtube), media.state.value)
        advanceTimeBy(3_000)
        assertTrue((media.state.value as MediaState.Active).isPlaying)
        advanceTimeBy(10_000)
        assertFalse(world.isScreenOn)
        assertTrue((media.state.value as MediaState.Active).isPlaying)
        assertTrue(world.remembered.isEmpty())
    }

    @Test
    fun `player that hides its session is started with a key`() = test {
        val world = World(this, FakePlayer(youtube, isShy = true))
        val media = repository(world)
        media.playPause()
        advanceTimeBy(30_000)
        assertEquals(listOf("open $youtube", "press $youtube"), world.log)
        assertTrue((media.state.value as MediaState.Active).isPlaying)
        assertFalse(world.isScreenOn)
    }

    @Test
    fun `player that falls silent without a screen keeps it`() = test {
        val world = World(this, FakePlayer(youtube, needsScreen = true))
        val media = repository(world)
        media.playPause()
        advanceTimeBy(40_000)
        assertEquals(setOf(youtube), world.remembered)
        assertTrue(world.isScreenOn)
        assertTrue((media.state.value as MediaState.Active).isPlaying)

        // На паузе экран ему не нужен, а перед музыкой он снова включается.
        media.playPause()
        assertFalse((media.state.value as MediaState.Active).isPlaying)
    }

    @Test
    fun `failures are explained`() = test {
        val world = World(this, FakePlayer(youtube, answers = false))
        val media = repository(world)
        world.hasChannel = false
        media.playPause()
        assertEquals(MediaState.Failed(youtube, MediaFailure.NO_CHANNEL), media.state.value)

        world.hasChannel = true
        media.playPause()
        assertEquals(MediaState.Starting(youtube), media.state.value)
        advanceTimeBy(60_000)
        assertEquals(MediaState.Failed(youtube, MediaFailure.NO_ANSWER), media.state.value)
        assertFalse(world.isScreenOn)
    }

    @Test
    fun `second tap while starting cancels the start`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        media.playPause()
        advanceTimeBy(500)
        media.playPause()
        advanceTimeBy(30_000)
        assertFalse(world.isScreenOn)
        assertFalse(world.all.getValue(youtube).isPlaying)
        assertFalse((media.state.value as MediaState.Active).isPlaying)
    }

    @Test
    fun `playing source wins until the owner chooses`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.all.values.forEach { it.isOpen = true }
        world.set(world.all.getValue(yandex), true)
        assertEquals(yandex, (media.state.value as MediaState.Active).packageName)

        media.select(youtube)
        assertEquals(youtube, (media.state.value as MediaState.Active).packageName)
        assertEquals(listOf(true to false, false to true), media.players.value.map { it.isSelected to it.isPlaying })
        // Выбор сам по себе ничего не переключает.
        assertTrue(world.all.getValue(yandex).isPlaying)
        media.playPause()
        assertTrue(world.all.getValue(youtube).isPlaying)
        assertFalse(world.all.getValue(yandex).isPlaying)
        media.next()
        media.seekTo(5_000)
        assertEquals(listOf("next $youtube", "seek $youtube 5000"), world.log)

        media.select(null)
        assertEquals(youtube, (media.state.value as MediaState.Active).packageName)
    }

    @Test
    fun `chosen player that is closed is offered, not replaced`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.all.getValue(youtube).isOpen = true
        world.publish()
        media.select(yandex)
        assertEquals(MediaState.Idle(yandex), media.state.value)
    }

    @Test
    fun `player in a slot keeps its window`() = test {
        val world = World(this, FakePlayer(youtube, isShy = true))
        val media = repository(world)
        world.all.getValue(youtube).isOpen = true
        inSlot += youtube
        media.playPause()
        assertEquals(listOf("press $youtube"), world.log)
        assertTrue(world.all.getValue(youtube).isPlaying)
    }

    @Test
    fun `slot hands over players only`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        assertFalse(media.adopt(ComponentRef("com.maps", "Main")))
        assertTrue(media.adopt(ComponentRef(youtube, "Main")))
        advanceTimeBy(20_000)
        assertFalse(world.isScreenOn)
        assertTrue(media.isHidden(youtube))
    }

    @Test
    fun `after sleep the player is ready and silent`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        media.prepare()
        advanceTimeBy(20_000)
        assertFalse((media.state.value as MediaState.Active).isPlaying)
        assertFalse(world.isScreenOn)

        media.onWidgetRemoved()
        assertEquals("release", world.log.last())
        assertFalse(media.isHidden(youtube))
    }

    @Test
    fun `tap during the preparation starts the music`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        media.prepare()
        advanceTimeBy(500)
        media.playPause()
        advanceTimeBy(30_000)
        assertTrue((media.state.value as MediaState.Active).isPlaying)
    }

    @Test
    fun `no access is told apart from silence`() = test {
        val world = World(this, FakePlayer(youtube))
        world.sessions.value = null
        val media = repository(world)
        assertEquals(MediaState.NoAccess, media.state.value)
        media.playPause()
        assertTrue(media.players.value.none { it.isReady })
    }

    @Test
    fun `position moves between reports`() {
        val playing = MediaProgress(positionMs = 10_000, durationMs = 60_000, speed = 1f, atElapsedMs = 1_000)
        assertEquals(15_000, playing.positionAt(6_000))
        assertEquals(60_000, playing.positionAt(600_000))
        assertEquals(10_000, playing.copy(speed = 0f).positionAt(6_000))
        assertNull(playing.copy(durationMs = null).durationMs)
    }
}
