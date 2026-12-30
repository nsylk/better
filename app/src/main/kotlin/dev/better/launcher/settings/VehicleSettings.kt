package dev.better.launcher.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.ShellMode
import dev.better.core.data.settings.SourceSettings
import dev.better.core.data.settings.VehicleSettings
import dev.better.core.data.stations.StationItem
import dev.better.core.design.component.Button
import dev.better.core.design.component.ButtonKind
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.Segmented
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Stepper
import dev.better.core.design.component.Switch
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.vehicle.CommandCheck
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.car.CarField
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.launcher.R
import dev.better.launcher.pages.Values
import dev.better.launcher.pages.commandIcon
import dev.better.launcher.pages.pressureText
import dev.better.launcher.pages.pressureUnitName
import dev.better.launcher.shell.commandName
import dev.better.launcher.ui.kmText
import dev.better.launcher.ui.kwText
import dev.better.launcher.ui.percentText
import kotlin.math.roundToInt

private const val THRESHOLD_STEP = 5
private const val PRESSURE_STEP = 10
private val THRESHOLD_RANGE = 5..50
private val PRESSURE_RANGE = 180..260

@Composable
fun ColumnScope.VehicleSection(
    settings: VehicleSettings,
    source: SourceSettings,
    restartRequired: Boolean,
    checks: Map<VehicleCommandId, CommandCheck>,
    favoriteCount: Int,
    canType: Boolean,
    onVehicleChange: ((VehicleSettings) -> VehicleSettings) -> Unit,
    onSourceChange: (SourceSettings) -> Unit,
    onRestart: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenStations: () -> Unit,
) {
    SettingsBody {
        TwoColumns(
            left = { MeasurementsCard(settings, source, restartRequired, canType, onVehicleChange, onSourceChange, onRestart) },
            right = {
                RowsCard {
                    SwitchRow(
                        stringResource(R.string.vehicle_control),
                        settings.writesEnabled,
                        { on -> onVehicleChange { it.copy(writesEnabled = on) } },
                    )
                    LinkRow(
                        stringResource(R.string.command_checks),
                        stringResource(
                            R.string.count_of,
                            CHECKED_COMMANDS.count { checks[it] == CommandCheck.WORKED },
                            CHECKED_COMMANDS.size,
                        ),
                        onOpenChecks,
                        enabled = settings.writesEnabled,
                    )
                }
                RowsCard {
                    LinkRow(
                        stringResource(R.string.favorite_stations),
                        favoriteCount.takeIf { it > 0 }?.toString(),
                        onOpenStations,
                    )
                }
            },
        )
    }
}

