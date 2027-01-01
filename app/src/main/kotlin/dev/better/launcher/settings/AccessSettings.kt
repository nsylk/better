package dev.better.launcher.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.HomeState
import dev.better.core.data.settings.InsetsSettings
import dev.better.core.design.component.Button
import dev.better.core.design.component.ButtonKind
import dev.better.core.design.component.Segmented
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.shell.ShellState
import dev.better.launcher.BuildConfig
import dev.better.launcher.R
import dev.better.launcher.shell.ChannelWait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Что показывает раздел «Доступ». */
data class AccessState(
    val shell: ShellState,
    /** Приложения открываются в слотах. */
    val windowsWork: Boolean,
    val vehicleResponds: Boolean,
    val granted: Map<AccessItem, Boolean>,
    val home: HomeState,
    /** Чего ждать, пока отладка не подключена. */
    val wait: ChannelWait,
    /** Отладка держится только до перезагрузки: при каждом включении владелец подключает её сам. */
    val isUntilReboot: Boolean,
    /** Доступы, которые сейчас выдаются. */
    val granting: Set<AccessItem>,
)

@Composable
fun ColumnScope.AccessSection(
    state: AccessState,
    insets: InsetsSettings,
    onOpened: () -> Unit,
    onReconnect: () -> Unit,
    onGrant: (AccessItem) -> Unit,
    onInsetsChange: (InsetsSettings) -> Unit,
    onOpenLicenses: () -> Unit,
) {
    // Система не сообщает о смене разрешений, поэтому они перечитываются при каждом открытии.
    LaunchedEffect(Unit) { onOpened() }
    SettingsBody(gap = 8.dp) {
        RowsCard {
            AccessRow(R.string.access_debug, BetterIcon.TERMINAL) { DebugStatus(state, onReconnect) }
            AccessRow(R.string.access_windows, BetterIcon.WINDOW) {
                Dependent(state, state.windowsWork, R.string.access_working, R.string.access_not_working, onReconnect)
            }
            AccessRow(R.string.access_vehicle, BetterIcon.CAR) {
                Dependent(state, state.vehicleResponds, R.string.access_receiving, R.string.access_not_receiving, onReconnect)
            }
            AccessRow(R.string.access_home, BetterIcon.HOME) {
                HomeStatus(state) { onGrant(AccessItem.HOME) }
            }
            AccessRow(R.string.access_media, BetterIcon.MUSIC) {
                Grant(state, AccessItem.MEDIA, R.string.allow, ButtonKind.SECONDARY, onGrant)
            }
            AccessRow(R.string.access_location, BetterIcon.PLACE, last = true) {
                Grant(state, AccessItem.LOCATION, R.string.allow, ButtonKind.SECONDARY, onGrant)
            }
        }
        RowsCard {
            PairRow(last = true) {
                Half(stringResource(R.string.inset_top)) {
                    IntStepper(insets.topDp.toString(), insets.topDp, INSET_STEP, INSET_RANGE, width = 172) {
                        onInsetsChange(insets.copy(topDp = it))
                    }
                }
                Half(stringResource(R.string.inset_bottom)) {
                    IntStepper(insets.bottomDp.toString(), insets.bottomDp, INSET_STEP, INSET_RANGE, width = 172) {
                        onInsetsChange(insets.copy(bottomDp = it))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), color = BetterTheme.colors.mute)
            Button(stringResource(R.string.licenses), onOpenLicenses, kind = ButtonKind.SECONDARY, height = 56.dp)
        }
    }
}

private const val INSET_STEP = 4
private val INSET_RANGE = 0..80

@Composable
private fun AccessRow(label: Int, icon: BetterIcon, last: Boolean = false, control: @Composable () -> Unit) =
    // 64 dp: между кнопками соседних строк остаётся 8 dp.
    SettingRow(stringResource(label), icon = icon, height = 64.dp, last = last) { control() }

@Composable
private fun DebugStatus(state: AccessState, onReconnect: () -> Unit) = when {
    state.shell is ShellState.Ready ->
        PositiveStatus(stringResource(if (state.isUntilReboot) R.string.access_connected_until_reboot else R.string.access_connected))

    state.shell == ShellState.NeedsAuthorization ->
        Button(stringResource(R.string.slot_show_request), onReconnect, height = 56.dp)

    state.wait == ChannelWait.BY_TAP -> Spinner()
    else -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        // Фоновые попытки кнопку не трогают: она всегда на месте и пробует сразу.
        if (state.wait == ChannelWait.BY_ITSELF) Text(stringResource(R.string.access_connecting), color = BetterTheme.colors.mute)
        Button(stringResource(R.string.action_connect), onReconnect, height = 56.dp)
    }
}

