package dev.better.core.data.media

import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Выбор источника, кнопки и запуск без окна. Работает в главном потоке. */
internal class DefaultMediaRepository(
    private val scope: CoroutineScope,
    private val sessions: PlayerSessions,
    private val windowless: WindowlessPlayer,
    private val needsScreen: VisiblePlayers,
    private val installed: StateFlow<List<InstalledApp>?>,
    private val selected: StateFlow<String?>,
    private val persistSelected: suspend (String?) -> Unit,
    /** Плеер открыт в слоте: у него есть настоящее окно, прятать его нельзя. */
    private val isInSlot: (String) -> Boolean,
) : MediaRepository {

    private sealed interface Attempt {
        data class Running(val packageName: String) : Attempt
        data class Failed(val packageName: String, val reason: MediaFailure) : Attempt
    }

    private val attempt = MutableStateFlow<Attempt?>(null)
    private var starting: Job? = null

    override val state: StateFlow<MediaState> =
        combine(sessions.sessions, selected, attempt, installed) { _, _, _, _ -> describe() }
            .stateIn(scope, SharingStarted.Eagerly, describe())

    override val players: StateFlow<List<MediaPlayer>> =
        combine(sessions.sessions, selected, installed) { _, _, _ -> listPlayers() }
            .stateIn(scope, SharingStarted.Eagerly, listPlayers())

    private fun describe(): MediaState {
        val open = sessions.sessions.value ?: return MediaState.NoAccess
        val target = target(open)
        when (val current = attempt.value) {
            is Attempt.Running -> if (open.none { it.packageName == current.packageName && it.isPlaying }) {
                return MediaState.Starting(current.packageName)
            }
            is Attempt.Failed -> if (target == null || (target.packageName == current.packageName && !target.isPlaying)) {
                return MediaState.Failed(current.packageName, current.reason)
            }
            null -> Unit
        }
        return target?.describe() ?: MediaState.Idle(playerToStart())
    }

    /** Система ставит последний активный плеер первым. Играющий важнее стоящего на паузе. */
    private fun target(open: List<PlayerSession>): PlayerSession? {
        val chosen = selected.value ?: return open.firstOrNull { it.isPlaying } ?: open.firstOrNull()
        return open.find { it.packageName == chosen }
    }

    private fun musicApps(): List<InstalledApp> =
        installed.value.orEmpty().filter { it.category == AppCategory.MUSIC }.distinctBy { it.component.packageName }

    private fun playerToStart(): String? = selected.value ?: musicApps().firstOrNull()?.component?.packageName

    private fun componentOf(packageName: String): ComponentRef? =
        installed.value?.find { it.component.packageName == packageName }?.component

    private fun listPlayers(): List<MediaPlayer> {
        val open = sessions.sessions.value.orEmpty()
        val names = musicApps().map { it.component.packageName } + open.map { it.packageName }
        return names.distinct().map { name ->
            MediaPlayer(
                packageName = name,
                component = componentOf(name),
                isPlaying = open.any { it.packageName == name && it.isPlaying },
                isReady = open.any { it.packageName == name },
                isSelected = name == selected.value,
            )
        }
    }

    /** Плеер, который не заиграет без видимого экрана, а экран у него отняли. */
    private fun mustReopen(packageName: String): Boolean =
        packageName in needsScreen && windowless.current != packageName && !isInSlot(packageName)

    override fun playPause() {
        val session = sessions.sessions.value?.let(::target)
        // Пока плеер поднимается, повторное нажатие означает «не надо».
        val isCancelled = attempt.value is Attempt.Running && session?.isPlaying != true
        starting?.cancel()
        when {
            session?.isPlaying == true -> session.pause()
            isCancelled -> Unit
            session != null && !mustReopen(session.packageName) -> {
                attempt.value = null
                session.play()
            }
            else -> (session?.packageName ?: playerToStart())?.let(::start)
        }
    }

    private fun start(packageName: String) {
        val app = componentOf(packageName) ?: return
        // У плеера в слоте экран уже есть: достаточно кнопки.
        if (isInSlot(packageName)) {
            sessions.pressPlay(packageName)
            return
        }
        occupy {
            attempt.value = Attempt.Running(packageName)
            val failure = windowless.play(app)
            attempt.value = failure?.let { Attempt.Failed(packageName, it) }
        }
    }

    /** Одна работа со скрытым дисплеем за раз. Новая ждёт конца прежней: уходя, та гасит дисплей. */
    private fun occupy(block: suspend () -> Unit) {
        val previous = starting
        starting = scope.launch {
            previous?.cancelAndJoin()
            try {
                block()
            } finally {
                if (attempt.value is Attempt.Running) attempt.value = null
            }
        }
    }

    override fun next() = command { it.next() }

    override fun previous() = command { it.previous() }

    override fun seekTo(positionMs: Long) = command { it.seekTo(positionMs) }

    private inline fun command(action: (PlayerSession) -> Unit) {
        sessions.sessions.value?.let(::target)?.let(action)
    }

    override fun select(packageName: String?) {
        attempt.value = null
        scope.launch { persistSelected(packageName) }
    }

    /** Слот отдан виджетам: плеер переезжает на скрытый дисплей. `false` — это не плеер, его закроют. */
    suspend fun adopt(app: ComponentRef): Boolean {
        val name = app.packageName
        val isPlayer = musicApps().any { it.component.packageName == name } ||
            sessions.sessions.value.orEmpty().any { it.packageName == name && it.isPlaying }
        if (!isPlayer || !windowless.open(app)) return false
        occupy { windowless.settle(name) }
        return true
    }

    /** После запуска лаунчера: плеер готов, трек виден, музыка молчит. Уже открытый плеер не трогается. */
    fun prepare() {
        val name = playerToStart() ?: return
        val app = componentOf(name) ?: return
        val isOpen = sessions.sessions.value?.any { it.packageName == name } ?: return
        if (isOpen || isInSlot(name) || starting?.isActive == true) return
        occupy { if (windowless.open(app)) windowless.settle(name) }
    }

    fun isHidden(packageName: String): Boolean = windowless.current == packageName && !isInSlot(packageName)

    /** Открыть плеер на весь экран, сохранив, что он играет. `false`, если он не на скрытом дисплее. */
    suspend fun moveToMain(packageName: String): Boolean = windowless.moveToMain(packageName)

    /** Музыкального виджета больше нет. Плеер, который вернулся в слот или молчит, без окна не держится. */
    suspend fun onWidgetRemoved() {
        val name = windowless.current ?: return
        if (isInSlot(name) || sessions.sessions.value.orEmpty().none { it.packageName == name && it.isPlaying }) windowless.release()
    }
}