@Composable
private fun MeasurementsCard(
    settings: VehicleSettings,
    source: SourceSettings,
    restartRequired: Boolean,
    canType: Boolean,
    onVehicleChange: ((VehicleSettings) -> VehicleSettings) -> Unit,
    onSourceChange: (SourceSettings) -> Unit,
    onRestart: () -> Unit,
) {
    var isTypingCapacity by remember { mutableStateOf(false) }
    // Поехали: начатый ввод закрывается и на стоянке сам не откроется.
    LaunchedEffect(canType) { if (!canType) isTypingCapacity = false }
    RowsCard {
        val isDemo = source.vehicle == VehicleSource.MOCK && source.shell == ShellMode.MOCK
        SettingRow(stringResource(R.string.data_source)) {
            Segmented(
                listOf(false, true),
                isDemo,
                { demo ->
                    // «Демо» переключает и машину, и канал: по отдельности они путают.
                    onSourceChange(
                        source.copy(
                            vehicle = if (demo) VehicleSource.MOCK else VehicleSource.DILINK5,
                            shell = if (demo) ShellMode.MOCK else ShellMode.LOCAL_ADB,
                        ),
                    )
                },
                stringResource(R.string.data_source),
                Modifier.width(232.dp),
            ) { stringResource(if (it) R.string.source_demo else R.string.source_vehicle) }
        }
        if (restartRequired) {
            Button(
                stringResource(R.string.slot_restart),
                onRestart,
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                BetterIcon.RESTART,
                height = 56.dp,
            )
        }
        // Сразу под источником: клавиатура эту строку не закрывает.
        NumberRow(
            stringResource(R.string.battery_capacity),
            (settings.car.shown(CarField.CAPACITY, settings.pressureUnit) ?: 0f).toString().toBigDecimal(),
            stringResource(R.string.unit_kwh),
            NumberRules.Capacity,
            isEditing = isTypingCapacity,
            onEdit = { isTypingCapacity = true },
            onDone = { typed ->
                isTypingCapacity = false
                if (typed != null) onVehicleChange { it.withCar(CarField.CAPACITY, typed.toFloat(), it.pressureUnit) }
            },
            enabled = canType,
        )
        SettingRow(stringResource(R.string.charge_threshold)) {
            IntStepper(
                percentText(settings.chargeThresholdPercent),
                settings.chargeThresholdPercent,
                THRESHOLD_STEP,
                THRESHOLD_RANGE,
            ) { value -> onVehicleChange { it.copy(chargeThresholdPercent = value) } }
        }
        SettingRow(stringResource(R.string.pressure)) {
            Segmented(
                PressureUnit.entries,
                settings.pressureUnit,
                { unit -> onVehicleChange { it.copy(pressureUnit = unit) } },
                stringResource(R.string.pressure),
                Modifier.width(232.dp),
            ) { stringResource(pressureUnitName(it)) }
        }
        SettingRow(stringResource(R.string.low_pressure), last = true) {
            val unit = settings.pressureUnit
            val lowPressureKpa = settings.car.shown(CarField.LOW_PRESSURE, PressureUnit.KPA)?.roundToInt() ?: 0
            IntStepper(
                pressureText(lowPressureKpa, unit) + "\u00A0" + stringResource(pressureUnitName(unit)),
                lowPressureKpa,
                PRESSURE_STEP,
                PRESSURE_RANGE,
                width = 200,
            ) { value -> onVehicleChange { it.withCar(CarField.LOW_PRESSURE, value.toFloat(), PressureUnit.KPA) } }
        }
    }
}

/** Число вне границ не сохраняется. */
private fun VehicleSettings.withCar(field: CarField, shown: Float, unit: PressureUnit): VehicleSettings =
    copy(car = car.edit(field, shown, unit) ?: car)

/** На границе диапазона кнопка гаснет. */
@Composable
fun IntStepper(
    text: String,
    value: Int,
    step: Int,
    range: IntRange,
    width: Int = 196,
    onChange: (Int) -> Unit,
) {
    Stepper(
        text,
        onDecrease = if (value > range.first) ({ onChange((value - step).coerceIn(range)) }) else null,
        onIncrease = if (value < range.last) ({ onChange((value + step).coerceIn(range)) }) else null,
        decreaseLabel = stringResource(R.string.action_decrease),
        increaseLabel = stringResource(R.string.action_increase),
        width = width.dp,
    )
}

// --- Избранные станции ---

/** Сначала избранные, затем остальные, внутри групп по расстоянию. */
fun List<StationItem>.favoritesFirst(): List<StationItem> = sortedBy { !it.isFavorite }

/**
 * @param load все станции операторов. Перечитывается, когда меняется [version]: отметки и имена
 */
