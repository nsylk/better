@file:OptIn(ExperimentalForInheritanceCoroutinesApi::class)

package dev.better.launcher.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.better.core.data.BackendServices
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.AccessRepository
import dev.better.core.data.access.HomeState
import dev.better.core.data.apps.InstalledAppsRepository
import dev.better.core.data.settings.AppearanceSettings
import dev.better.core.data.settings.FavoriteStation
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.ShellTheme
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.ThemeVariant
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.settings.WidgetMode
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotsConfig
import dev.better.core.pip.appOrNull
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.car.CarCatalog
import dev.better.core.vehicle.car.CarModel
import dev.better.core.vehicle.car.CarTrim
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.VehicleState
import dev.better.launcher.apps.icons.LocalIconPacks
import dev.better.launcher.settings.LocalCarModels
import dev.better.launcher.shell.LauncherEnvironment
import dev.better.launcher.shell.LocalLauncherEnvironment
import dev.better.launcher.shell.ShellModel
import dev.better.launcher.shell.ShellScreen
import dev.better.launcher.slots.LocalBlurContext
import dev.better.launcher.slots.LocalSlotPreviews
import dev.better.launcher.slots.SlotPreviews
import dev.better.launcher.ui.LocalBuildClock
import dev.better.launcher.ui.LocalIconLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.coroutines.EmptyCoroutineContext

/** Код темы из имён артбордов. */
enum class ThemeCode(val theme: ShellTheme, val variant: ThemeVariant) {
    RD(ShellTheme.RIVIAN, ThemeVariant.DARK),
    RL(ShellTheme.RIVIAN, ThemeVariant.LIGHT),
    HD(ShellTheme.HYPEROS, ThemeVariant.DARK),
    HL(ShellTheme.HYPEROS, ThemeVariant.LIGHT),
}

object Screens {
    val root = File(System.getProperty("better.root") ?: "..")

    /** Фильтр имён артбордов. `null` — снимки не заказаны. */
    val filter: Regex? = System.getProperty("better.screens")?.let { if (it == "all") Regex(".*") else Regex(it) }
    val outputDir = File(System.getProperty("better.screens.dir") ?: "build/screens")

    /** Время с макетов: 09:41, вторник 29. */
    val clock: Clock = Clock.fixed(Instant.parse("2026-12-29T09:41:00Z"), ZoneOffset.UTC)

    private fun asset(name: String): Bitmap =
        BitmapFactory.decodeFile(File(root, "design/canvas/assets/$name").path)

    private val music by lazy { asset("slot-music2.jpg") }
    private val map by lazy { asset("slot-nav2.jpg") }
    private val barDark by lazy { asset("dilink-bar.png") }
    private val barLight by lazy { asset("dilink-bar-light.png") }

    /** Окна Яндекс Музыки и Навигатора с макетов: в Mock живой картинки нет. */
    val previews = SlotPreviews { app -> if (app.packageName.contains("music")) music else map }

    fun stockBar(theme: ThemeCode) = if (theme.variant == ThemeVariant.LIGHT) barLight else barDark
}

/** Настройки с макетов: три избранные станции, первый запуск пройден. */
private fun canvasSettings(theme: ThemeCode) = LauncherSettings(
    appearance = AppearanceSettings(theme = theme.theme, variant = theme.variant),
    favoriteStations = (1..3).map { FavoriteStation("mock-$it") },
    setupDone = true,
)

