package dev.better.launcher.shell

import dev.better.core.data.BackendServices
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.HomeState
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.settings.AppearanceSettings
import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.ShellTheme
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.ThemeVariant
import dev.better.core.data.settings.WidgetMode
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.data.stations.StationsState
import dev.better.core.design.theme.Accent
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.car.CarField
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.charge.ChargeSummary
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.Seat
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.command.WindowsPosition
import dev.better.core.vehicle.model.DayNight
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull
import dev.better.launcher.apps.ShortcutsEditor
import dev.better.launcher.menu.MenuState
import dev.better.launcher.menu.menuState
import dev.better.launcher.menu.radioUi
import dev.better.launcher.pages.ActionTile
import dev.better.launcher.pages.ChargePageState
import dev.better.launcher.pages.StationsPageState
import dev.better.launcher.pages.VehiclePageState
import dev.better.launcher.pages.chargePageState
import dev.better.launcher.pages.stationsPageState
import dev.better.launcher.pages.vehiclePageState
import dev.better.launcher.settings.AccessState
import dev.better.launcher.settings.CommandTrial
import dev.better.launcher.setup.SetupWizard
import dev.better.launcher.shell.ShellToast.Message
import dev.better.launcher.shell.ShellToast.Radio
import dev.better.launcher.widgets.MenuTap
import dev.better.launcher.widgets.MusicState
import dev.better.launcher.widgets.SlotWidgets
import dev.better.launcher.widgets.musicState
import dev.better.launcher.widgets.page
import dev.better.launcher.widgets.slotWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.LazyThreadSafetyMode.NONE
import kotlinx.coroutines.flow.first

/**
 * Состояние оболочки: навигация, меню, тема, сообщения. Не знает о Compose и `Context`,
 * поэтому проверяется обычными тестами.
 *
 * @param scope живёт столько же, сколько экран, и работает в главном потоке
 */