@Composable
fun ColumnScope.FavoriteStations(
    load: suspend () -> Result<List<StationItem>>,
    version: Any,
    canType: Boolean,
    onToggle: (StationItem, Boolean) -> Unit,
    onRename: (StationItem, String) -> Unit,
) {
    var result by remember { mutableStateOf<Result<List<StationItem>>?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(version, attempt) { result = load() }
    val stations = result?.getOrNull()?.favoritesFirst()
    when {
        result == null -> Row(Modifier.fillMaxWidth(), Arrangement.Center) { Spinner() }
        stations == null -> Row(
            Modifier.fillMaxWidth(),
            Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            Icon(BetterIcon.NO_DATA, size = 28.dp, tint = BetterTheme.colors.warnInk)
            Text(stringResource(R.string.no_network), style = BetterTheme.type.action)
            Button(stringResource(R.string.action_retry), { attempt++ }, kind = ButtonKind.SECONDARY, height = 56.dp)
        }

        stations.isEmpty() -> Text(stringResource(R.string.stations_empty), style = BetterTheme.type.action)
        else -> SettingsBody {
            RowsCard {
                stations.forEachIndexed { index, station ->
                    FavoriteRow(station, index == stations.lastIndex, canType, onToggle, onRename)
                }
            }
        }
    }
}

@Composable
private fun FavoriteRow(
    station: StationItem,
    last: Boolean,
    canType: Boolean,
    onToggle: (StationItem, Boolean) -> Unit,
    onRename: (StationItem, String) -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    val name = station.status.displayName
    val isTyping = renaming && canType
    Row(
        Modifier
            .then(if (isTyping) Modifier.aboveKeyboard() else Modifier)
            .fillMaxWidth()
            .height(80.dp)
            .bottomLine(BetterTheme.colors.line, !last),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Icon(BetterIcon.STATION, size = 28.dp)
        if (isTyping) {
            RenameField(name, Modifier.weight(1f)) {
                renaming = false
                onRename(station, it)
            }
            return@Row
        }
        Text(name)
        Values(
            listOfNotNull(
                station.status.connectors.maxOfOrNull { it.powerKw }?.let { kwText(it) },
                station.distanceKm?.let { kmText(it) },
            ),
            style = BetterTheme.type.body,
        )
        Spacer(Modifier.weight(1f))
        if (station.isFavorite && canType) {
            IconButton(
                BetterIcon.PENCIL,
                stringResource(R.string.rename_station, name),
                { renaming = true },
                background = Color.Transparent,
            )
        }
        Switch(station.isFavorite, { onToggle(station, it) }, name)
    }
}

// --- Проверка команд ---

@Composable
fun ColumnScope.CommandChecks(
    checks: Map<VehicleCommandId, CommandCheck>,
    step: CommandTrial.Step,
    isParked: Boolean,
    onStart: (VehicleCommandId) -> Unit,
    onAnswer: (Boolean) -> Unit,
) {
    val canStart = isParked && step == CommandTrial.Step.Idle
    SettingsBody {
        RowsCard {
            CHECKED_COMMANDS.forEachIndexed { index, id ->
                SettingRow(commandName(id), icon = commandIcon(id), height = 80.dp, last = index == CHECKED_COMMANDS.lastIndex) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        when {
                            step == CommandTrial.Step.Sending(id) -> Spinner()
                            step == CommandTrial.Step.Asking(id) -> Question(onAnswer)
                            checks[id] == CommandCheck.WORKED -> PositiveStatus(stringResource(R.string.check_worked))
                            else -> {
                                if (checks[id] == CommandCheck.FAILED) {
                                    val warn = BetterTheme.colors.warnInk
                                    Text(stringResource(R.string.check_failed), color = warn)
                                    Icon(BetterIcon.ALERT, size = 26.dp, tint = warn)
                                }
                                Button(
                                    stringResource(R.string.check_command),
                                    { onStart(id) },
                                    kind = ButtonKind.SECONDARY,
                                    height = 56.dp,
                                    enabled = canStart,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Question(onAnswer: (Boolean) -> Unit) {
    Text(stringResource(R.string.check_worked_question), style = BetterTheme.type.strong)
    Button(stringResource(R.string.yes), { onAnswer(true) }, height = 56.dp)
    Button(stringResource(R.string.no), { onAnswer(false) }, kind = ButtonKind.SECONDARY, height = 56.dp)
}