/** Оболочка на Mock-данных. Время идёт вручную через [advance]. */
class ShellFixture(
    theme: ThemeCode,
    scenario: VehicleScenario = VehicleScenario.NORMAL,
    settings: (LauncherSettings) -> LauncherSettings = { it },
    decorate: (BackendServices) -> BackendServices = { it },
) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val backend: BackendServices = decorate(
        BackendServices.mock(
            scope,
            Screens.clock,
            canvasSettings(theme)
                .let { it.copy(sources = it.sources.copy(mockScenario = scenario)) }
                .let(settings),
        ),
    )
    val model = ShellModel(backend, scope, Screens.clock)

    /** Каталог автомобилей, который видит экран. */
    var cars: List<CarModel> = CarCatalog.models

    /** Включает виджеты в слоте. Невыбранные остаются в наборе выключенными. */
    fun showWidgets(
        slot: SlotId,
        shown: SlotWidget,
        all: List<SlotWidget> = SlotWidget.entries,
        isPinned: Boolean = false,
    ) {
        backend.slots.showWidgets(slot)
        model.updateWidgets { set ->
            set.copy(
                items = (all + (SlotWidget.entries - all.toSet())).map { Toggleable(it, it in all) },
                mode = if (isPinned) WidgetMode.SINGLE else WidgetMode.CAROUSEL,
                current = shown,
            )
        }
        // На устройстве набор прочитан до каркаса. Без подписчика модель отдала бы экрану прежнее значение.
        scope.launch { model.widgets.first { it?.shown == shown } }
    }

    fun advance(duration: Duration) = shadowOf(Looper.getMainLooper()).idleFor(duration)

    override fun close() = scope.cancel()
}

/** Показывает оболочку 1280 × 720 dp со штатной панелью. */
fun ComposeContentTestRule.showShell(
    theme: ThemeCode,
    fixture: ShellFixture,
    environment: LauncherEnvironment = LauncherEnvironment.Inert,
    buildClock: () -> Long = { 0L },
) {
    mainClock.autoAdvance = false
    setContent {
        CompositionLocalProvider(
            LocalSlotPreviews provides Screens.previews,
            LocalBlurContext provides EmptyCoroutineContext,
            LocalIconLoader provides GlyphIcons,
            LocalIconPacks provides GlyphIcons,
            LocalLauncherEnvironment provides environment,
            LocalCarModels provides fixture.cars,
            LocalBuildClock provides buildClock,
        ) {
            Box(Modifier.fillMaxSize()) {
                ShellScreen(fixture.model, WindowInsets(bottom = 64.dp))
                Image(
                    Screens.stockBar(theme).asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp),
                    contentScale = ContentScale.FillBounds,
                )
            }
        }
    }
}

/** Сохраняет кадр 1920 × 1080 после того, как слоты запустились, а [arrange] привёл экран к нужному виду. */
fun ComposeContentTestRule.shoot(
    name: String,
    theme: ThemeCode,
    fixture: ShellFixture,
    arrange: ShellFixture.() -> Unit = {},
) {
    showShell(theme, fixture)
    settle(fixture)
    fixture.arrange()
    settle(fixture)
    save(name, theme)
    fixture.close()
}

/** Первый кадр после запуска: время не идёт, и очередь сборки ещё не началась. */
fun ComposeContentTestRule.shootFirstFrame(name: String, theme: ThemeCode, fixture: ShellFixture) {
    showShell(theme, fixture)
    save(name, theme)
    fixture.close()
}

/** Кадр 1280 × 720 dp с произвольным содержимым: ряды вариантов одного элемента. */
fun ComposeContentTestRule.shoot(name: String, theme: ThemeCode, content: @Composable () -> Unit) {
    mainClock.autoAdvance = false
    setContent(content)
    mainClock.advanceTimeBy(500)
    save(name, theme)
}

/** PNG остаётся в `build`, в репозиторий идёт WebP: кадр с картой в PNG занимает больше мегабайта. */
fun ComposeContentTestRule.save(name: String, theme: ThemeCode) {
    val png = File("build/screens/$name-${theme.name}.png")
    onRoot().captureRoboImage(png)
    val frame = checkNotNull(BitmapFactory.decodeFile(png.path)) { "Кадр не записан: $png" }
    check(frame.width == 1920 && frame.height == 1080) { "Размер кадра ${frame.width} × ${frame.height}" }
    Screens.outputDir.mkdirs()
    File(Screens.outputDir, "$name-${theme.name}.webp").outputStream().use {
        check(frame.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, it))
    }
}

private const val WEBP_QUALITY = 88

/** Список приложений с артборда `Apps-List` и способы, которыми они открывались. */
fun BackendServices.withCanvasApps(): BackendServices {
    val source = slots
    return object : BackendServices by this {
        override val apps = object : InstalledAppsRepository {
            override val apps = MutableStateFlow(CanvasApps.all)
            override fun launch(component: ComponentRef) = true
        }
        override val slots = object : SlotController by source {
            override val config = object : StateFlow<SlotsConfig> by source.config {
                override val value get() = source.config.value.copy(lastOpenModes = CanvasApps.openModes)
                override suspend fun collect(collector: FlowCollector<SlotsConfig>): Nothing =
                    source.config.collect { collector.emit(it.copy(lastOpenModes = CanvasApps.openModes)) }
            }
        }
    }
}

