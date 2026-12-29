package dev.better.launcher.shell

import dev.better.core.data.BackendServices
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.settings.AppearanceSettings
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.ShellTheme
import dev.better.core.data.settings.ThemeVariant
import dev.better.core.design.theme.Accent
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.vehicle.charge.BatteryProfile
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.charge.ChargeSummary
import dev.better.core.vehicle.model.DayNight
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull
import dev.better.launcher.menu.MenuState
import dev.better.launcher.menu.menuState
import dev.better.launcher.menu.radioUi
import dev.better.launcher.shell.ShellToast.Message
import dev.better.launcher.shell.ShellToast.Radio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Состояние оболочки: навигация, меню, тема, сообщения. Не знает о Compose и `Context`,
 * поэтому проверяется обычными тестами.
 *
 * @param scope живёт столько же, сколько экран, и работает в главном потоке
 */
class ShellModel(val backend: BackendServices, private val scope: CoroutineScope, private val clock: Clock) {

    // --- навигация ---

    private val _navigation = MutableStateFlow(ShellNavigation())
    val navigation: StateFlow<ShellNavigation> = _navigation.asStateFlow()

    fun navigate(transition: ShellNavigation.() -> ShellNavigation) = _navigation.update(transition)

    /** Кнопка «Назад» штатной панели. */
    fun back() {
        val next = navigation.value.back()
        if (next != null) _navigation.value = next else backend.slots.collapse()
    }

    /** Кнопка «Домой» штатной панели: закрывает всё и возвращает два слота. */
    fun home() {
        navigate { home() }
        backend.slots.collapse()
    }

    // --- движение ---

    val isDriving: StateFlow<Boolean> = backend.vehicle.state.isDriving().shared(false)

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

    private fun currentMinute(): LocalDateTime = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)

    // --- тема ---

    private val systemInDarkTheme = MutableStateFlow(true)

    fun onSystemThemeChanged(dark: Boolean) {
        systemInDarkTheme.value = dark
    }

    val theme: StateFlow<ThemeSpec> = combine(
        backend.settings.settings,
        backend.vehicle.state,
        systemInDarkTheme,
        ::themeSpec,
    ).shared(themeSpec(backend.settings.settings.value, backend.vehicle.state.value, systemInDarkTheme.value))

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
            if (!confirmed) showToast(Message.RadioFailed(radio, enabled)) { setRadio(radio, enabled) }
        }
    }

    // --- сообщения ---

    private val _toast = MutableStateFlow<ShellToast?>(null)
    val toast: StateFlow<ShellToast?> = _toast.asStateFlow()

    private var toastJob: Job? = null
    private var toastId = 0L

    /** Новое сообщение заменяет прежнее. */
    fun showToast(message: Message, onAction: () -> Unit) {
        toastJob?.cancel()
        _toast.value = ShellToast(++toastId, message) {
            dismissToast()
            onAction()
        }
        toastJob = scope.launch {
            delay(BetterMotion.TOAST)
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

        /** Пауза переживает поворот состояния экрана, но не держит чтение машины в фоне. */
        private const val STOP_AFTER_MS = 1_000L
    }
}

fun chargeSummary(settings: LauncherSettings, vehicle: VehicleState, today: LocalDate): ChargeSummary? =
    ChargeCalculator.summary(
        state = vehicle,
        today = today,
        thresholdPercent = settings.vehicle.chargeThresholdPercent,
        battery = BatteryProfile(usableCapacityKwh = settings.vehicle.usableCapacityKwh),
    )

fun themeSpec(settings: LauncherSettings, vehicle: VehicleState, systemDark: Boolean): ThemeSpec {
    val look = settings.appearance
    val dark = when (look.variant) {
        ThemeVariant.DARK -> true
        ThemeVariant.LIGHT -> false
        ThemeVariant.AUTO -> vehicle.dayNight.freshOrNull()?.let { it == DayNight.NIGHT } ?: systemDark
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
