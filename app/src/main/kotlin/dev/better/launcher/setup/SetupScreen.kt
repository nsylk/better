package dev.better.launcher.setup

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.access.AccessItem
import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.design.component.Button
import dev.better.core.design.component.ButtonKind
import dev.better.core.design.component.Card
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.Sheet
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotsConfig
import dev.better.launcher.R
import dev.better.launcher.settings.AccessState
import dev.better.launcher.settings.AppPicker
import dev.better.launcher.settings.CarName
import dev.better.launcher.settings.CarPicker
import dev.better.launcher.settings.SlotAppRow
import dev.better.launcher.settings.SlotContentSwitch
import dev.better.launcher.settings.SlotWidgetsRow
import dev.better.launcher.settings.ThemeCards
import dev.better.launcher.settings.WidgetSetSettings
import dev.better.launcher.shell.ShellModel
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.Content
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.rememberAssembly

/** Экраны мастера. Два вида шага «Доступ» — разные экраны. */
private enum class Page(val title: Int, val step: Int) {
    DEBUG_OFF(R.string.setup_access, 0),
    CONFIRM_KEY(R.string.setup_confirm, 0),
    RIGHTS(R.string.setup_granted, 1),
    APPS(R.string.setup_apps, 2),
}

private fun SetupState.page() = when (step) {
    SetupStep.ACCESS -> if (asksKey) Page.CONFIRM_KEY else Page.DEBUG_OFF
    SetupStep.RIGHTS -> Page.RIGHTS
    SetupStep.APPS -> Page.APPS
}

/** Мастер на всю область: меню и слотов под ним нет, штатная панель видна. */
@Composable
fun SetupScreen(model: ShellModel, state: SetupState, settings: LauncherSettings, modifier: Modifier = Modifier) {
    val picking = state.picking
    val isPicking = picking != null || state.picksCar
    val page = state.page()
    Sheet(
        title = stringResource(page.title),
        modifier = modifier,
        fill = BetterTheme.colors.panel,
        padding = if (isPicking) 20.dp else 32.dp,
        gap = if (isPicking) 16.dp else 24.dp,
    ) {
        // При первом запуске сначала виден пустой лист, потом всё содержимое шага разом.
        val assembly = rememberAssembly(inPieces = true) { BuildStep.NOW }
        Column(
            Modifier.weight(1f).fillMaxWidth().then(assembly.modifier),
            Arrangement.spacedBy(if (isPicking) 16.dp else 24.dp),
        ) {
            assembly.Content { SetupContent(model, state, settings, page) }
        }
    }
}

@Composable
private fun ColumnScope.SetupContent(model: ShellModel, state: SetupState, settings: LauncherSettings, page: Page) {
    if (state.picking != null) {
        Picker(model, state.picking)
        return
    }
    if (state.picksCar) {
        PickerHeader(R.string.car, { model.setup.update { pickCar(false) } })
        CarPicker(settings.vehicle.car, canChoose = true) { trim ->
            model.chooseCar(trim.id)
            model.setup.update { pickCar(false) }
        }
        return
    }
    Part {
        // Из настроек открывают только первый шаг: полосе прогресса показывать нечего.
        if (!state.isReturn) Progress(page.step)
        Text(stringResource(page.title), Modifier.semantics { heading() }, BetterTheme.type.hero)
    }
    Crossfade(page, Modifier.weight(1f), tween(BetterMotion.STATE), label = "setup") { shown ->
        if (shown == Page.CONFIRM_KEY) {
            ConfirmKey(state.access)
            return@Crossfade
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(12.dp),
        ) {
            when (shown) {
                Page.DEBUG_OFF, Page.CONFIRM_KEY -> Instructions(foundOff = state.foundOff)
                Page.RIGHTS -> Rights(model)
                Page.APPS -> AppsAndTheme(model, settings)
            }
        }
    }
    Part { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.End)) { Actions(model, page, state) } }
}

@Composable
private fun Progress(step: Int) {
    val colors = BetterTheme.colors
    val label = stringResource(R.string.setup_step, step + 1, Page.APPS.step + 1)
    Row(Modifier.fillMaxWidth().semantics { contentDescription = label }, Arrangement.spacedBy(8.dp)) {
        repeat(Page.APPS.step + 1) {
            val fill = if (it <= step) colors.selected else colors.control
            Box(Modifier.weight(1f).height(8.dp).background(fill, RoundedCornerShape(4.dp)))
        }
    }
}

