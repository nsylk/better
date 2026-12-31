package dev.better.core.data

import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.media.ArtworkLoader
import dev.better.core.data.media.DefaultMediaRepository
import dev.better.core.data.media.MediaProgress
import dev.better.core.data.media.MediaRepository
import dev.better.core.data.media.MediaScene
import dev.better.core.data.media.MediaState
import dev.better.core.data.media.MockMediaRepository
import dev.better.core.data.media.MusicWidgetKeeper
import dev.better.core.data.media.PlayerSession
import dev.better.core.data.media.PlayerSessions
import dev.better.core.data.media.PlayerSurroundings
import dev.better.core.data.media.PlayingMemory
import dev.better.core.data.media.VisiblePlayers
import dev.better.core.data.media.WindowlessPlayer
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.pip.HiddenApps
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotsConfig
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellState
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Плееры ведут себя как настоящие: сессия появляется не сразу, часть замолкает без экрана. */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaTest {

    private class FakePlayer(
        val name: String,
        /** Сессия видна только после первого «играть». */
        val isShy: Boolean = false,
        /** Без видимого экрана музыка прерывается. */
        val needsScreen: Boolean = false,
        var answers: Boolean = true,
        val hasTrack: Boolean = true,
    ) {
        var isOpen = false
        var isPlaying = false
        var hasPlayed = false
        var startedAtMs = 0L

        /** Через сколько плеер выполняет команду. До этого экран видит прежнее состояние. */
        var lagMs = 0L

        /** Открыт на весь экран: скрытый дисплей его больше не касается. */
        var hasMoved = false
    }

    private val youtube = "com.google.android.apps.youtube.music"
    private val yandex = "ru.yandex.music"

    private inner class World(private val test: TestScope, vararg players: FakePlayer) : PlayerSessions, HiddenApps, VisiblePlayers {
        val all = players.associateBy { it.name }
        val log = mutableListOf<String>()
        var hasChannel = true
        var isScreenOn = false
        val remembered = mutableSetOf<String>()

        /** Аудиофокус общий: новый плеер обрывает прежний. */
        var sharesFocus = true
        var ignoredPlays = 0

        /** Через сколько прежний плеер сообщает, что звук у него забрали. */
        var focusLagMs = 0L
        var opensInMs = 2_000L

        /** Сколько помощник отвечает на запуск. */
        var openTakesMs = 0L
        override val sessions = MutableStateFlow<List<PlayerSession>?>(emptyList())
        override val isRead = MutableStateFlow(true)

        /** Лаунчер занят: видит только то, что осталось, когда освободится. */
        var isBusy = false
            set(value) {
                field = value
                publish()
            }

        fun publish() {
            if (isBusy) return
            sessions.value = all.values.filter { it.isOpen && (!it.isShy || it.hasPlayed) }.map(::Session)
        }

        fun set(player: FakePlayer, isPlaying: Boolean) {
            if (isPlaying && (!player.answers || player.needsScreen && !isScreenOn)) return
            if (isPlaying && ignoredPlays-- > 0) return
            if (isPlaying && sharesFocus) loseFocus(all.values.filter { it !== player && it.isPlaying })
            if (isPlaying && !player.isPlaying) player.startedAtMs = tick()
            player.isPlaying = isPlaying
            player.hasPlayed = player.hasPlayed || isPlaying
            publish()
        }

        /** Трек этого плеера, каким его видит экран сейчас. */
        fun track(name: String) = Session(all.getValue(name)).describe()

        private var lastTick = 0L

        /** Два события в одну миллисекунду всё равно идут по порядку. */
        private fun tick(): Long = maxOf(test.testScheduler.currentTime, lastTick + 1).also { lastTick = it }

        private fun loseFocus(losers: List<FakePlayer>) {
            if (focusLagMs == 0L) return losers.forEach { it.isPlaying = false }
            test.backgroundScope.launch {
                kotlinx.coroutines.delay(focusLagMs)
                losers.forEach { it.isPlaying = false }
                publish()
            }
        }

        private fun later(player: FakePlayer, command: () -> Unit) {
            if (player.lagMs == 0L) return command()
            test.backgroundScope.launch {
                kotlinx.coroutines.delay(player.lagMs)
                command()
            }
        }

        inner class Session(private val player: FakePlayer) : PlayerSession {
            override val packageName = player.name
            override val isPlaying = player.isPlaying
            override val startedAtMs = player.startedAtMs
            override val hasTrack = player.hasTrack
            override fun describe() = MediaState.Active(packageName, "Трек", null, null, isPlaying, true, true)
            override fun play() = later(player) { set(player, true) }
            override fun pause() {
                if (!player.isPlaying) log += "pause $packageName"
                later(player) { set(player, false) }
            }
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
                kotlinx.coroutines.delay(opensInMs)
                all.getValue(app.packageName).isOpen = true
                publish()
            }
            kotlinx.coroutines.delay(openTakesMs)
            return true
        }

        override fun setVisible(isVisible: Boolean) {
            isScreenOn = isVisible
            if (!isVisible) all.values.filter { it.needsScreen && it.isPlaying && !it.hasMoved }.forEach { set(it, false) }
        }

        override suspend fun moveToMain(packageName: String) = true
        override suspend fun release() { log += "release" }
        override fun contains(packageName: String) = packageName in remembered
        override fun add(packageName: String) { remembered += packageName }
    }

    @get:Rule
    val folder = TemporaryFolder()

    private val selected = MutableStateFlow<String?>(null)
    private val inSlot = mutableSetOf<String>()
    private val hasWidget = MutableStateFlow(true)
    private val hasChannel = MutableStateFlow<Boolean?>(true)
    private val opened = mutableListOf<String>()
    private val allowed = mutableListOf<String>()
    private val installed = MutableStateFlow<List<InstalledApp>?>(
        listOf(app("com.maps", AppCategory.MAPS), app(youtube), app(yandex), app("com.spotify.music")),
    )

    private fun app(name: String, category: AppCategory = AppCategory.MUSIC) =
        InstalledApp(ComponentRef(name, "$name.Main"), name, category, 1)

    private fun TestScope.repository(world: World) = DefaultMediaRepository(
        scope = backgroundScope,
        sessions = world,
        windowless = WindowlessPlayer(world, world, world),
        needsScreen = world,
        memory = PlayingMemory(backgroundScope, File(folder.root, "playing")),
        around = object : PlayerSurroundings {
            override val installed = this@MediaTest.installed
            override val hasWidget = this@MediaTest.hasWidget
            override val hasChannel = this@MediaTest.hasChannel
            override fun isInSlot(packageName: String) = packageName in inSlot
            override suspend fun allowService(packageName: String) {
                allowed += packageName
            }

            override fun openFullScreen(app: ComponentRef) {
                opened += app.packageName
            }
        },
        selected = selected,
        persistSelected = { selected.value = it },
        elapsedMs = { testScheduler.currentTime },
    )

    private fun test(block: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { block() }

    private val MediaRepository.active get() = state.value as MediaState.Active

    private fun World.openAll() {
        all.values.forEach { it.isOpen = true }
        publish()
    }

    @Test
    fun `play starts the player without a window and turns the display off`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        assertEquals(MediaState.Idle(youtube), media.state.value)
        media.playPause()
        assertEquals(MediaState.Starting(youtube), media.state.value)
        advanceTimeBy(3_000)
        assertTrue(media.active.isPlaying)
        advanceTimeBy(10_000)
        assertFalse(world.isScreenOn)
        assertTrue(media.active.isPlaying)
        assertTrue(world.remembered.isEmpty())
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `player that hides its session is started with a key`() = test {
        val world = World(this, FakePlayer(youtube, isShy = true))
        val media = repository(world)
        media.playPause()
        advanceTimeBy(30_000)
        assertEquals(listOf("open $youtube", "press $youtube"), world.log)
        assertTrue(media.active.isPlaying)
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
        assertTrue(media.active.isPlaying)
        media.playPause()
        assertFalse(media.active.isPlaying)
    }

    @Test
    fun `player that needs a screen gets it before it plays`() = test {
        val world = World(this, FakePlayer(youtube, needsScreen = true))
        world.remembered += youtube
        val media = repository(world)
        media.prepare(resume = false)
        advanceTimeBy(20_000)
        assertFalse(world.isScreenOn)
        media.playPause()
        assertTrue(media.active.isPlaying)
        assertTrue(world.isScreenOn)
        // Поднимать заново не понадобилось.
        assertEquals(listOf("open $youtube"), world.log)
    }

    @Test
    fun `player that does not answer is named and never covers the map`() = test {
        val world = World(this, FakePlayer(youtube, answers = false), FakePlayer(yandex))
        val media = repository(world)
        media.playPause()
        advanceTimeBy(60_000)
        assertEquals(MediaState.Failed(youtube), media.state.value)
        assertFalse(world.isScreenOn)
        assertTrue(opened.isEmpty())
        // Держится до следующей попытки или до музыки.
        media.select(yandex)
        assertEquals(MediaState.Starting(yandex), media.state.value)
        advanceTimeBy(20_000)
        assertTrue(media.active.isPlaying)
        media.playPause()
        assertFalse(media.active.isPlaying)
    }

    @Test
    fun `first source goes on if the second does not answer`() = test {
        val world = World(this, FakePlayer(youtube, isShy = true), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(30_000)
        assertTrue(media.active.isPlaying)

        media.select(yandex)
        assertFalse(world.all.getValue(youtube).isPlaying)
        assertEquals(yandex, (media.state.value as MediaState.Starting).packageName)
        advanceTimeBy(60_000)
        assertTrue(world.all.getValue(youtube).isPlaying)
        val failed = media.state.value as MediaState.Failed
        assertEquals(yandex, failed.packageName)
        assertEquals(youtube, failed.returned?.packageName)
        assertEquals(true, failed.returned?.isPlaying)
        assertEquals(listOf(true, false), media.players.value.map { it.isPlaying })
        assertFalse(world.isScreenOn)
        assertTrue(opened.isEmpty())
        assertEquals(youtube, selected.value)

        // Кнопки управляют первым, касание его строки показывает трек.
        media.playPause()
        assertFalse(world.all.getValue(youtube).isPlaying)
        media.playPause()
        assertTrue(media.active.isPlaying)
        assertEquals(youtube, media.active.packageName)
    }

    @Test
    fun `touching the first source closes the failure without a break in the music`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(60_000)
        assertTrue(media.state.value is MediaState.Failed)
        media.select(youtube)
        assertTrue(media.active.isPlaying)
        assertEquals(youtube, media.active.packageName)
    }

    @Test
    fun `first source that needs a screen returns with it`() = test {
        val world = World(this, FakePlayer(youtube, needsScreen = true), FakePlayer(yandex, answers = false))
        world.remembered += youtube
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(60_000)
        assertTrue(world.all.getValue(youtube).isPlaying)
        assertTrue(world.isScreenOn)
        assertEquals("open $youtube", world.log.last())
    }

    @Test
    fun `second source that answers late takes the music over`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(60_000)
        world.all.getValue(yandex).answers = true
        world.set(world.all.getValue(yandex), true)
        assertEquals(yandex, media.active.packageName)
        assertFalse(world.all.getValue(youtube).isPlaying)
    }

    @Test
    fun `track of the first source stays while the second one starts`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        val seen = mutableListOf<MediaState>()
        backgroundScope.launch { media.state.collect { seen += it } }
        media.select(yandex)
        assertEquals(MediaState.Starting(yandex, world.track(youtube)), media.state.value)
        media.next()
        media.seekTo(7_000)
        assertEquals(listOf("next $youtube", "seek $youtube 7000"), world.log.takeLast(2))
        advanceTimeBy(20_000)
        assertEquals(yandex, media.active.packageName)
        // Между треками ничего не мелькнуло.
        assertEquals(listOf(true, true, true), listOf(seen.first() is MediaState.Active, seen.last() is MediaState.Active, seen.drop(1).dropLast(1).all { it is MediaState.Starting }))
    }

    /** Второй ответил сразу после предела, а «играть» первому уже ушло и выполнится позже. */
    private fun TestScope.answerDuringReturn(lagMs: Long): Pair<World, MediaRepository> {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(1_000)
        world.all.getValue(youtube).lagMs = lagMs
        while (media.state.value !is MediaState.Failed) advanceTimeBy(100)
        advanceTimeBy(500)
        world.all.getValue(yandex).answers = true
        world.set(world.all.getValue(yandex), true)
        return world to media
    }

    @Test
    fun `driver's choice wins when both sources answer at once`() = test {
        val (world, media) = answerDuringReturn(lagMs = 2_000)
        assertEquals(yandex, media.active.packageName)
        advanceTimeBy(60_000)
        assertEquals(yandex, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertFalse(world.all.getValue(youtube).isPlaying)
        assertEquals(yandex, selected.value)
    }

    @Test
    fun `busy launcher learns that the second source answered in time`() = test {
        // Журнал тестировщика, D33: ответ второго, возврат первого и потеря звука видны одним снимком.
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.openAll()
        media.playPause()
        world.all.getValue(yandex).answers = false
        media.select(yandex)
        advanceTimeBy(1_000)
        world.isBusy = true
        world.all.getValue(yandex).answers = true
        world.set(world.all.getValue(yandex), true)
        advanceTimeBy(30_000)
        assertTrue(world.all.getValue(youtube).isPlaying)
        world.isBusy = false
        advanceTimeBy(60_000)
        assertEquals(yandex, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertFalse(world.all.getValue(youtube).isPlaying)
    }

    @Test
    fun `chosen source goes on even if the late one was heard only by the system`() = test {
        val (world, media) = answerDuringReturn(lagMs = 60_000)
        advanceTimeBy(1_000)
        world.isBusy = true
        world.set(world.all.getValue(youtube), true)
        world.set(world.all.getValue(youtube), false)
        world.isBusy = false
        advanceTimeBy(5_000)
        assertEquals(yandex, media.active.packageName)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `pause from the wheel stays a pause right after the switch`() = test {
        val (world, media) = answerDuringReturn(lagMs = 60_000)
        advanceTimeBy(1_000)
        world.set(world.all.getValue(yandex), false)
        advanceTimeBy(30_000)
        assertTrue(world.all.values.none { it.isPlaying })
        assertFalse(media.active.isPlaying)
    }

    @Test
    fun `first source gets one play while the second may still answer`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        world.log.clear()
        media.select(yandex)
        world.all.getValue(youtube).lagMs = 5_000
        advanceTimeBy(60_000)
        assertTrue(world.all.getValue(youtube).isPlaying)
        assertFalse("press $youtube" in world.log)
        assertFalse("open $youtube" in world.log)
    }

    @Test
    fun `player interrupted by another one is not taken for one that needs a screen`() = test {
        val spotify = "com.spotify.music"
        val world = World(this, FakePlayer(youtube), FakePlayer(spotify))
        hasWidget.value = false
        world.openAll()
        world.set(world.all.getValue(youtube), true)
        val media = repository(world)
        // Слот отдан виджетам, а чужой плеер перебивает как раз тогда, когда гаснет скрытый дисплей.
        assertTrue(media.adopt(ComponentRef(youtube, "Main")))
        repeat(8) {
            advanceTimeBy(1_100)
            world.set(world.all.getValue(spotify), true)
        }
        advanceTimeBy(20_000)
        assertTrue(world.remembered.isEmpty())
    }

    @Test
    fun `several commands to the first source are still in its queue`() = test {
        // Первая попытка не успела за 2,5 с, ушла вторая: в очереди два «играть».
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(1_000)
        world.all.getValue(youtube).lagMs = 4_000
        while (media.state.value !is MediaState.Failed) advanceTimeBy(100)
        advanceTimeBy(4_200)
        world.all.getValue(yandex).answers = true
        world.set(world.all.getValue(yandex), true)
        advanceTimeBy(60_000)
        assertEquals(yandex, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertFalse(world.all.getValue(youtube).isPlaying)
    }

    @Test
    fun `cancelled start shows the first source on pause`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(500)
        media.select(yandex)
        assertEquals(world.track(youtube), media.state.value)
        advanceTimeBy(60_000)
        assertEquals(world.track(youtube), media.state.value)
        assertTrue(world.all.values.none { it.isPlaying })
        assertEquals(youtube, selected.value)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `player that was already open does not start after the cancel`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.openAll()
        media.playPause()
        assertTrue(media.active.isPlaying)
        world.ignoredPlays = 1
        media.select(yandex)
        media.select(yandex)
        assertEquals("pause $yandex", world.log.last())
        advanceTimeBy(60_000)
        assertEquals(world.track(youtube), media.state.value)
        assertTrue(world.all.values.none { it.isPlaying })
    }

    @Test
    fun `play during the switch goes on with the first source`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(500)
        media.playPause()
        advanceTimeBy(60_000)
        assertEquals(youtube, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertFalse(world.all.getValue(yandex).isPlaying)
        assertFalse(world.isScreenOn)
    }

    @Test
    fun `source covered by the other one is allowed to come back`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        // Верхнему плееру разрешение не нужно, кнопка отвечает без задержки.
        media.playPause()
        media.playPause()
        assertTrue(media.active.isPlaying)
        assertTrue(allowed.isEmpty())

        media.select(yandex)
        advanceTimeBy(20_000)
        // Прежнему разрешение нужно заранее: вернуться к нему могут в любой момент.
        assertEquals(listOf(youtube), allowed)
        media.select(youtube)
        assertEquals(youtube, allowed.last())
        assertEquals(youtube, media.active.packageName)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `start cancelled halfway may have covered the first source already`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        world.openTakesMs = 5_000
        media.select(yandex)
        advanceTimeBy(3_000)
        media.playPause()
        advanceTimeBy(1_000)
        // Второй раз перед «играть»: отменённый запуск мог успеть накрыть его.
        assertEquals(listOf(youtube, youtube), allowed)
        assertEquals(youtube, media.active.packageName)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `play works even before the first source confirms its pause`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        world.all.getValue(youtube).lagMs = 3_000
        media.select(yandex)
        advanceTimeBy(1_600)
        media.playPause()
        advanceTimeBy(60_000)
        assertEquals(youtube, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertEquals(youtube, selected.value)
    }

    @Test
    fun `dismissed source that wakes up late does not stop the first one`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.openAll()
        media.playPause()
        world.all.getValue(yandex).lagMs = 6_000
        media.select(yandex)
        advanceTimeBy(1_000)
        val seen = mutableListOf<MediaState>()
        backgroundScope.launch { media.state.collect { seen += it } }
        media.playPause()
        assertTrue(media.active.isPlaying)
        advanceTimeBy(60_000)
        assertEquals(youtube, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertFalse(world.all.getValue(yandex).isPlaying)
        assertTrue(seen.filterIsInstance<MediaState.Active>().all { it.packageName == youtube })
    }

    @Test
    fun `first source goes on even if it reports the lost focus late`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.openAll()
        media.playPause()
        world.all.getValue(yandex).lagMs = 6_000
        media.select(yandex)
        advanceTimeBy(1_000)
        media.playPause()
        world.all.getValue(yandex).lagMs = 200
        world.focusLagMs = 3_000
        advanceTimeBy(60_000)
        assertTrue(world.all.getValue(youtube).isPlaying)
        assertFalse(world.all.getValue(yandex).isPlaying)
        assertEquals(youtube, media.active.packageName)
    }

    @Test
    fun `cancelled source that wakes up late stays silent`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.openAll()
        media.playPause()
        world.all.getValue(yandex).lagMs = 6_000
        media.select(yandex)
        advanceTimeBy(1_000)
        media.select(yandex)
        advanceTimeBy(60_000)
        assertEquals(world.track(youtube), media.state.value)
        assertTrue(world.all.values.none { it.isPlaying })
        // Позже владелец включает его сам, например в приложении.
        world.set(world.all.getValue(yandex), true)
        assertEquals(yandex, media.active.packageName)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `first source started from the wheel cancels the switch`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(500)
        world.set(world.all.getValue(youtube), true)
        advanceTimeBy(60_000)
        assertEquals(youtube, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertFalse(world.all.getValue(yandex).isPlaying)
    }

    @Test
    fun `touching a returned source on pause does not start it`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex, answers = false))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(20_000)
        media.select(yandex)
        advanceTimeBy(60_000)
        media.playPause()
        media.select(youtube)
        advanceTimeBy(20_000)
        assertEquals(world.track(youtube), media.state.value)
        assertFalse(media.active.isPlaying)
    }

    @Test
    fun `failure is forgotten when the music starts by itself`() = test {
        val world = World(this, FakePlayer(youtube, answers = false))
        val media = repository(world)
        media.playPause()
        advanceTimeBy(60_000)
        // Владелец открыл приложение сам и включил музыку там.
        world.all.getValue(youtube).answers = true
        world.set(world.all.getValue(youtube), true)
        assertTrue(media.active.isPlaying)
        world.set(world.all.getValue(youtube), false)
        assertFalse(media.active.isPlaying)
    }

    @Test
    fun `tap on the starting source cancels it, tap on the other one starts the other`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(youtube)
        advanceTimeBy(500)
        media.select(youtube)
        assertEquals(MediaState.Idle(youtube), media.state.value)
        assertFalse(world.isScreenOn)

        media.select(youtube)
        advanceTimeBy(500)
        media.select(yandex)
        assertEquals(MediaState.Starting(yandex), media.state.value)
        advanceTimeBy(20_000)
        assertEquals(yandex, media.active.packageName)
        assertFalse(world.all.getValue(youtube).isPlaying)
        // Касание того, кто уже играет, ничего не меняет.
        media.select(yandex)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `tap while the channel connects waits for it`() = test {
        hasChannel.value = null
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        assertTrue(media.canStartHidden.value)
        media.playPause()
        advanceTimeBy(5_000)
        assertEquals(MediaState.Starting(youtube), media.state.value)
        assertTrue(world.log.isEmpty())
        hasChannel.value = true
        advanceTimeBy(20_000)
        assertTrue(media.active.isPlaying)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `without the channel the player opens at once`() = test {
        val world = World(this, FakePlayer(youtube))
        hasChannel.value = false
        val media = repository(world)
        assertFalse(media.canStartHidden.value)
        media.playPause()
        assertEquals(listOf(youtube), opened)
        assertEquals(MediaState.Idle(youtube), media.state.value)
    }

    @Test
    fun `play that was ignored is repeated through the hidden display`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        world.openAll()
        world.ignoredPlays = 1
        media.playPause()
        assertFalse(media.active.isPlaying)
        advanceTimeBy(30_000)
        assertTrue(media.active.isPlaying)
        assertTrue(opened.isEmpty())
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
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `touching the other source moves the music there`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        world.openAll()
        media.playPause()
        assertEquals(youtube, media.active.packageName)

        media.select(yandex)
        assertEquals(yandex, media.active.packageName)
        assertTrue(media.active.isPlaying)
        assertFalse(world.all.getValue(youtube).isPlaying)
        assertEquals(yandex, selected.value)

        // Стояла пауза: источник только показывается.
        media.playPause()
        media.select(youtube)
        assertEquals(youtube, media.active.packageName)
        assertFalse(media.active.isPlaying)
        assertTrue(world.all.values.none { it.isPlaying })
        assertEquals(listOf(true, false), media.players.value.map { it.isSelected })
        media.next()
        media.seekTo(5_000)
        assertEquals(listOf("next $youtube", "seek $youtube 5000"), world.log)
    }

    @Test
    fun `touching a source starts it when nothing is open`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        val media = repository(world)
        media.select(yandex)
        assertEquals(MediaState.Starting(yandex), media.state.value)
        advanceTimeBy(20_000)
        assertEquals(yandex, media.active.packageName)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `the last to start wins and the first is paused`() = test {
        val world = World(this, FakePlayer(youtube), FakePlayer(yandex))
        world.sharesFocus = false
        val media = repository(world)
        world.openAll()
        world.set(world.all.getValue(youtube), true)
        world.set(world.all.getValue(yandex), true)
        assertEquals(yandex, media.active.packageName)
        assertFalse(world.all.getValue(youtube).isPlaying)
        world.set(world.all.getValue(youtube), true)
        assertEquals(youtube, media.active.packageName)
        assertFalse(world.all.getValue(yandex).isPlaying)
        // После паузы остаётся тот, кто играл последним.
        media.playPause()
        assertEquals(youtube, media.active.packageName)
    }

    @Test
    fun `widget shows only its sources, mini player shows any`() = test {
        val spotify = "com.spotify.music"
        val world = World(this, FakePlayer(youtube), FakePlayer(spotify))
        val media = repository(world)
        world.all.getValue(spotify).isOpen = true
        world.set(world.all.getValue(spotify), true)
        assertEquals(MediaState.Idle(youtube), media.state.value)
        assertTrue(world.all.getValue(spotify).isPlaying)
        hasWidget.value = false
        assertEquals(spotify, media.active.packageName)
        assertEquals(listOf("YouTube Music", "Яндекс Музыка"), media.players.value.map { it.name })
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
        val removal = backgroundScope.launch { media.onWidgetRemoved(MutableStateFlow(0)) }
        advanceTimeBy(59_000)
        assertTrue(removal.isActive)
        advanceTimeBy(2_000)
        assertEquals("release", world.log.last())
        assertFalse(media.isHidden(youtube))
    }

    @Test
    fun `hidden display is released when the player reaches its slot, even late`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        media.playPause()
        advanceTimeBy(20_000)
        val slots = MutableStateFlow(0)
        backgroundScope.launch { media.onWidgetRemoved(slots) }
        // Слот не поднялся с первой попытки, музыка идёт без окна.
        slots.value = 1
        advanceTimeBy(300_000)
        assertFalse("release" in world.log)
        inSlot += youtube
        slots.value = 2
        assertEquals("release", world.log.last())
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `display is dark once the player left it for the whole screen`() = test {
        val world = World(this, FakePlayer(youtube, needsScreen = true))
        world.remembered += youtube
        val media = repository(world)
        media.playPause()
        advanceTimeBy(20_000)
        assertTrue(world.isScreenOn)
        world.all.getValue(youtube).hasMoved = true
        assertTrue(media.moveToMain(youtube))
        assertFalse(world.isScreenOn)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `after sleep the player is ready and silent`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        media.prepare(resume = false)
        advanceTimeBy(20_000)
        assertFalse(media.active.isPlaying)
        assertFalse(world.isScreenOn)
    }

    @Test
    fun `player that knows no track yet is offered, not shown empty`() = test {
        val world = World(this, FakePlayer(youtube, hasTrack = false))
        val media = repository(world)
        media.prepare(resume = false)
        advanceTimeBy(20_000)
        assertEquals(MediaState.Idle(youtube), media.state.value)
        media.playPause()
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `tap during the preparation starts the music`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        media.prepare(resume = false)
        advanceTimeBy(500)
        media.playPause()
        advanceTimeBy(30_000)
        assertTrue(media.active.isPlaying)
    }

    @Test
    fun `music goes on after sleep only if it was playing`() = test {
        // Перед сном система поставила паузу сама и сразу остановила лаунчер.
        val before = World(this, FakePlayer(youtube))
        val evening = repository(before)
        before.openAll()
        evening.playPause()
        before.set(before.all.getValue(youtube), false)
        advanceTimeBy(5_000)

        val morning = World(this, FakePlayer(youtube))
        repository(morning).prepare(resume = true)
        advanceTimeBy(20_000)
        assertTrue(morning.all.getValue(youtube).isPlaying)
    }

    @Test
    fun `sleep is told apart from the owner turning widgets on`() = test {
        File(folder.root, "playing").createNewFile()
        val slots = MutableStateFlow(SlotsConfig())
        val states = MutableStateFlow(mapOf(SlotId.A to SlotState.Empty))
        val settings = MutableStateFlow(LauncherSettings())
        val stored = LauncherSettings(widgets = WidgetSettings(resumeMusic = true))
        fun TestScope.keep(media: DefaultMediaRepository, wasShown: Boolean) = backgroundScope.launch {
            MusicWidgetKeeper(MutableStateFlow(ShellState.Ready(ShellBackend.LOCAL_ADB)), slots, states, settings, installed, media) { wasShown }.run()
        }

        // Настройки читаются с диска позже, чем лаунчер начал работать.
        val morning = World(this, FakePlayer(youtube))
        val afterSleep = keep(repository(morning), wasShown = true)
        settings.value = stored
        slots.value = SlotsConfig(widgetSlot = SlotId.B)
        advanceTimeBy(20_000)
        assertTrue(morning.all.getValue(youtube).isPlaying)
        afterSleep.cancel()

        slots.value = SlotsConfig()
        val evening = World(this, FakePlayer(youtube))
        keep(repository(evening), wasShown = false)
        slots.value = SlotsConfig(widgetSlot = SlotId.B)
        advanceTimeBy(20_000)
        assertEquals(listOf("open $youtube"), evening.log)
        assertFalse(evening.all.getValue(youtube).isPlaying)
    }

    @Test
    fun `resuming is patient while the car starts everything at once`() = test {
        File(folder.root, "playing").createNewFile()
        val world = World(this, FakePlayer(youtube, needsScreen = true))
        world.remembered += youtube
        world.opensInMs = 20_000
        val media = repository(world)
        media.prepare(resume = true)
        advanceTimeBy(60_000)
        assertTrue(media.active.isPlaying)
        assertTrue(world.isScreenOn)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `resuming never interrupts another player`() = test {
        File(folder.root, "playing").createNewFile()
        val spotify = "com.spotify.music"
        val world = World(this, FakePlayer(youtube), FakePlayer(spotify))
        world.all.getValue(spotify).isOpen = true
        world.set(world.all.getValue(spotify), true)
        repository(world).prepare(resume = true)
        advanceTimeBy(20_000)
        assertTrue(world.all.getValue(spotify).isPlaying)
        assertTrue(world.log.isEmpty())
    }

    @Test
    fun `music paused by the owner stays silent after sleep`() = test {
        val before = World(this, FakePlayer(youtube))
        val evening = repository(before)
        before.openAll()
        evening.playPause()
        evening.playPause()

        val morning = World(this, FakePlayer(youtube, answers = false))
        val media = repository(morning)
        media.prepare(resume = true)
        advanceTimeBy(60_000)
        assertFalse(media.active.isPlaying)
        // Плеер не ответил бы, но поверх рабочего стола сам не открывается.
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `pause from the steering wheel is forgotten in a minute`() = test {
        val world = World(this, FakePlayer(youtube))
        val media = repository(world)
        world.openAll()
        media.playPause()
        val memory = PlayingMemory(backgroundScope, File(folder.root, "playing"))
        assertTrue(memory.wasPlaying)
        world.set(world.all.getValue(youtube), false)
        advanceTimeBy(PlayingMemory.FORGET_AFTER_MS + 1)
        assertFalse(memory.wasPlaying)
    }

    @Test
    fun `reasons for silence are told apart`() = test {
        val world = World(this, FakePlayer(youtube))
        installed.value = null
        world.sessions.value = null
        val media = repository(world)
        assertEquals(MediaState.NoAccess, media.state.value)
        world.sessions.value = emptyList()
        assertEquals(MediaState.Loading, media.state.value)
        installed.value = listOf(app("com.maps", AppCategory.MAPS))
        assertEquals(MediaState.Idle(null), media.state.value)
        assertTrue(media.players.value.isEmpty())
        media.playPause()
        installed.value = listOf(app(yandex))
        assertEquals(MediaState.Idle(yandex), media.state.value)
    }

    @Test
    fun `slow system is loading and not a missing access`() = test {
        val player = FakePlayer(youtube).apply { isOpen = true; isPlaying = true; hasPlayed = true }
        val world = World(this, player)
        // Сразу после включения машины система отвечает секундами.
        world.isRead.value = false
        world.sessions.value = null
        val media = repository(world)
        assertEquals(MediaState.Loading, media.state.value)
        val prepared = backgroundScope.launch { media.prepare(resume = true) }
        advanceTimeBy(5_000)
        assertTrue("плеер запущен вслепую: ${world.log}", world.log.isEmpty())

        world.publish()
        world.isRead.value = true
        advanceTimeBy(1_000)
        assertTrue(media.active.isPlaying)
        assertTrue(prepared.isCompleted)
        assertTrue("${world.log}", world.log.none { it.startsWith("open") })
    }

    @Test
    fun `no access is told once the system has answered`() = test {
        val world = World(this, FakePlayer(youtube))
        world.isRead.value = false
        world.sessions.value = null
        val media = repository(world)
        world.isRead.value = true
        assertEquals(MediaState.NoAccess, media.state.value)
    }

    @Test
    fun `position moves between reports`() {
        val playing = MediaProgress(positionMs = 10_000, durationMs = 60_000, speed = 1f, atElapsedMs = 1_000)
        assertEquals(15_000, playing.positionAt(6_000))
        assertEquals(60_000, playing.positionAt(600_000))
        assertEquals(10_000, playing.copy(speed = 0f).positionAt(6_000))
        assertEquals(609_000, playing.copy(durationMs = null).positionAt(600_000))
    }

    @Test
    fun `cover is shrunk but never below the screen size`() {
        assertEquals(listOf(1, 1, 1, 2, 4), listOf(300, 600, 1_199, 1_200, 3_000).map(ArtworkLoader::sampleSize))
    }

    @Test
    fun `mock shows every kind of the widget`() {
        val media = MockMediaRepository()
        MediaScene.entries.forEach { media.show(it) }
        assertEquals(MediaState.Idle(null), media.state.value)
        media.show(MediaScene.LIVE)
        assertNull(media.active.progress?.durationMs)
        media.select(yandex)
        assertEquals(yandex, media.active.packageName)
        media.playPause()
        assertFalse(media.active.isPlaying)
    }
}
