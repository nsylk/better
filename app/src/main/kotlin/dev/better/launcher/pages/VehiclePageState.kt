package dev.better.launcher.pages

import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.VehicleTab
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.command.CommandAvailability
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.model.DrivingStats
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.VehicleAlert
import dev.better.core.vehicle.model.VehicleSignal
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.Wheel
import dev.better.core.vehicle.model.Windows
import dev.better.core.vehicle.model.alerts
import dev.better.core.vehicle.model.freshOrNull
import dev.better.core.vehicle.model.valueOrNull
import java.time.Instant
import kotlin.math.roundToInt

data class VehiclePageState(
    val tabs: List<VehicleTab>,
    val selected: VehicleTab,
    val content: Content,
    val wide: Wide,
) {
    /**
     * Широкий виджет: «Сводка» всегда слева, остальные вкладки справа.
     *
     * @param tabs вкладки без «Сводки». [content] равен `null`, когда других вкладок нет
     */
    data class Wide(val summary: Content, val tabs: List<VehicleTab>, val selected: VehicleTab?, val content: Content?)

    sealed interface Content {
        /** Машина не отвечает целиком: показывать по отдельности нечего. */
        data class NoData(val isLoading: Boolean) : Content
        data class Summary(val summary: VehicleSummary) : Content
        data class Trip(val stats: DrivingStats?, val odometerKm: Int?, val showOdometer: Boolean, val isStale: Boolean) :
            Content

        data class Actions(val tiles: List<ActionTile>, val seatLevel: Int?, val showSeat: Boolean) : Content
        data class Technical(val tech: TechnicalSummary) : Content
    }
}

data class VehicleSummary(
    val car: CarPicture,
    val wheels: Map<Wheel, WheelLabel>,
    val cabinTempC: Int?,
    val isStale: Boolean,
    val ageMinutes: Int?,
)

data class WheelLabel(
    val pressureKpa: Int?,
    val temperatureC: Int?,
    val isLow: Boolean,
    val isHot: Boolean,
)

data class ActionTile(val command: VehicleCommandId, val isOn: Boolean, val isLocked: Boolean)

data class TechnicalSummary(
    val energyKwh: Float?,
    val capacityKwh: Float?,
    val percent: Float?,
    val thresholdPercent: Int,
    val items: List<TechItem>,
    val isStale: Boolean,
)

/** Показание «Техники». Значение `null` — сейчас неизвестно, прочерк. Отсутствующие на машине в список не попадают. */
data class TechItem(val kind: Kind, val value: Float?) {
    enum class Kind { BATTERY_TEMP, HEALTH, CELLS, AUX, POWER, MOTOR }
}

fun vehiclePageState(
    settings: LauncherSettings,
    vehicle: VehicleState,
    availability: Map<VehicleCommandId, CommandAvailability>,
    selectedTab: VehicleTab?,
    now: Instant,
): VehiclePageState {
    val tabs = settings.vehiclePage.enabledTabs.ifEmpty { listOf(VehicleTab.SUMMARY) }
    val selected = selectedTab?.takeIf { it in tabs } ?: tabs.first()
    fun content(tab: VehicleTab) = vehicleContent(tab, settings, vehicle, availability, now)
    val beside = tabs - VehicleTab.SUMMARY
    val selectedBeside = selectedTab?.takeIf { it in beside } ?: beside.firstOrNull()
    return VehiclePageState(
        tabs,
        selected,
        content(selected),
        VehiclePageState.Wide(content(VehicleTab.SUMMARY), beside, selectedBeside, selectedBeside?.let(::content)),
    )
}

private fun vehicleContent(
    tab: VehicleTab,
    settings: LauncherSettings,
    vehicle: VehicleState,
    availability: Map<VehicleCommandId, CommandAvailability>,
    now: Instant,
): VehiclePageState.Content {
    val silent = listOf(vehicle.doors, vehicle.tyres, vehicle.windows, vehicle.battery)
        .filterIsInstance<Reading.Unavailable>()
    return when {
        silent.size == 4 && tab != VehicleTab.ACTIONS ->
            VehiclePageState.Content.NoData(silent.all { it.reason == Reading.Reason.LOADING })

        tab == VehicleTab.SUMMARY -> VehiclePageState.Content.Summary(vehicle.summary(settings, now))
        tab == VehicleTab.TRIP -> VehiclePageState.Content.Trip(
            stats = vehicle.stats.valueOrNull(),
            odometerKm = vehicle.technical.valueOrNull()?.odometerKm,
            showOdometer = vehicle.supports(VehicleSignal.ODOMETER),
            isStale = (vehicle.stats as? Reading.Value)?.isStale == true,
        )

        tab == VehicleTab.ACTIONS -> vehicle.actions(availability)
        else -> VehiclePageState.Content.Technical(vehicle.technicalSummary(settings))
    }
}