class ShellModel(
    val backend: BackendServices,
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val dayNightMemory: DayNightMemory = DayNightMemory.InMemory(),
) {

    // --- навигация ---

    private val _navigation = MutableStateFlow(ShellNavigation())
    val navigation: StateFlow<ShellNavigation> = _navigation.asStateFlow()

    fun navigate(transition: ShellNavigation.() -> ShellNavigation) = _navigation.update(transition)

    /** Кнопка «Назад» штатной панели. Когда закрывать нечего, она уходит приложению в слоте. */
    fun back() {
        if (setup.isShown) return setup.update { back() }
        val next = navigation.value.back()
        when {
            next != null -> _navigation.value = next
            backend.slots.expanded.value != null -> backend.slots.collapse()
            else -> backend.slots.backInLastTouched()
        }
    }

    // --- виджеты в слоте ---

    /** Виджет, до которого долистали. Живёт, пока настройки пишутся на диск: карусель их не ждёт. */
    private val unsavedWidget = MutableStateFlow<SlotWidget?>(null)

    /** Сколько раз карусели велели листать, см. [SlotWidgets.turn]. */
    private val widgetTurns = MutableStateFlow(0)

    /** Слот, который показывает виджеты, `null` — в обоих слотах приложения. */
    val widgets: StateFlow<SlotWidgets?> =
        combine(backend.slots.config, backend.settings.settings, unsavedWidget, widgetTurns) { _ -> currentWidgets() }
            .shared(currentWidgets())

    /** Порядок чтения важен: виджет перестаёт быть несохранённым, когда настройки уже новые. */
    private fun currentWidgets(): SlotWidgets? {
        val turn = widgetTurns.value
        val unsaved = unsavedWidget.value
        return slotWidgets(backend.slots.config.value.widgetSlot, backend.settings.settings.value.widgets, unsaved)
            ?.copy(turn = turn)
    }

    /** Виджет, с которого ушли кнопкой меню: повторное касание возвращает к нему. */
    private var widgetBefore: SlotWidget? = null

    /** Владелец долистал сам: возвращать кнопкой меню больше нечего. */
    fun onWidgetShown(widget: SlotWidget) {
        widgetBefore = null
        saveWidget(widget)
    }

    /** Точки в шапке виджета. */
    fun turnToWidget(widget: SlotWidget) {
        onWidgetShown(widget)
        widgetTurns.update { it + 1 }
    }

    private fun saveWidget(widget: SlotWidget) {
        unsavedWidget.value = widget
        scope.launch {
            backend.settings.update { it.copy(widgets = it.widgets.copy(current = widget)) }
            // Пока писали, могли долистать дальше: тогда последний ещё не сохранён.
            unsavedWidget.compareAndSet(widget, null)
        }
    }

    fun toggleWidgetPin() = updateWidgets {
        it.copy(mode = if (it.mode == WidgetMode.SINGLE) WidgetMode.CAROUSEL else WidgetMode.SINGLE)
    }

    fun updateWidgets(change: (WidgetSettings) -> WidgetSettings) {
        scope.launch {
            val before = backend.settings.settings.value.widgets.current
            backend.settings.update { it.copy(widgets = change(it.widgets)) }
            if (backend.settings.settings.value.widgets.current != before) widgetTurns.update { it + 1 }
        }
    }

    /** Что показывает «Музыка». */
    val music: StateFlow<MusicState> =
        combine(backend.media.state, backend.media.players, backend.media.canStartHidden, ::musicState).shared(
            musicState(backend.media.state.value, backend.media.players.value, backend.media.canStartHidden.value),
        )

    /** Кнопка раздела в меню. Раздел, который есть в слоте виджетов, показывается там, а не поверх. */
    fun openPage(page: SidePage) {
        // Второй слот раскрыт на всю область: виджетов не видно, и раздел открывается как обычно.
        val current = currentWidgets().takeIf { backend.slots.expanded.value == null }
            ?: return navigate { togglePage(page) }
        // Пока поверх лежит страница или панель, касание открывает виджет, а не возвращает прежний.
        val isCovered = navigation.value.isSheetOpen
        when (val tap = current.onMenu(page, widgetBefore.takeUnless { isCovered })) {
            MenuTap.OpenPage -> navigate { togglePage(page) }
            MenuTap.AlreadyShown -> navigate { closeSheet() }
            is MenuTap.Show -> {
                navigate { closeSheet() }
                widgetBefore = current.shown.takeIf { tap.widget.page == page }
                saveWidget(tap.widget)
                widgetTurns.update { it + 1 }
            }
        }
    }

    /** Кнопка «Домой» штатной панели: закрывает всё и возвращает два слота. */
    fun home() {
        navigate { home() }
        backend.slots.collapse()
    }

    // --- движение ---

    val isDriving: StateFlow<Boolean> = backend.vehicle.state.isDriving().shared(false)

    val setup = SetupWizard(backend, scope, isDriving)

    private val touches = MutableStateFlow(0L)

    /** Касание страницы или меню отодвигает автоматическое закрытие. */
    fun onSheetTouched() = touches.update { it + 1 }

    init {
        scope.launch {
            combine(isDriving, navigation, touches) { driving, nav, touch -> Triple(driving && nav.isSheetOpen, nav, touch) }
                .distinctUntilChanged()
                .collectLatest { (shouldClose) ->
                    if (!shouldClose) return@collectLatest
                    delay(BetterMotion.PAGE_AUTO_CLOSE)
                    navigate { closeSheet() }
                }
        }
    }

    // --- время ---

    /** Меняется раз в минуту, ровно на её границе. */
    private val now: StateFlow<LocalDateTime> = flow {
        while (true) {
            emit(currentMinute())
            delay(MINUTE_MS - Math.floorMod(clock.millis(), MINUTE_MS))
        }
    }.shared(currentMinute())

    val zone: ZoneId get() = clock.zone

    val today: StateFlow<LocalDate> = now.map { it.toLocalDate() }.shared(LocalDate.now(clock))

    private fun currentMinute(): LocalDateTime = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)

    // --- тема ---

    private val systemInDarkTheme = MutableStateFlow(true)

    fun onSystemThemeChanged(dark: Boolean) {
        systemInDarkTheme.value = dark
    }

    /** День или ночь по данным машины. Пропавшие и устаревшие данные прежнее значение не меняют. */
    private val dayNight = MutableStateFlow(backend.vehicle.state.value.dayNight.freshOrNull() ?: dayNightMemory.last)

    init {
        backend.vehicle.state
            .mapNotNull { it.dayNight.freshOrNull() }
            .distinctUntilChanged()
            .onEach {
                dayNight.value = it
                dayNightMemory.last = it
            }
            .launchIn(scope)
    }

    val theme: StateFlow<ThemeSpec> = combine(backend.settings.settings, dayNight, systemInDarkTheme, ::themeSpec)
        .shared(themeSpec(backend.settings.settings.value, dayNight.value, systemInDarkTheme.value))

    // --- меню ---

    private val radiosInFlight = MutableStateFlow(emptySet<Radio>())

    private val radios: Flow<Radios> =
        combine(backend.connectivity.wifi, backend.connectivity.bluetooth, radiosInFlight, ::Radios)

    private data class Radios(val wifi: RadioState, val bluetooth: RadioState, val inFlight: Set<Radio>)

    val menu: StateFlow<MenuState> = combine(
        combine(backend.settings.settings, backend.vehicle.state, now, ::Triple),
        backend.weather.state,
        backend.stations.state,
        radios,
    ) { (settings, vehicle, time), weather, stations, radios ->
        menuState(
            settings = settings,
            vehicle = vehicle,
            summary = chargeSummary(settings, vehicle, time.toLocalDate()),
            weather = weather,
            stations = stations,
            wifi = radioUi(radios.wifi, Radio.WIFI in radios.inFlight),
            bluetooth = radioUi(radios.bluetooth, Radio.BLUETOOTH in radios.inFlight),
            time = time.toLocalTime(),
            date = time.toLocalDate(),
        )
    }.shared(
        backend.settings.settings.value.let { settings ->
            val vehicle = backend.vehicle.state.value
            val time = currentMinute()
            menuState(
                settings = settings,
                vehicle = vehicle,
                summary = chargeSummary(settings, vehicle, time.toLocalDate()),
                weather = backend.weather.state.value,
                stations = backend.stations.state.value,
                wifi = radioUi(backend.connectivity.wifi.value, false),
                bluetooth = radioUi(backend.connectivity.bluetooth.value, false),
                time = time.toLocalTime(),
                date = time.toLocalDate(),
            )
        },
    )

    // --- страницы ---
    // Считаются с первого обращения: при запуске нужна одна, а все вместе заметно его удлиняют.

    val chargePage: StateFlow<ChargePageState> by lazy(NONE) {
        combine(
            backend.settings.settings,
            backend.vehicle.state,
            backend.stations.state,
            now,
            ::chargeState,
        ).shared(
            chargeState(
                backend.settings.settings.value,
                backend.vehicle.state.value,
                backend.stations.state.value,
                currentMinute(),
            ),
        )
    }

    private fun chargeState(
        settings: LauncherSettings,
        vehicle: VehicleState,
        stations: StationsState,
        time: LocalDateTime,
    ) = chargePageState(
        settings = settings,
        vehicle = vehicle,
        summary = chargeSummary(settings, vehicle, time.toLocalDate()),
        stations = stations,
        now = clock.instant(),
    )

    val stationsPage: StateFlow<StationsPageState> by lazy(NONE) {
        combine(backend.stations.state, backend.connectivity.wifi, ::stationsPageState)
            .shared(stationsPageState(backend.stations.state.value, backend.connectivity.wifi.value))
    }

    val vehiclePage: StateFlow<VehiclePageState> by lazy(NONE) {
        combine(
            backend.settings.settings,
            backend.vehicle.state,
            backend.vehicle.commandAvailability,
            navigation.map { it.vehicleTab }.distinctUntilChanged(),
            now,
        ) { settings, vehicle, availability, tab, _ ->
            vehiclePageState(settings, vehicle, availability, tab, clock.instant())
        }.shared(
            vehiclePageState(
                backend.settings.settings.value,
                backend.vehicle.state.value,
                backend.vehicle.commandAvailability.value,
                navigation.value.vehicleTab,
                clock.instant(),
            ),
        )
    }

    fun refreshStations() {
        scope.launch { backend.stations.refresh() }
    }

    fun refreshWeather() {
        scope.launch { backend.weather.refresh() }
    }

    // --- доступ ---

    private val granting = MutableStateFlow(emptySet<AccessItem>())

    /** Выдать доступ. Если канал не помог, открывается раздел, где видно причину. */
    fun grant(item: AccessItem) {
        if (item in granting.value) return
        granting.update { it + item }
        scope.launch {
            val granted = try {
                backend.access.grant(item)
            } finally {
                granting.update { it - item }
            }
            val alreadyThere = (navigation.value.panel as? Panel.Settings)?.section == SettingsSection.ACCESS
            if (!granted && !alreadyThere && !setup.isShown) navigate { openSettings(SettingsSection.ACCESS) }
        }
    }

    /** Плеер разрешается вместе с каналом. Геопозицию и домашний экран владелец выдаёт сам. */
    fun grantAutomatic() {
        backend.access.refresh()
        if (backend.access.state.value[AccessItem.MEDIA] != true) grant(AccessItem.MEDIA)
    }

    val access: StateFlow<AccessState> by lazy(NONE) {
        combine(
            backend.shell.state,
            backend.slots.states,
            backend.vehicle.state,
            combine(backend.access.state, backend.access.home, ::Pair),
            combine(granting, channelWait, backend.shell.manualBoots, ::Triple),
            ::accessState,
        ).shared(
            accessState(
                backend.shell.state.value,
                backend.slots.states.value,
                backend.vehicle.state.value,
                backend.access.state.value to backend.access.home.value,
                Triple(emptySet(), channelWaitNow(), backend.shell.manualBoots.value),
            ),
        )
    }

    // --- настройки и ярлыки ---

    fun updateSettings(change: (LauncherSettings) -> LauncherSettings) {
        scope.launch { backend.settings.update(change) }
    }

    val shortcuts = ShortcutsEditor(backend.settings, scope) { undo -> showToast(Message.ShortcutRemoved, onAction = undo) }

    fun editCar(field: CarField, shown: Float) = updateSettings { settings ->
        val vehicle = settings.vehicle
        // Число вне границ не сохраняется.
        settings.copy(vehicle = vehicle.copy(car = vehicle.car.edit(field, shown, vehicle.pressureUnit) ?: vehicle.car))
    }

    fun resetCar(field: CarField) = resetEdits { it.reset(field) }

    fun chooseCar(trimId: String) = resetEdits { it.choose(trimId) }

    /** Правки пропадают от одного касания, поэтому их можно вернуть. */
    private fun resetEdits(change: (CarSettings) -> CarSettings) {
        scope.launch {
            var previous = CarSettings()
            backend.settings.update {
                previous = it.vehicle.car
                it.copy(vehicle = it.vehicle.copy(car = change(previous)))
            }
            if (!previous.hasEdits) return@launch
            showToast(Message.CarEditsReset) {
                updateSettings { it.copy(vehicle = it.vehicle.copy(car = previous)) }
            }
        }
    }

    val commandTrial = CommandTrial(backend.vehicle, scope)

    fun setFavorite(stationId: String, favorite: Boolean) {
        scope.launch {
            if (favorite) backend.stations.addFavorite(stationId) else backend.stations.removeFavorite(stationId)
        }
    }

    fun renameStation(stationId: String, name: String) {
        scope.launch { backend.stations.renameFavorite(stationId, name) }
    }

    // --- сети ---

    fun toggleRadio(radio: Radio) {
        val state = if (radio == Radio.WIFI) backend.connectivity.wifi.value else backend.connectivity.bluetooth.value
        when (state) {
            RadioState.ON -> setRadio(radio, enabled = false)
            RadioState.OFF -> setRadio(radio, enabled = true)
            RadioState.TURNING, RadioState.UNKNOWN -> Unit
        }
    }

    /** Пока команда в пути, повторный тап вторую не отправляет. */
    fun setRadio(radio: Radio, enabled: Boolean) {
        if (radio in radiosInFlight.value) return
        radiosInFlight.update { it + radio }
        dismissToast()
        scope.launch {
            val confirmed = try {
                when (radio) {
                    Radio.WIFI -> backend.connectivity.setWifi(enabled)
                    Radio.BLUETOOTH -> backend.connectivity.setBluetooth(enabled)
                }
            } finally {
                radiosInFlight.update { it - radio }
            }
            if (confirmed) return@launch
            // Сеть могла переключиться позже, чем её ждали: рядом с уже горящей кнопкой сообщение было бы неправдой.
            val state = if (radio == Radio.WIFI) backend.connectivity.wifi else backend.connectivity.bluetooth
            val asked = if (enabled) RadioState.ON else RadioState.OFF
            showToast(Message.RadioFailed(radio, enabled), until = { state.first { it == asked } }) { setRadio(radio, enabled) }
        }
    }

    fun reconnect() {
        scope.launch { backend.shell.reconnect() }
    }

    /** Владелец нажал «Подключить», идёт его попытка. */
    private val isTrying = MutableStateFlow(false)

    /** Запустились или потеряли канал недавно: дуга ещё уместна. Отсчёт идёт не с запуска, см. [onBuilt]. */
    private val isLossRecent: MutableStateFlow<Boolean> by lazy(NONE) {
        MutableStateFlow(true).also { isRecent ->
            scope.launch {
                backend.shell.state.map { it is ShellState.Ready }.distinctUntilChanged().collectLatest { isReady ->
                    isRecent.value = !isReady
                    if (isReady) return@collectLatest
                    delay(SELF_CONNECT_SHOWN_MS)
                    isRecent.value = false
                }
            }
        }
    }

    /**
     * Экран собран. Отсчёт начинает тот, кто спросил первым, а если никто, то он сам теперь: раньше эта работа
     * задержала бы экран. Совсем без спроса нельзя: «Доступ», открытый через час, обещал бы, что канал вот-вот
     * вернётся.
     */
    fun onBuilt() {
        isLossRecent
    }

    /** Чего ждать, пока канал закрыт. Фоновые попытки на вид не влияют: иначе кнопки прыгали бы раз в минуту. */
    val channelWait: Flow<ChannelWait> by lazy(NONE) {
        combine(isTrying, backend.shell.state, backend.shell.isRecovering, isLossRecent, ::channelWait).distinctUntilChanged()
    }

    /** То же сейчас. С него начинает экран: прошлое значение на кадр показало бы то, чего уже нет. */
    fun channelWaitNow(): ChannelWait =
        channelWait(isTrying.value, backend.shell.state.value, backend.shell.isRecovering.value, isLossRecent.value)

    /**
     * «Подключить» — одна кнопка на всех экранах, и подключает она сразу. Пока попытка идёт, вторая не начинается.
     * Порт так и закрыт: его открывают руками, и на стоянке показывается инструкция.
     */
    fun connect() {
        if (!isTrying.compareAndSet(expect = false, update = true)) return
        scope.launch {
            val result = try {
                backend.shell.reconnect()
            } finally {
                isTrying.value = false
            }
            if (result !is ShellState.Unavailable) return@launch
            // Владелец только что убедился сам: дальше показывать «подключается» незачем.
            isLossRecent.value = false
            if (result.reason == ShellState.UnavailableReason.PORT_CLOSED && !isDriving.value) setup.open()
        }
    }

    // --- команды машине ---

    private val _commandsInFlight = MutableStateFlow(emptySet<VehicleCommandId>())
    val commandsInFlight: StateFlow<Set<VehicleCommandId>> = _commandsInFlight.asStateFlow()

    /** Плитка меняет состояние на противоположное. Закрытые окна открываются на проветривание. */
    fun toggle(tile: ActionTile) = when (tile.command) {
        VehicleCommandId.TRUNK -> send(VehicleCommand.SetTrunk(open = !tile.isOn))
        VehicleCommandId.WINDOWS ->
            send(VehicleCommand.SetWindows(if (tile.isOn) WindowsPosition.CLOSED else WindowsPosition.VENT))

        VehicleCommandId.SUNSHADE -> send(VehicleCommand.SetSunshade(open = !tile.isOn))
        VehicleCommandId.STEERING_HEAT -> send(VehicleCommand.SetSteeringHeat(on = !tile.isOn))
        else -> Unit
    }

    fun setSeatHeat(level: Int) = send(VehicleCommand.SetSeatHeat(level, Seat.DRIVER))

    /** Плитка ждёт подтверждения от машины. Новое состояние берётся только из показаний. */
    fun send(command: VehicleCommand) {
        if (command.id in commandsInFlight.value) return
        _commandsInFlight.update { it + command.id }
        dismissToast()
        scope.launch {
            val result = try {
                backend.vehicle.send(command)
            } finally {
                _commandsInFlight.update { it - command.id }
            }
            if (result != CommandResult.Confirmed) showToast(Message.CommandFailed(command.id)) { send(command) }
        }
    }

    // --- сообщения ---

    private val _toast = MutableStateFlow<ShellToast?>(null)
    val toast: StateFlow<ShellToast?> = _toast.asStateFlow()

    private var toastJob: Job? = null
    private var toastId = 0L

    /**
     * Новое сообщение заменяет прежнее.
     *
     * @param until возвращается, когда сообщение перестало быть правдой: оно уходит, не дожидаясь срока
     */
    fun showToast(message: Message, until: suspend () -> Unit = { awaitCancellation() }, onAction: () -> Unit) {
        toastJob?.cancel()
        _toast.value = ShellToast(++toastId, message) {
            dismissToast()
            onAction()
        }
        toastJob = scope.launch {
            withTimeoutOrNull(BetterMotion.TOAST) { until() }
            _toast.value = null
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _toast.value = null
    }

    private fun <T> Flow<T>.shared(initial: T): StateFlow<T> =
        distinctUntilChanged().stateIn(scope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), initial)

    companion object {
        private const val MINUTE_MS = 60_000L

        /** Сколько показывать, что лаунчер подключается сам. Взято без замера, уточняется на машине. */
        const val SELF_CONNECT_SHOWN_MS = 60_000L

        /** Пауза переживает поворот состояния экрана, но не держит чтение машины в фоне. */
        private const val STOP_AFTER_MS = 1_000L
    }
}

