package dev.better.core.data.startup

import android.content.Intent
import android.view.MotionEvent
import android.view.Surface
import dev.better.core.data.BackendServices
import dev.better.core.data.MockControls
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.AccessRepository
import dev.better.core.data.access.HomeState
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.apps.InstalledAppsRepository
import dev.better.core.data.connectivity.ConnectivityRepository
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.media.MediaPlayer
import dev.better.core.data.media.MediaRepository
import dev.better.core.data.media.MediaState
import dev.better.core.data.settings.SettingsRepository
import dev.better.core.data.stations.StationItem
import dev.better.core.data.stations.StationStatus
import dev.better.core.data.stations.StationsRepository
import dev.better.core.data.stations.StationsState
import dev.better.core.data.weather.WeatherRepository
import dev.better.core.data.weather.WeatherState
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotsConfig
import dev.better.core.pip.statesBeforeStart
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.CommandCheck
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.source.DefaultVehicleDataRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Бэкенд, который не задерживает первый кадр: сразу готовы только настройки и раскладка слотов.
 *
 * Остальное собирает [build] в [background]: начинает после [onWindowShown], чтобы до появления окна не отнимать
 * процессор, и отдаёт экрану в [onFirstFrame]. До этого состояния те же, что при отсутствующих данных, действия ждут
 * в очереди. Корутины служб должны работать через [gate].
 */
internal class LateBackend(
    private val scope: CoroutineScope,
    private val background: CoroutineDispatcher,
    private val gate: StartGate,
    override val settings: SettingsRepository,
    slots: SlotsConfig,
    private val earlyMock: MockControls,
    /** Завершается вместе с [onScreenBuilt]: служба, работа которой задержала бы экран, ждёт его сама. */
    private val screenBuilt: CompletableDeferred<Unit> = CompletableDeferred(),
    private val build: () -> BackendServices,
) : BackendServices {

    private val lateVehicle = Late<VehicleDataRepository>()
    private val lateSlots = Late<SlotController>()
    private val lateConnectivity = Late<ConnectivityRepository>()
    private val lateStations = Late<StationsRepository>()
    private val lateWeather = Late<WeatherRepository>()
    private val lateApps = Late<InstalledAppsRepository>()
    private val lateMedia = Late<MediaRepository>()
    private val lateAccess = Late<AccessRepository>()
    private val lateShell = Late<ShellCommandExecutor>()
    private val lateRest = Late<BackendServices>()

    private var isExpected = false

    /** Службы собраны и прошли свой первый шаг. Экран о них ещё не знает. */
    private val services = scope.async(start = CoroutineStart.LAZY) {
        val built = withContext(background) { build() }
        gate.open()
        // В конец очереди главного потока: накопленные корутины служб идут первыми, как при обычном создании.
        yield()
        built
    }

    init {
        // Процесс могла поднять система без экрана. Тогда спешить некуда, но и ждать кадра бесконечно нельзя.
        scope.launch {
            delay(WITHOUT_SCREEN_MS)
            onFirstFrame()
        }
    }

    override fun onWindowShown() {
        services.start()
    }

    /** Готовые службы экран получает тут же, до следующего кадра: иначе он собрал бы меню и слоты дважды. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onFirstFrame() {
        if (isExpected) return
        isExpected = true
        if (services.isCompleted) handOver(services.getCompleted()) else scope.launch { handOver(services.await()) }
    }

    override fun onScreenBuilt() {
        screenBuilt.complete(Unit)
    }

    /** Слоты первыми: в них карта. */
    private fun handOver(services: BackendServices) {
        lateShell.complete(services.shell)
        lateSlots.complete(services.slots)
        lateApps.complete(services.apps)
        lateVehicle.complete(services.vehicle)
        lateMedia.complete(services.media)
        lateWeather.complete(services.weather)
        lateStations.complete(services.stations)
        lateConnectivity.complete(services.connectivity)
        lateAccess.complete(services.access)
        lateRest.complete(services)
    }

    override val vehicle: VehicleDataRepository = LateVehicle(lateVehicle, settings.settings.value.sources.vehicle)
    override val slots: SlotController = LateSlots(lateSlots, slots)
    override val connectivity: ConnectivityRepository = LateConnectivity(lateConnectivity)
    override val stations: StationsRepository = LateStations(lateStations)
    override val weather: WeatherRepository = LateWeather(lateWeather)
    override val apps: InstalledAppsRepository = LateApps(lateApps)
    override val media: MediaRepository = LateMedia(lateMedia)
    override val access: AccessRepository = LateAccess(lateAccess)
    override val shell: ShellCommandExecutor = LateShell(lateShell)
    override val restartRequired: StateFlow<Boolean> = lateRest.state(false) { it.restartRequired }
    override val mock: MockControls get() = lateRest.now?.mock ?: earlyMock

    companion object {
        const val WITHOUT_SCREEN_MS = 30_000L
    }
}