/** Каталог с артборда `Settings-Car-List`: три модели, у первой две комплектации. */
object CanvasCars {
    private val song = CarCatalog.models.first()
    private val flagship = song.trims.first()
    private val second = CarTrim(
        "trim-2",
        "Комплектация 2",
        flagship.specs.copy(capacityKwh = 71.8f, fastChargeKw = 90f),
        emptyMap(),
    )

    val models = listOf(song.copy(trims = song.trims + second)) +
        (2..3).map { CarModel("car-$it", "Автомобиль $it", listOf(second.copy(id = "car-$it-trim"))) }
}

/** better ещё не назначен домашним экраном. */
fun BackendServices.withoutHome(): BackendServices {
    val source = access
    return object : BackendServices by this {
        override val access = object : AccessRepository by source {
            override val state = MutableStateFlow(source.state.value + (AccessItem.HOME to false))
            override val home = MutableStateFlow(HomeState.OTHER)
        }
    }
}

/** Возвращает ли лаунчер закрытый канал сам. */
fun BackendServices.withRecovering(isRecovering: Boolean): BackendServices {
    val source = shell
    return object : BackendServices by this {
        override val shell = object : ShellCommandExecutor by source {
            override val isRecovering = MutableStateFlow(isRecovering)
        }
    }
}

/** Сколько включений подряд доступ вернулся только после нажатия. */
fun BackendServices.withManualBoots(count: Int): BackendServices {
    val source = shell
    return object : BackendServices by this {
        override val shell = object : ShellCommandExecutor by source {
            override val manualBoots = MutableStateFlow(count)
        }
    }
}

/** Подменяет состояние одного слота, второй работает как обычно. */
fun BackendServices.withSlot(slot: SlotId, state: (ComponentRef) -> SlotState): BackendServices {
    val source = slots
    return object : BackendServices by this {
        override val slots = object : SlotController by source {
            override val states = object : StateFlow<Map<SlotId, SlotState>> by source.states {
                override val value get() = replaced(source.states.value)
                override suspend fun collect(collector: FlowCollector<Map<SlotId, SlotState>>): Nothing =
                    source.states.collect { collector.emit(replaced(it)) }
            }

            private fun replaced(states: Map<SlotId, SlotState>) =
                states.mapValues { (id, current) ->
                    if (id == slot) current.appOrNull?.let(state) ?: current else current
                }
        }
    }
}

/** Показания машины, которых нет среди сценариев Mock. */
fun BackendServices.withVehicle(change: (VehicleState) -> VehicleState): BackendServices {
    val source = vehicle
    return object : BackendServices by this {
        override val vehicle = object : VehicleDataRepository by source {
            override val state = object : StateFlow<VehicleState> by source.state {
                override val value get() = change(source.state.value)
                override suspend fun collect(collector: FlowCollector<VehicleState>): Nothing =
                    source.state.collect { collector.emit(change(it)) }
            }
        }
    }
}

/** Команда, на которую машина не отвечает: плитка остаётся в ожидании. */
fun BackendServices.withHangingCommand(id: VehicleCommandId): BackendServices {
    val source = vehicle
    return object : BackendServices by this {
        override val vehicle = object : VehicleDataRepository by source {
            override suspend fun send(command: VehicleCommand): CommandResult =
                if (command.id == id) awaitCancellation() else source.send(command)
        }
    }
}

/** Слоты запускаются около секунды, переходы идут до 600 мс. */
private fun ComposeContentTestRule.settle(fixture: ShellFixture) = advanceBoth(fixture, steps = 4)

/** Время оболочки и время анимаций идут вместе. */
fun ComposeContentTestRule.advanceBoth(fixture: ShellFixture, steps: Int = 3) {
    repeat(steps) {
        fixture.advance(Duration.ofSeconds(1))
        mainClock.advanceTimeBy(1_000)
    }
}