private fun VehicleState.summary(settings: LauncherSettings, now: Instant): VehicleSummary {
    val alerts = alerts(settings.vehicle.alertThresholds)
    val low = alerts.filterIsInstance<VehicleAlert.LowTyrePressure>().map { it.wheel }.toSet()
    val hot = alerts.filterIsInstance<VehicleAlert.HotTyre>().map { it.wheel }.toSet()
    val tyreValues = tyres.valueOrNull()
    val hasTyreTemperature = supports(VehicleSignal.TYRE_TEMPERATURE)
    val isStale = listOf(doors, tyres, windows).any { it is Reading.Value && it.isStale }
    return VehicleSummary(
        car = CarPicture(
            open = doors.valueOrNull()?.open.orEmpty(),
            openWindows = windows.valueOrNull()?.openAt().orEmpty(),
            warnedWheels = low + hot,
        ),
        wheels = if (tyres == Reading.Unavailable(Reading.Reason.NOT_SUPPORTED)) {
            emptyMap()
        } else {
            Wheel.entries.associateWith { wheel ->
                val state = tyreValues?.get(wheel)
                WheelLabel(
                    pressureKpa = state?.pressureKpa,
                    temperatureC = state?.temperatureC.takeIf { hasTyreTemperature },
                    isLow = wheel in low,
                    isHot = wheel in hot,
                )
            }
        },
        cabinTempC = climate.valueOrNull()?.cabinTempC?.roundToInt()
            .takeIf { supports(VehicleSignal.CABIN_TEMPERATURE) },
        isStale = isStale,
        ageMinutes = listOf(doors, tyres, windows).mapNotNull { it.ageMinutes(now) }.maxOrNull().takeIf { isStale },
    )
}

private fun Windows.openAt(): Set<Wheel> = buildSet {
    if (frontLeft > 0) add(Wheel.FRONT_LEFT)
    if (frontRight > 0) add(Wheel.FRONT_RIGHT)
    if (rearLeft > 0) add(Wheel.REAR_LEFT)
    if (rearRight > 0) add(Wheel.REAR_RIGHT)
}

/** Только проверенные владельцем команды. Плитка включена, когда проём открыт или обогрев работает. */
private fun VehicleState.actions(
    availability: Map<VehicleCommandId, CommandAvailability>,
): VehiclePageState.Content.Actions {
    fun allowed(id: VehicleCommandId) = availability[id] == CommandAvailability.ALLOWED
    val parked = drive.freshOrNull()?.isParked == true
    val doorsNow = doors.freshOrNull()
    val windowsNow = windows.freshOrNull()
    val climateNow = climate.freshOrNull()
    val tiles = buildList {
        if (allowed(VehicleCommandId.TRUNK)) {
            val trunk = doorsNow?.trunk
            // Не каждая машина отдаёт положение багажника. Открыть его можно и вслепую, а «нет данных» — это замок.
            val unknown = trunk == null && supports(VehicleSignal.TRUNK)
            add(ActionTile(VehicleCommandId.TRUNK, trunk.isOpen, isLocked = !parked || unknown))
        }
        if (allowed(VehicleCommandId.WINDOWS)) {
            add(ActionTile(VehicleCommandId.WINDOWS, windowsNow?.allClosed == false, isLocked = windowsNow == null))
        }
        if (allowed(VehicleCommandId.SUNSHADE) && supports(VehicleSignal.SUNSHADE)) {
            val shade = windowsNow?.sunshade
            add(ActionTile(VehicleCommandId.SUNSHADE, (shade ?: 0) > 0, isLocked = shade == null))
        }
        if (allowed(VehicleCommandId.STEERING_HEAT) && supports(VehicleSignal.STEERING_HEAT)) {
            val heat = climateNow?.steeringHeat
            add(ActionTile(VehicleCommandId.STEERING_HEAT, heat == true, isLocked = heat == null))
        }
    }
    return VehiclePageState.Content.Actions(
        tiles = tiles,
        seatLevel = climateNow?.driverSeatHeat,
        showSeat = allowed(VehicleCommandId.DRIVER_SEAT_HEAT) && supports(VehicleSignal.DRIVER_SEAT_HEAT),
    )
}

/** Багажник в движении считается открытым. Неизвестное положение — нет. */
private val TrunkState?.isOpen get() = this != null && this != TrunkState.CLOSED

private fun VehicleState.technicalSummary(settings: LauncherSettings): TechnicalSummary {
    val tech = technical.valueOrNull()
    val batteryNow = battery.valueOrNull()
    val items = buildList {
        fun item(kind: TechItem.Kind, signal: VehicleSignal?, value: Float?) {
            if (signal == null || supports(signal)) add(TechItem(kind, value))
        }
        // У батареи две крайние температуры, показывается верхняя: она ограничивает зарядку и отдачу.
        item(TechItem.Kind.BATTERY_TEMP, VehicleSignal.BATTERY_TEMPERATURE, tech?.batteryMaxTempC?.toFloat())
        item(TechItem.Kind.HEALTH, VehicleSignal.BATTERY_HEALTH, tech?.batteryHealthPercent)
        item(TechItem.Kind.CELLS, VehicleSignal.CELL_VOLTAGE, tech?.cellSpreadMillivolts?.toFloat())
        item(TechItem.Kind.AUX, VehicleSignal.AUX_VOLTAGE, tech?.auxVolts)
        item(TechItem.Kind.POWER, null, powerKw.freshOrNull())
        item(TechItem.Kind.MOTOR, VehicleSignal.MOTOR_TEMPERATURE, tech?.motorTempC?.toFloat())
    }
    val capacity = settings.vehicle.car.specs?.capacityKwh
    return TechnicalSummary(
        energyKwh = batteryNow?.let { it.energyKwh ?: capacity?.let { kwh -> ChargeCalculator.energyKwh(it.socPercent, kwh) } },
        capacityKwh = capacity,
        percent = batteryNow?.socPercent,
        thresholdPercent = settings.vehicle.chargeThresholdPercent,
        items = items,
        isStale = (technical as? Reading.Value)?.isStale == true || (battery as? Reading.Value)?.isStale == true,
    )
}

/** `2,4`, `240` или `35`. */
fun pressureIn(unit: PressureUnit, kpa: Int): Float = when (unit) {
    PressureUnit.BAR -> kpa / 100f
    PressureUnit.KPA -> kpa.toFloat()
    PressureUnit.PSI -> kpa * PSI_PER_KPA
}

private const val PSI_PER_KPA = 0.1450377f