private class LateVehicle(private val late: Late<VehicleDataRepository>, saved: VehicleSource) : VehicleDataRepository {
    override val state = late.state(VehicleState()) { it.state }
    override val source = late.state(saved) { it.source }
    override val commandAvailability = late.state(DefaultVehicleDataRepository.NOTHING_ALLOWED) { it.commandAvailability }
    override val commandChecks = late.state(DefaultVehicleDataRepository.NOTHING_TESTED) { it.commandChecks }

    override suspend fun setSource(source: VehicleSource) = late.await().setSource(source)
    override suspend fun send(command: VehicleCommand): CommandResult = late.await().send(command)
    override suspend fun tryCommand(command: VehicleCommand): CommandResult = late.await().tryCommand(command)
    override suspend fun recordCheck(id: VehicleCommandId, result: CommandCheck) = late.await().recordCheck(id, result)
}

private class LateSlots(private val late: Late<SlotController>, saved: SlotsConfig) : SlotController {

    private class Attached(val surface: Surface, val widthPx: Int, val heightPx: Int, val densityDpi: Int)

    /** В очередь поверхности не ставятся: к готовности часть из них уже закрыта, нужны только последние. */
    private val attached = mutableMapOf<SlotId, Attached>()

    init {
        late.act { slots ->
            attached.forEach { (slot, it) -> slots.attachSurface(slot, it.surface, it.widthPx, it.heightPx, it.densityDpi) }
            attached.clear()
        }
    }

    override val states = late.state(saved.statesBeforeStart()) { it.states }
    override val config = late.state(saved) { it.config }
    override val expanded = late.state<SlotId?>(null) { it.expanded }
    override val lastTouched = late.state<SlotId?>(null) { it.lastTouched }

    override fun setRatio(ratio: SlotRatio) = late.act { it.setRatio(ratio) }
    override fun swapSides() = late.act { it.swapSides() }
    override fun expand(slot: SlotId) = late.act { it.expand(slot) }
    override fun collapse() = late.act { it.collapse() }
    override fun assign(slot: SlotId, app: ComponentRef?) = late.act { it.assign(slot, app) }
    override fun showWidgets(slot: SlotId) = late.act { it.showWidgets(slot) }
    override fun showApp(slot: SlotId) = late.act { it.showApp(slot) }
    override fun configure(slot: SlotId, transform: (SlotConfig) -> SlotConfig) = late.act { it.configure(slot, transform) }
    override fun restart(slot: SlotId) = late.act { it.restart(slot) }
    override fun retry(slot: SlotId) = late.act { it.retry(slot) }
    override fun back(slot: SlotId) = late.act { it.back(slot) }
    override fun onWidgetsTouched() = late.act { it.onWidgetsTouched() }
    override fun openInSystem(slot: SlotId) = late.act { it.openInSystem(slot) }
    override fun onHostVisibilityChanged(visible: Boolean) = late.act { it.onHostVisibilityChanged(visible) }
    override fun backInLastTouched(): Boolean = late.now?.backInLastTouched() ?: false

    override fun attachSurface(slot: SlotId, surface: Surface, widthPx: Int, heightPx: Int, densityDpi: Int) {
        late.now?.let { return it.attachSurface(slot, surface, widthPx, heightPx, densityDpi) }
        attached[slot] = Attached(surface, widthPx, heightPx, densityDpi)
    }

