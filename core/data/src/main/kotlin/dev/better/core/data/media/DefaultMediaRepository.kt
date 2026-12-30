package dev.better.core.data.media

import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** То, что музыка знает о слотах и приложениях. */
internal interface PlayerSurroundings {
    val installed: StateFlow<List<InstalledApp>?>

    /** «Музыка» есть среди виджетов слота: видны только [MusicSources]. */
    val hasWidget: StateFlow<Boolean>

    /** Канал ADB. `null` — ещё подключается. */
    val hasChannel: StateFlow<Boolean?>

    /** Плеер открыт в слоте: у него есть настоящее окно, прятать его нельзя. */
    fun isInSlot(packageName: String): Boolean

    fun openFullScreen(app: ComponentRef)
}

/** Выбор источника, кнопки и запуск без окна. Работает в главном потоке. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DefaultMediaRepository(
    private val scope: CoroutineScope,
    private val sessions: PlayerSessions,
    private val windowless: WindowlessPlayer,
    private val needsScreen: VisiblePlayers,
    private val memory: PlayingMemory,
    private val around: PlayerSurroundings,
    /** Выбранный источник из настроек. */
    selected: Flow<String?>,
    private val persistSelected: suspend (String) -> Unit,
) : MediaRepository {

    private var chosen: String? = null
    private var starting: Job? = null
    private var startingName: String? = null
    private var failedName: String? = null

    /** Музыка, которая продолжилась сама, когда [failedName] не ответил. */
    private var returnedName: String? = null

    /** Кто играл в прошлый раз и кто начал последним. */
    private var playing: Set<String> = emptySet()
    private var latest: String? = null

    private val _state = MutableStateFlow<MediaState>(MediaState.Loading)
    override val state: StateFlow<MediaState> = _state.asStateFlow()

    private val _players = MutableStateFlow<List<MediaPlayer>>(emptyList())
    override val players: StateFlow<List<MediaPlayer>> = _players.asStateFlow()

    override val canStartHidden: StateFlow<Boolean> =
        around.hasChannel.map { it != false }.stateIn(scope, SharingStarted.Eagerly, around.hasChannel.value != false)

    init {
        selected.onEach { name -> if (name != null) chosen = name; update() }.launchIn(scope)
        sessions.sessions.onEach { update() }.launchIn(scope)
        around.installed.onEach { update() }.launchIn(scope)
        around.hasWidget.onEach { update() }.launchIn(scope)
    }

    private fun open(): List<PlayerSession> = sessions.sessions.value.orEmpty()
        .filter { !around.hasWidget.value || it.packageName in MusicSources }

    private fun update() {
        val open = open()
        val now = open.filter { it.isPlaying }.map { it.packageName }
        // Система ставит последний активный плеер первым.
        now.firstOrNull { it !in playing }?.let { name ->
            latest = name
            if (name in MusicSources) choose(name)
        }
        playing = now.toSet()
        if (now.any { it != returnedName }) forgetFailure()
        if (around.hasWidget.value) open.filter { it.isPlaying && it.packageName != latest }.forEach { it.pause() }
        memory.onState(now.isNotEmpty())
        _state.value = describe(open)
        _players.value = listPlayers(now)
    }

    private fun forgetFailure() {
        failedName = null
        returnedName = null
    }

    private fun choose(name: String) {
        if (chosen == name) return
        chosen = name
        scope.launch { persistSelected(name) }
    }

    private fun describe(open: List<PlayerSession>): MediaState {
        if (sessions.sessions.value == null) return MediaState.NoAccess
        val target = target(open)
        startingName?.takeIf { name -> open.none { it.packageName == name && it.isPlaying } }
            ?.let { return MediaState.Starting(it) }
        // Плеер, который только поднялся, трека ещё не знает: показывать нечего, играть он готов.
        failedName?.let { name ->
            return MediaState.Failed(name, open.find { it.packageName == returnedName }?.describe())
        }
        if (target != null && (target.isPlaying || target.hasTrack)) return target.describe()
        if (around.installed.value == null) return MediaState.Loading
        return MediaState.Idle(playerToStart())
    }

    /** Играющий важнее выбранного, из двух играющих — начавший последним. */
    private fun target(open: List<PlayerSession>): PlayerSession? =
        open.find { it.isPlaying && it.packageName == latest }
            ?: open.firstOrNull { it.isPlaying }
            ?: if (around.hasWidget.value) open.find { it.packageName == playerToStart() } else open.firstOrNull()

    private fun installedSources(): List<MusicSource> = MusicSources.all.filter { componentOf(it.packageName) != null }

    private fun playerToStart(): String? =
        installedSources().map { it.packageName }.let { names -> names.find { it == chosen } ?: names.firstOrNull() }

    private fun componentOf(packageName: String): ComponentRef? =
        around.installed.value?.find { it.component.packageName == packageName }?.component

    private fun listPlayers(now: List<String>): List<MediaPlayer> = installedSources().map { source ->
        MediaPlayer(
            packageName = source.packageName,
            name = source.name,
            component = checkNotNull(componentOf(source.packageName)),
            isPlaying = source.packageName in now,
            isSelected = source.packageName == playerToStart(),
        )
    }

    override fun playPause() {
        val target = target(open())
        when {
            target?.isPlaying == true -> {
                starting?.cancel()
                memory.onOwnerPaused()
                target.pause()
            }
            // Пока плеер поднимается, повторное нажатие означает «не надо».
            startingName != null -> starting?.cancel()
            else -> (target?.packageName ?: playerToStart())?.let { start(it) }
        }
    }

    override fun select(packageName: String) {
        // Заигравший плеер ещё числится запускаемым: проверяется, не смолкнет ли он без экрана.
        if (startingName == packageName && !isPlaying(packageName)) {
            starting?.cancel()
            return
        }
        forgetFailure()
        val current = open().find { it.isPlaying }
        val isPaused = current == null && _state.value is MediaState.Active
        choose(packageName)
        when {
            current?.packageName == packageName -> Unit
            // Стояла пауза: источник только показывается, сам не играет.
            isPaused -> Unit
            else -> {
                current?.pause()
                start(packageName, returnTo = current?.packageName)
            }
        }
        update()
    }

    override fun next() = command { it.next() }

    override fun previous() = command { it.previous() }

    override fun seekTo(positionMs: Long) = command { it.seekTo(positionMs) }

    private inline fun command(action: (PlayerSession) -> Unit) {
        target(open())?.let(action)
    }

    /** Плеер, который не заиграет без видимого экрана, а экран у него отняли. */
    private fun mustReopen(name: String): Boolean =
        name in needsScreen && windowless.current != name && !around.isInSlot(name)

    /**
     * @param isAfterSleep музыку включает не касание: приложение поверх рабочего стола никто не просил,
     * а попыток больше, потому что машина в это время запускает всё сразу
     * @param returnTo играл до касания: если [name] не ответит, продолжит он, а не тишина
     */
    private fun start(name: String, isAfterSleep: Boolean = false, returnTo: String? = null) = occupy {
        if (playsAtOnce(name)) return@occupy
        val app = componentOf(name) ?: return@occupy
        startingName = name
        update()
        // Сразу после включения канал ещё подключается: до ответа ждать, а не открывать приложение поверх карты.
        if (!around.isInSlot(name) && around.hasChannel.first { it != null } == false) {
            if (!isAfterSleep) around.openFullScreen(app)
            return@occupy
        }
        if (bringUp(app, attempts = if (isAfterSleep) WindowlessPlayer.CALM_ATTEMPTS else 1)) return@occupy
        startingName = null
        failedName = name
        returnedName = returnTo
        update()
        if (returnTo != null && !playsAtOnce(returnTo)) componentOf(returnTo)?.let { bringUp(it, attempts = 1) }
    }

    /** Обычная пауза: плеер на месте и отвечает сразу. Ответ проверяется, иначе кнопка молча не сработала бы. */
    private suspend fun playsAtOnce(name: String): Boolean {
        val session = sessions.sessions.value?.find { it.packageName == name }
        if (session == null || mustReopen(name)) return false
        windowless.show(name)
        session.play()
        return windowless.awaitPlaying(name, QUICK_ANSWER_MS)
    }

    private suspend fun bringUp(app: ComponentRef, attempts: Int): Boolean {
        val name = app.packageName
        if (around.isInSlot(name)) return sessions.pressPlay(name) && windowless.awaitPlaying(name)
        return windowless.play(app, attempts)
    }

    /** Одна работа со скрытым дисплеем за раз. Новая ждёт конца прежней: уходя, та гасит дисплей. */
    private fun occupy(block: suspend () -> Unit) {
        val previous = starting
        starting = scope.launch {
            previous?.cancelAndJoin()
            forgetFailure()
            try {
                block()
            } finally {
                startingName = null
                update()
            }
        }
    }

    /** Слот отдан виджетам: плеер переезжает на скрытый дисплей. `false` — это не плеер, его закроют. */
    suspend fun adopt(app: ComponentRef): Boolean {
        val name = app.packageName
        val isPlayer = name in MusicSources || isPlaying(name) ||
            around.installed.value.orEmpty().any { it.component.packageName == name && it.category == AppCategory.MUSIC }
        if (!isPlayer || !windowless.open(app)) return false
        occupy { windowless.settle(name) }
        return true
    }

    fun isPlaying(packageName: String): Boolean =
        sessions.sessions.value.orEmpty().any { it.packageName == packageName && it.isPlaying }

    /**
     * После запуска лаунчера: плеер готов, музыка молчит. С [resume] продолжается та, что играла перед сном.
     * Если уже что-то играет, пусть даже чужой плеер, ничего не происходит.
     */
    fun prepare(resume: Boolean) {
        val name = playerToStart() ?: return
        val app = componentOf(name) ?: return
        val open = sessions.sessions.value ?: return
        if (open.any { it.isPlaying } || starting?.isActive == true) return
        if (resume && memory.wasPlaying) return start(name, isAfterSleep = true)
        if (open.none { it.packageName == name } && !around.isInSlot(name)) occupy { if (windowless.open(app)) windowless.settle(name) }
    }

    fun isHidden(packageName: String): Boolean = windowless.current == packageName && !around.isInSlot(packageName)

    /** Открыть плеер на весь экран, сохранив, что он играет. `false`, если он не на скрытом дисплее. */
    suspend fun moveToMain(packageName: String): Boolean = windowless.moveToMain(packageName)

    /**
     * Музыкального виджета больше нет. Скрытый дисплей убирается, когда плеер вернулся в слот или молчит минуту.
     * Проверять один раз мало: слот может подняться не с первой попытки. [slotChanges] будит проверку.
     */
    suspend fun onWidgetRemoved(slotChanges: Flow<*>) {
        val name = windowless.current ?: return
        combine(slotChanges, sessions.sessions) { _, _ -> around.isInSlot(name) to isPlaying(name) }
            .distinctUntilChanged()
            .mapLatest { (isInSlot, isPlaying) ->
                if (!isInSlot && !isPlaying) delay(QUIET_MS)
                isInSlot || !isPlaying
            }
            .first { it }
        windowless.release()
    }

    private companion object {
        const val QUICK_ANSWER_MS = 2_500L
        const val QUIET_MS = 60_000L
    }
}