@Composable
private fun RowScope.Actions(model: ShellModel, page: Page, state: SetupState) {
    val access = state.access
    val wizard = model.setup
    if (page == Page.DEBUG_OFF || page == Page.CONFIRM_KEY) {
        Button(
            stringResource(R.string.setup_later),
            { wizard.update { later() } },
            Modifier.widthIn(min = 160.dp),
            kind = ButtonKind.SECONDARY,
        )
    }
    val wide = Modifier.widthIn(min = 220.dp)
    when (page) {
        Page.DEBUG_OFF -> Button(
            stringResource(R.string.setup_check),
            wizard::check,
            wide,
            icon = BetterIcon.CHECK,
            // При первом открытии порт ещё проверяется: кнопка сразу показывает ожидание.
            pending = state.isChecking || access == DebugAccess.CHECKING,
        )

        Page.CONFIRM_KEY -> Button(
            stringResource(R.string.slot_show_request),
            model::reconnect,
            icon = BetterIcon.RESTART,
            // После отказа запрос сам не вернётся, и кнопка становится главной.
            kind = if (access == DebugAccess.DENIED) ButtonKind.PRIMARY else ButtonKind.SECONDARY,
            enabled = access != DebugAccess.CHECKING,
        )

        Page.RIGHTS -> Button(stringResource(R.string.setup_next), { wizard.update { next() } }, wide)
        Page.APPS -> Button(stringResource(R.string.setup_start), wizard::finish, wide, icon = BetterIcon.CHECK)
    }
}

// --- Доступ ---

/** @param foundOff только что проверили: отладка выключена, и это второе действие */
@Composable
private fun Instructions(foundOff: Boolean) = SameTextScale {
    Part { Instruction(1, R.string.setup_open_menu) }
    Part { Instruction(2, R.string.setup_enable_debug, warning = R.string.setup_debug_off.takeIf { foundOff }) }
    Part { Instruction(3, R.string.setup_return) }
}

@Composable
private fun Instruction(number: Int, text: Int, warning: Int? = null) {
    val warn = BetterTheme.colors.warnInk
    Card(
        Modifier.fillMaxWidth().height(96.dp),
        PaddingValues(start = 20.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.background(BetterTheme.colors.control, CircleShape).size(56.dp), Alignment.Center) {
                if (warning == null) Text("$number", style = BetterTheme.type.title) else Icon(BetterIcon.ALERT, size = 28.dp, tint = warn)
            }
            Text(stringResource(text), Modifier.weight(1f), BetterTheme.type.title.copy(fontWeight = FontWeight.Medium))
            warning?.let {
                Text(
                    stringResource(it),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    BetterTheme.type.action,
                    warn,
                )
            }
        }
    }
}

@Composable
private fun ConfirmKey(access: DebugAccess) {
    Column(
        Modifier.fillMaxSize(),
        Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        if (access == DebugAccess.DENIED) {
            Box(Modifier.background(BetterTheme.colors.control, CircleShape).size(96.dp), Alignment.Center) {
                Icon(BetterIcon.KEY, size = 48.dp, tint = BetterTheme.colors.warnInk)
            }
        } else {
            Spinner(size = 96.dp, strokeWidth = 8.dp)
        }
        Text(
            stringResource(R.string.setup_confirm_hint),
            style = BetterTheme.type.title,
            align = TextAlign.Center,
            maxLines = 2,
        )
    }
}

// --- Права ---

@Composable
private fun Rights(model: ShellModel) {
    LaunchedEffect(Unit) { model.grantAutomatic() }
    val state by model.access.collectAsStateWithLifecycle()
    val isConnected = model.setup.state.collectAsStateWithLifecycle().value.isConnected
    SameTextScale {
        Part {
            Pair(
                // Слотов на этом экране нет, и по их состоянию о доступе судить нельзя: окна открывает канал.
                { Right(BetterIcon.WINDOW, R.string.access_windows) { Given(isConnected, model::reconnect) } },
                { Right(BetterIcon.CAR, R.string.access_vehicle) { Given(state.vehicleResponds, model::reconnect) } },
            )
        }
        Part {
            Pair(
                { Right(BetterIcon.NETWORKS, R.string.menu_item_networks) { Given(isConnected, model::reconnect) } },
                { Right(BetterIcon.MUSIC, R.string.access_media) { Grant(state, AccessItem.MEDIA, R.string.allow, model) } },
            )
        }
        Part {
            Pair(
                { Right(BetterIcon.PLACE, R.string.access_location) { Grant(state, AccessItem.LOCATION, R.string.allow, model) } },
                { Right(BetterIcon.HOME, R.string.access_home) { Grant(state, AccessItem.HOME, R.string.access_assign, model) } },
            )
        }
    }
}