    override fun detachSurface(slot: SlotId, surface: Surface) {
        late.now?.let { return it.detachSurface(slot, surface) }
        if (attached[slot]?.surface === surface) attached -= slot
    }

    override fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean = late.now?.dispatchTouch(slot, event) ?: false
}

private class LateConnectivity(private val late: Late<ConnectivityRepository>) : ConnectivityRepository {
    override val wifi = late.state(RadioState.UNKNOWN) { it.wifi }
    override val bluetooth = late.state(RadioState.UNKNOWN) { it.bluetooth }
    override suspend fun setWifi(enabled: Boolean): Boolean = late.await().setWifi(enabled)
    override suspend fun setBluetooth(enabled: Boolean): Boolean = late.await().setBluetooth(enabled)
}

private class LateStations(private val late: Late<StationsRepository>) : StationsRepository {
    override val state = late.state(StationsState()) { it.state }
    override suspend fun refresh() = late.await().refresh()
    override suspend fun catalog(): Result<List<StationItem>> = late.await().catalog()
    override suspend fun addFavorite(stationId: String) = late.await().addFavorite(stationId)
    override suspend fun renameFavorite(stationId: String, name: String?) = late.await().renameFavorite(stationId, name)
    override suspend fun removeFavorite(stationId: String) = late.await().removeFavorite(stationId)

    /** До готовности станций на экране нет, спросить о них нечем. */
    override fun navigationIntent(station: StationStatus): Intent? = late.now?.navigationIntent(station)
}

private class LateWeather(private val late: Late<WeatherRepository>) : WeatherRepository {
    override val state = late.state<WeatherState>(WeatherState.Loading) { it.state }
    override suspend fun refresh() = late.await().refresh()
}

private class LateApps(private val late: Late<InstalledAppsRepository>) : InstalledAppsRepository {
    override val apps = late.state<List<InstalledApp>?>(null) { it.apps }
    override val known = late.state<List<InstalledApp>?>(null) { it.known }

    /** Ответ до готовности — «открывается»: приложение откроется, когда службы соберутся. */
    override fun launch(component: ComponentRef): Boolean {
        late.now?.let { return it.launch(component) }
        late.act { it.launch(component) }
        return true
    }
}

private class LateMedia(private val late: Late<MediaRepository>) : MediaRepository {
    override val state = late.state<MediaState>(MediaState.Loading) { it.state }
    override val players = late.state<List<MediaPlayer>>(emptyList()) { it.players }
    override val canStartHidden = late.state(true) { it.canStartHidden }
    override fun playPause() = late.act { it.playPause() }
    override fun next() = late.act { it.next() }
    override fun previous() = late.act { it.previous() }
    override fun seekTo(positionMs: Long) = late.act { it.seekTo(positionMs) }
    override fun select(packageName: String) = late.act { it.select(packageName) }
}

private class LateAccess(private val late: Late<AccessRepository>) : AccessRepository {
    override val state = late.state<Map<AccessItem, Boolean>>(emptyMap()) { it.state }
    override val home = late.state(HomeState.BETTER) { it.home }
    override fun refresh() = late.act { it.refresh() }

    /** До готовности неизвестно, выдан ли доступ: спросивший мог просто не знать, что он уже есть. */
    override suspend fun grant(item: AccessItem): Boolean {
        val wasUnknown = late.now == null
        val access = late.await()
        return if (wasUnknown && access.state.value[item] == true) true else access.grant(item)
    }
}

private class LateShell(private val late: Late<ShellCommandExecutor>) : ShellCommandExecutor {
    override val state = late.state<ShellState>(ShellState.Connecting) { it.state }
    override val isRecovering = late.state(true) { it.isRecovering }
    override val manualBoots = late.state(0) { it.manualBoots }
    override suspend fun exec(command: ShellCommand): ShellResult = late.await().exec(command)
    override suspend fun reconnect(): ShellState = late.await().reconnect()
}
