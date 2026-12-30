package dev.better.core.data.media

import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.withTimeoutOrNull

/** То, что музыка знает о слотах и приложениях. */
internal interface PlayerSurroundings {
    val installed: StateFlow<List<InstalledApp>?>

    /** «Музыка» есть среди виджетов слота: видны только [MusicSources]. */
    val hasWidget: StateFlow<Boolean>

    /** Канал ADB. `null` — ещё подключается. */
    val hasChannel: StateFlow<Boolean?>

    /** Плеер открыт в слоте: у него есть настоящее окно, прятать его нельзя. */
    fun isInSlot(packageName: String): Boolean

    /**
     * Разрешает плееру вернуть фоновую службу. Android 12 отказывает тому, чей экран накрыт другим плеером
     * или закрыт. Нет канала — ничего не делает.
     */
    suspend fun allowService(packageName: String)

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
    /** Решения для журнала: пакеты без названий треков. */
    private val log: (String) -> Unit = {},
) : MediaRepository {

    private var chosen: String? = null
    private var starting: Job? = null

    /** Кто поднимается сейчас и кто не ответил в прошлый раз. */
    private var rising: Launching? = null
    private var failed: Launching? = null

    /** Чей запуск отменён: «играть» могло уже уйти, и плеер заиграет с опозданием. */
    private var dismissed: Dismissed? = null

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
        // Дальше выбор ведёт сам класс: запоздавшее эхо собственной записи вернуло бы прежний источник.
        selected.onEach { name -> chosen = chosen ?: name; update() }.launchIn(scope)
        sessions.sessions.onEach { update() }.launchIn(scope)
        around.installed.onEach { update() }.launchIn(scope)
        around.hasWidget.onEach { update() }.launchIn(scope)
    }

    /** Отменённый плеер, который всё-таки заиграл, для экрана не существует: через мгновение он замолчит. */
    private fun open(): List<PlayerSession> = sessions.sessions.value.orEmpty()
        .filter { !around.hasWidget.value || it.packageName in MusicSources }
        .filterNot { it.isPlaying && it.packageName == dismissed?.name }

    private fun update() {
        dismissed?.let { if (isPlaying(it.name)) silence(it) }
        val open = open()
        val now = open.filter { it.isPlaying }.map { it.packageName }
        // Система ставит последний активный плеер первым.
        now.firstOrNull { it !in playing }?.let { name ->
            latest = name
            log("заиграл $name")
            if (name in MusicSources) choose(name)
            // Ждали одного, а заиграл другой: прежний включили с руля или не ответивший опомнился. Ждать больше нечего.
            val awaited = rising?.name ?: failed?.returnTo
            if (awaited != null && awaited != name) {
                // «Играть» ему уже ушло и могло застрять в очереди плеера.
                if (starting?.isActive == true) dismiss(awaited, keep = name)
                starting?.cancel()
                rising = null
            }
        }
        playing = now.toSet()
        if (now.any { it != failed?.returnTo }) failed = null
        if (around.hasWidget.value) open.filter { it.isPlaying && it.packageName != latest }.forEach { it.pause() }
        memory.onState(now.isNotEmpty())
        _state.value = describe(open)
        _players.value = listPlayers(now)
    }

    private fun choose(name: String) {
        if (chosen == name) return
        chosen = name
        scope.launch { persistSelected(name) }
    }

    private fun describe(open: List<PlayerSession>): MediaState {
        if (sessions.sessions.value == null) return MediaState.NoAccess
        fun previous(launching: Launching) = open.find { it.packageName == launching.returnTo }?.describe()
        rising?.takeIf { it.isShown && !isPlaying(it.name) }?.let { return MediaState.Starting(it.name, previous(it)) }
        failed?.let { return MediaState.Failed(it.name, previous(it)) }
        val target = target(open)
        // Плеер, который только поднялся, трека ещё не знает: показывать нечего, играть он готов.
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
        val target = controlled()
        val shown = rising?.takeIf { it.isShown }
        val previous = shown?.returnTo
        when {
            // Пауза прежнего могла ещё не дойти, и он числится играющим. На кнопке уже «играть», это она и значит.
            previous != null -> {
                choose(previous)
                start(previous)
            }
            target?.isPlaying == true -> {
                starting?.cancel()
                memory.onOwnerPaused()
                dismissed?.keep = null
                target.pause()
            }
            // Пока плеер поднимается, нажатие означает «не надо».
            shown != null -> cancelStart()
            else -> (target?.packageName ?: playerToStart())?.let { name ->
                choose(name)
                start(name)
            }
        }
    }

    /** Экран возвращается к тому, что было до касания, музыка остаётся на паузе. */
    private fun cancelStart() {
        val previous = rising?.returnTo
        rising?.name?.takeIf { !isPlaying(it) }?.let { dismiss(it, keep = null) }
        rising = null
        previous?.let(::choose)
        starting?.cancel()
        update()
    }

    override fun select(packageName: String) {
        // Заигравший плеер ещё числится запускаемым: проверяется, не смолкнет ли он без экрана.
        val shown = rising?.takeIf { it.isShown }
        if (shown?.name == packageName && !isPlaying(packageName)) return cancelStart()
        val isBack = failed?.returnTo == packageName
        failed = null
        val current = open().find { it.isPlaying }
        val returnTo = (current?.packageName ?: shown?.returnTo)?.takeIf { it != packageName }
        val isPaused = current == null && _state.value is MediaState.Active
        when {
            current?.packageName == packageName -> Unit
            // Стояла пауза: источник только показывается, сам не играет. Возврат к прежнему треку музыку не трогает.
            isPaused || isBack -> Unit
            else -> start(packageName, returnTo = returnTo)
        }
        choose(packageName)
        update()
    }

    override fun next() = command { it.next() }

    override fun previous() = command { it.previous() }

    override fun seekTo(positionMs: Long) = command { it.seekTo(positionMs) }

    private inline fun command(action: (PlayerSession) -> Unit) {
        controlled()?.let(action)
    }

    /** Чей трек на экране: пока новый источник поднимается или не ответил, это прежний. */
    private fun controlled(): PlayerSession? {
        val open = open()
        val previous = (rising?.takeIf { it.isShown } ?: failed)?.returnTo
        return open.find { it.packageName == previous } ?: target(open)
    }

    /** Плеер, который не заиграет без видимого экрана, а экран у него отняли. */
    private fun mustReopen(name: String): Boolean =
        name in needsScreen && windowless.current != name && !around.isInSlot(name)

    /**
     * @param isAfterSleep музыку включает не касание: приложение поверх рабочего стола никто не просил,
     * а попыток больше, потому что машина в это время запускает всё сразу
     * @param returnTo играл до касания: если [name] не ответит, продолжит он, а не тишина
     */
    private fun start(name: String, isAfterSleep: Boolean = false, returnTo: String? = null) {
        val isOpen = sessions.sessions.value.orEmpty().any { it.packageName == name }
        // Обычное «играть» отвечает за доли секунды, «запускается» успело бы только мелькнуть.
        val launching = Launching(name, returnTo, isShown = returnTo != null || !isOpen)
        log("запуск $name, играл $returnTo")
        occupy(launching) {
            if (playsAtOnce(name)) return@occupy
            val app = componentOf(name) ?: return@occupy
            launching.isShown = true
            update()
            // Сразу после включения канал ещё подключается: до ответа ждать, а не открывать приложение поверх карты.
            if (!around.isInSlot(name) && around.hasChannel.first { it != null } == false) {
                if (!isAfterSleep) around.openFullScreen(app)
                return@occupy
            }
            if (bringUp(app, attempts = if (isAfterSleep) WindowlessPlayer.CALM_ATTEMPTS else 1)) return@occupy
            rising = null
            failed = launching
            log("не ответил $name, возврат к $returnTo")
            update()
            if (returnTo != null && !playsAtOnce(returnTo)) componentOf(returnTo)?.let { bringUp(it, attempts = 1) }
        }
    }

    /** Обычная пауза: плеер на месте и отвечает сразу. Ответ проверяется, иначе кнопка молча не сработала бы. */
    private suspend fun playsAtOnce(name: String): Boolean {
        val session = sessions.sessions.value?.find { it.packageName == name }
        if (session == null || mustReopen(name)) return false
        windowless.show(name)
        // Прошлая пауза ещё в пути: без ожидания её эхо сошло бы за ответ на «играть».
        if (session.isPlaying) withTimeoutOrNull(PAUSE_WAIT_MS) { sessions.sessions.first { !isPlaying(name) } }
        // Верхнему на скрытом дисплее система доверяет и так, лишняя команда только задержала бы кнопку.
        if (windowless.top != name && !around.isInSlot(name)) around.allowService(name)
        session.play()
        try {
            return windowless.awaitPlaying(name, QUICK_ANSWER_MS)
        } catch (cancelled: CancellationException) {
            // «Играть» уже ушло: без этого музыка началась бы после отмены.
            if (!isPlaying(name)) session.pause()
            throw cancelled
        }
    }

    private suspend fun bringUp(app: ComponentRef, attempts: Int): Boolean {
        val name = app.packageName
        if (around.isInSlot(name)) return sessions.pressPlay(name) && windowless.awaitPlaying(name)
        return windowless.play(app, attempts)
    }

    /** Одна работа со скрытым дисплеем за раз. Новая ждёт конца прежней: уходя, та гасит дисплей. */
    private fun occupy(launching: Launching?, block: suspend () -> Unit) {
        val previous = starting
        val replaced = rising?.name?.takeIf { it != launching?.name && !isPlaying(it) }
        if (dismissed?.name == launching?.name) dismissed = null
        rising = launching
        failed = null
        replaced?.let { dismiss(it, keep = launching?.name) }
        // После того как экран узнал о переключении: иначе на миг показался бы чужой трек.
        launching?.returnTo?.let { name ->
            open().find { it.packageName == name && it.isPlaying }?.pause()
            // Он может понадобиться снова, а к тому времени его накроет новый.
            if (!around.isInSlot(name)) scope.launch { around.allowService(name) }
        }
        starting = scope.launch {
            previous?.cancelAndJoin()
            try {
                block()
            } finally {
                if (rising === launching) rising = null
                update()
            }
        }
    }

    /** @param keep кому играть, даже если отменённый [name] отберёт у него звук. `null` — тишина */
    private fun dismiss(name: String, keep: String?) {
        val late = Dismissed(name, keep)
        dismissed = late
        log("отменён $name, играть должен $keep")
        scope.launch {
            // Мелькнувший ответ отменённого можно и не увидеть, а звук у нужного он уже забрал.
            watch(late)
            delay(LATE_MS - QUEUE_MS)
            // Дальше это уже выбор владельца: включил в самом приложении или с руля.
            if (dismissed === late && !late.isAwake) dismissed = null
        }
        if (isPlaying(name)) silence(late)
    }

    private fun silence(late: Dismissed) {
        if (late.isBusy) return
        late.isBusy = true
        log("опоздал ${late.name}, пауза")
        scope.launch {
            sessions.sessions.value?.find { it.packageName == late.name }?.pause()
            withTimeoutOrNull(PAUSE_WAIT_MS) { sessions.sessions.first { !isPlaying(late.name) } }
            // Аудиофокус он успел забрать, и нужный плеер мог замолчать сам.
            delay(FOCUS_MS)
            late.isBusy = false
            update()
            goOn(late)
            if (late.isAwake) return@launch
            late.isAwake = true
            // Команд в очереди могло быть несколько, наша пауза стоит в ней последней. И нужный плеер
            // сообщает о потере звука с опозданием, поэтому одного взгляда мало.
            watch(late)
            if (dismissed === late) {
                log("забыт ${late.name}")
                dismissed = null
                update()
            }
        }
    }

    private suspend fun watch(late: Dismissed) {
        withTimeoutOrNull(QUEUE_MS) { sessions.sessions.collect { goOn(late) } }
    }

    /** Включает нужный плеер, если он замолчал. Не ответившего и того, кто уже поднимается, не трогает. */
    private fun goOn(late: Dismissed) {
        val keep = late.keep ?: return
        val isIdle = rising == null && starting?.isActive != true && failed?.name != keep
        if (dismissed === late && !late.isBusy && isIdle && !isPlaying(keep)) start(keep)
    }

    /** Слот отдан виджетам: плеер переезжает на скрытый дисплей. `false` — это не плеер, его закроют. */
    suspend fun adopt(app: ComponentRef): Boolean {
        val name = app.packageName
        val isPlayer = name in MusicSources || isPlaying(name) ||
            around.installed.value.orEmpty().any { it.component.packageName == name && it.category == AppCategory.MUSIC }
        if (!isPlayer || !windowless.open(app)) return false
        occupy(null) { windowless.settle(name) }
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
        if (open.none { it.packageName == name } && !around.isInSlot(name)) occupy(null) { if (windowless.open(app)) windowless.settle(name) }
    }

    fun isHidden(packageName: String): Boolean = windowless.current == packageName && !around.isInSlot(packageName)

    /** Открыть плеер на весь экран, сохранив, что он играет. `false`, если он не на скрытом дисплее. */
    suspend fun moveToMain(packageName: String): Boolean {
        if (dismissed?.name == packageName) dismissed = null
        return windowless.moveToMain(packageName)
    }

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

    /**
     * @param returnTo играл до касания
     * @param isShown на экране «запускается»
     */
    private class Launching(val name: String, val returnTo: String?, var isShown: Boolean)

    private class Dismissed(val name: String, var keep: String?) {
        var isBusy = false

        /** Опоздавший ответ уже был. */
        var isAwake = false
    }

    private companion object {
        const val QUICK_ANSWER_MS = 2_500L
        const val PAUSE_WAIT_MS = 3_000L
        const val FOCUS_MS = 500L
        const val QUEUE_MS = 5_000L

        /** Замороженный системой плеер отвечает на команды, когда его разбудят. */
        const val LATE_MS = 20_000L
        const val QUIET_MS = 60_000L
    }
}