/** Столько включений подряд доступ вернулся только после нажатия: значит, так будет и дальше. Раздел 5.7 UI-спеки. */
private const val MANUAL_BOOTS_SHOWN = 2

private fun accessState(
    shell: ShellState,
    slots: Map<SlotId, SlotState>,
    vehicle: VehicleState,
    granted: Pair<Map<AccessItem, Boolean>, HomeState>,
    channel: Triple<Set<AccessItem>, ChannelWait, Int>,
) = AccessState(
    shell = shell,
    windowsWork = shell is ShellState.Ready &&
        slots.values.none { it is SlotState.Lost && it.reason == SlotFailure.DISPLAY_FAILED },
    vehicleResponds = listOf(vehicle.battery, vehicle.doors, vehicle.tyres).any { it.freshOrNull() != null },
    granted = granted.first,
    home = granted.second,
    granting = channel.first,
    wait = channel.second,
    isUntilReboot = channel.third >= MANUAL_BOOTS_SHOWN,
)

fun chargeSummary(settings: LauncherSettings, vehicle: VehicleState, today: LocalDate): ChargeSummary? =
    ChargeCalculator.summary(
        state = vehicle,
        today = today,
        thresholdPercent = settings.vehicle.chargeThresholdPercent,
        car = settings.vehicle.car.specs,
    )

/** @param dayNight последнее известное значение машины, `null` до первого ответа */
fun themeSpec(settings: LauncherSettings, dayNight: DayNight?, systemDark: Boolean): ThemeSpec {
    val look = settings.appearance
    val dark = when (look.variant) {
        ThemeVariant.DARK -> true
        ThemeVariant.LIGHT -> false
        ThemeVariant.AUTO -> if (dayNight == null) systemDark else dayNight == DayNight.NIGHT
    }
    return look.toThemeSpec(isLight = !dark)
}

private fun AppearanceSettings.toThemeSpec(isLight: Boolean) = ThemeSpec(
    family = when (theme) {
        ShellTheme.RIVIAN -> ThemeFamily.RIVIAN
        ShellTheme.HYPEROS -> ThemeFamily.HYPEROS
    },
    isLight = isLight,
    accent = Accent.valueOf(accent.name),
    glowPercent = glowPercent,
    blur = backgroundBlur,
    slotHalo = slotHalo,
)