/** Без отладки не работает и всё, что идёт через неё. Причина одна, и кнопка одна: в строке «Отладка». */
@Composable
private fun Dependent(state: AccessState, works: Boolean, status: Int, failure: Int, onReconnect: () -> Unit) {
    if (works || state.shell is ShellState.Ready) {
        StatusOrButton(works, status, R.string.action_connect, onClick = onReconnect)
    } else {
        Text(stringResource(failure), color = BetterTheme.colors.mute)
    }
}

@Composable
private fun StatusOrButton(works: Boolean, status: Int, action: Int, kind: ButtonKind = ButtonKind.SECONDARY, onClick: () -> Unit) {
    if (works) {
        PositiveStatus(stringResource(status))
    } else {
        Button(stringResource(action), onClick, kind = kind, height = 56.dp)
    }
}

@Composable
private fun HomeStatus(state: AccessState, onAssign: () -> Unit) {
    // Главная кнопка на экране одна, верхняя.
    val isDebugOff = state.shell is ShellState.Unavailable || state.shell == ShellState.NeedsAuthorization
    val kind = if (isDebugOff) ButtonKind.SECONDARY else ButtonKind.PRIMARY
    val isYielded = state.home == HomeState.YIELDED && AccessItem.HOME !in state.granting
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        // После сбоев подряд система на время забирает кнопку «Домой». better вернёт её сам или по касанию.
        if (isYielded) Text(stringResource(R.string.access_yielded), color = BetterTheme.colors.warnInk)
        Grant(state, AccessItem.HOME, R.string.access_assign, kind, { onAssign() }, R.string.access_assigned)
    }
}

@Composable
private fun Grant(
    state: AccessState,
    item: AccessItem,
    action: Int,
    kind: ButtonKind,
    onGrant: (AccessItem) -> Unit,
    status: Int = R.string.access_allowed,
) {
    if (item in state.granting) {
        Spinner()
    } else {
        StatusOrButton(state.granted[item] == true, status, action, kind) { onGrant(item) }
    }
}

// --- Лицензии ---

private enum class LicenseText(val asset: String) {
    APP("licenses/GPL-3.0.txt"),
    FONT("licenses/OFL-1.1-Inter.txt"),
    LIBRARIES("licenses/libraries.txt"),
}

@Composable
fun ColumnScope.Licenses() {
    var selected by remember { mutableStateOf(LicenseText.APP) }
    Segmented(
        LicenseText.entries,
        selected,
        { selected = it },
        stringResource(R.string.licenses),
        Modifier.fillMaxWidth(),
    ) {
        when (it) {
            LicenseText.APP -> stringResource(R.string.app_name)
            LicenseText.FONT -> "Inter"
            LicenseText.LIBRARIES -> stringResource(R.string.licenses_libraries)
        }
    }
    val assets = LocalContext.current.assets
    val paragraphs by produceState(emptyList<String>(), selected) {
        value = withContext(Dispatchers.IO) {
            assets.open(selected.asset).bufferedReader().use { it.readText() }.split("\n\n")
        }
    }
    LicenseParagraphs(paragraphs)
}

@Composable
private fun ColumnScope.LicenseParagraphs(paragraphs: List<String>) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(paragraphs) {
            Text(
                it.trim('\n'),
                style = BetterTheme.type.caption,
                color = BetterTheme.colors.mute,
                maxLines = Int.MAX_VALUE,
            )
        }
    }
}