@Composable
private fun Pair(left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) { left() }
        Box(Modifier.weight(1f)) { right() }
    }
}

@Composable
private fun Right(icon: BetterIcon, label: Int, status: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().height(96.dp), PaddingValues(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, size = 32.dp)
            Text(stringResource(label), Modifier.weight(1f), BetterTheme.type.action.copy(fontWeight = FontWeight.Medium))
            status()
        }
    }
}

@Composable
private fun Given(works: Boolean, onConnect: () -> Unit) {
    if (works) {
        Icon(BetterIcon.CHECK, size = 32.dp, tint = BetterTheme.colors.okInk)
    } else {
        Button(stringResource(R.string.action_connect), onConnect, kind = ButtonKind.SECONDARY, height = 56.dp)
    }
}

@Composable
private fun Grant(state: AccessState, item: AccessItem, action: Int, model: ShellModel) = when {
    state.granted[item] == true -> Icon(BetterIcon.CHECK, size = 32.dp, tint = BetterTheme.colors.okInk)
    item in state.granting -> Spinner()
    else -> Button(stringResource(action), { model.grant(item) }, kind = ButtonKind.SECONDARY, height = 56.dp)
}

// --- Приложения и тема ---

@Composable
private fun AppsAndTheme(model: ShellModel, settings: LauncherSettings) {
    val slots by model.backend.slots.config.collectAsStateWithLifecycle()
    val small = slots.layout.small
    SameTextScale {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Choice(R.string.car) { CarChoice(settings.vehicle.car) { model.setup.update { pickCar(true) } } }
            Choice(R.string.slot_small_title) {
                SlotContentRow(slots, small) { model.setup.update { pick(small) } }
            }
            Choice(R.string.slot_large_title) {
                SlotContentRow(slots, small.other) { model.setup.update { pick(small.other) } }
            }
        }
    }
    ThemeCards(settings.appearance.theme, large = true) { theme ->
        model.updateSettings { it.copy(appearance = it.appearance.copy(theme = theme)) }
    }
}

@Composable
private fun SlotContentRow(config: SlotsConfig, slot: SlotId, onClick: () -> Unit) =
    if (slot == config.widgetSlot) {
        SlotWidgetsRow(large = true, onClick)
    } else {
        SlotAppRow(config[slot].app, large = true, onClick)
    }

/** Того же вида, что и [SlotAppRow]. */
@Composable
private fun CarChoice(car: CarSettings, onClick: () -> Unit) {
    val interaction = rememberInteraction()
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .press(interaction, onClick)
            .pressEffect(interaction, shape)
            .background(BetterTheme.colors.control, shape)
            .fillMaxWidth()
            .height(88.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        val tile = RoundedCornerShape(60.dp * BetterTheme.radii.tileFraction)
        Box(Modifier.background(BetterTheme.colors.card, tile).size(60.dp), Alignment.Center) {
            Icon(BetterIcon.CAR, size = 34.dp)
        }
        CarName(car, Modifier.weight(1f), BetterTheme.type.action)
        Icon(BetterIcon.CHEVRON_RIGHT, tint = BetterTheme.colors.mute)
    }
}

@Composable
private fun RowScope.Choice(title: Int, content: @Composable () -> Unit) {
    Card(Modifier.weight(1f), PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 18.dp), gap = 10.dp) {
        Text(stringResource(title), color = BetterTheme.colors.mute)
        content()
    }
}

@Composable
private fun ColumnScope.Picker(model: ShellModel, slot: SlotId) {
    val apps by model.backend.apps.apps.collectAsStateWithLifecycle()
    val slots by model.backend.slots.config.collectAsStateWithLifecycle()
    val title = if (slot == slots.layout.small) R.string.slot_small_title else R.string.slot_large_title
    PickerHeader(title, { model.setup.update { pick(null) } }) { SlotContentSwitch(slot, model.backend.slots) }
    if (slot == slots.widgetSlot) {
        val settings by model.backend.settings.settings.collectAsStateWithLifecycle()
        WidgetSetSettings(settings.widgets, canEdit = true, model::updateWidgets)
    } else {
        AppPicker(apps, slots[slot].app, slots.lastOpenModes, canType = true) { app ->
            model.backend.slots.assign(slot, app)
            model.setup.update { pick(null) }
        }
    }
}

@Composable
private fun PickerHeader(title: Int, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        IconButton(BetterIcon.CHEVRON_LEFT, stringResource(R.string.action_back), onBack)
        Text(stringResource(title), Modifier.weight(1f).semantics { heading() }, BetterTheme.type.title)
        actions()
    }
}
