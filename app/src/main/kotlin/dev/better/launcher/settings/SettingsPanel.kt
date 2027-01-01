package dev.better.launcher.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.MenuSide
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.SameTextScale
import dev.better.core.design.component.SheetHeader
import dev.better.core.design.component.Text
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.vehicle.model.freshOrNull
import dev.better.core.vehicle.car.CarField
import dev.better.launcher.R
import dev.better.launcher.shell.Panel
import dev.better.launcher.shell.SettingsChild
import dev.better.launcher.shell.SettingsSection
import dev.better.launcher.shell.ShellModel
import dev.better.launcher.ui.Part

/** Настройки на всю рабочую область: разделы слева, содержимое справа. */
@Composable
fun SettingsPanel(model: ShellModel, panel: Panel.Settings, settings: LauncherSettings, canType: Boolean) {
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(24.dp)) {
        Column(Modifier.width(256.dp).fillMaxHeight(), Arrangement.spacedBy(8.dp)) {
            Part {
                Box(Modifier.height(64.dp).padding(start = 16.dp, bottom = 8.dp), Alignment.CenterStart) {
                    Text(stringResource(R.string.settings_title), style = BetterTheme.type.title)
                }
                SameTextScale {
                    SettingsSection.entries.forEach { section ->
                        SectionButton(section, section == panel.section) { model.navigate { openSettings(section) } }
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(16.dp)) {
            Part { Header(model, panel) }
            Crossfade(panel, Modifier.weight(1f), tween(BetterMotion.STATE), label = "section") { shown ->
                Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
                    val child = shown.child
                    Part(hasParts = true) {
                        if (child == null) {
                            Section(model, shown.section, settings, canType)
                        } else {
                            Child(model, child, settings, canType)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(model: ShellModel, panel: Panel.Settings) {
    SheetHeader(
        stringResource(headerTitle(model, panel)),
        stringResource(R.string.action_close),
        { model.navigate { closeSheet() } },
        leading = {
            if (panel.child != null) {
                IconButton(
                    BetterIcon.CHEVRON_LEFT,
                    stringResource(R.string.action_back),
                    { model.navigate { back() ?: this } },
                    Modifier.padding(end = 4.dp),
                )
            }
        },
        actions = { (panel.child as? SettingsChild.AppPicker)?.let { SlotContentSwitch(it.slot, model.backend.slots) } },
    )
}

@Composable
private fun headerTitle(model: ShellModel, panel: Panel.Settings): Int = when (val child = panel.child) {
    null -> sectionTitle(panel.section)
    SettingsChild.Stations -> R.string.favorite_stations
    SettingsChild.CommandChecks -> R.string.command_checks
    SettingsChild.Licenses -> R.string.licenses
    SettingsChild.Cars -> R.string.car
    is SettingsChild.AppPicker -> {
        val config by model.backend.slots.config.collectAsStateWithLifecycle()
        if (child.slot == config.layout.small) R.string.slot_small_title else R.string.slot_large_title
    }
}

private fun sectionTitle(section: SettingsSection): Int = when (section) {
    SettingsSection.SLOTS -> R.string.settings_slots
    SettingsSection.MENU -> R.string.settings_menu
    SettingsSection.APPEARANCE -> R.string.settings_appearance
    SettingsSection.VEHICLE -> R.string.settings_vehicle
    SettingsSection.ACCESS -> R.string.settings_access
}

private fun sectionIcon(section: SettingsSection): BetterIcon = when (section) {
    SettingsSection.SLOTS -> BetterIcon.LAYOUT
    SettingsSection.MENU -> BetterIcon.WIDGET
    SettingsSection.APPEARANCE -> BetterIcon.PALETTE
    SettingsSection.VEHICLE -> BetterIcon.DATA
    SettingsSection.ACCESS -> BetterIcon.KEY
}

@Composable
private fun SectionButton(section: SettingsSection, isSelected: Boolean, onClick: () -> Unit) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(if (BetterTheme.radii.pill >= 32.dp) 32.dp else 20.dp)
    Row(
        Modifier
            .selectable(isSelected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
            .background(if (isSelected) colors.control else Color.Transparent, shape)
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Icon(sectionIcon(section), size = 26.dp, tint = if (isSelected) colors.accentInk else colors.ink)
        Text(
            stringResource(sectionTitle(section)),
            style = if (isSelected) BetterTheme.type.strong else BetterTheme.type.body,
        )
    }
}

@Composable
private fun ColumnScope.Section(
    model: ShellModel,
    section: SettingsSection,
    settings: LauncherSettings,
    canType: Boolean,
) {
    val backend = model.backend
    when (section) {
        SettingsSection.SLOTS -> {
            val config by backend.slots.config.collectAsStateWithLifecycle()
            SlotSettings(
                config,
                backend.slots,
                menuOnRight = settings.appearance.menuSide == MenuSide.RIGHT,
                widgets = settings.widgets,
                onWidgetsChange = model::updateWidgets,
            ) { slot -> model.navigate { openPicker(slot) } }
        }

        SettingsSection.MENU -> MenuSection(settings, canReorder = canType, onChange = model::updateSettings)

        SettingsSection.APPEARANCE -> AppearanceSection(settings.appearance) { change ->
            model.updateSettings { it.copy(appearance = change(it.appearance)) }
        }

        SettingsSection.VEHICLE -> {
            val restartRequired by backend.restartRequired.collectAsStateWithLifecycle()
            val checks by backend.vehicle.commandChecks.collectAsStateWithLifecycle()
            VehicleSection(
                settings = settings.vehicle,
                source = settings.sources,
                restartRequired = restartRequired,
                checks = checks,
                favoriteCount = settings.favoriteStations.size,
                canType = canType,
                carActions = remember(model) { carActions(model) },
                onVehicleChange = { change -> model.updateSettings { it.copy(vehicle = change(it.vehicle)) } },
                onSourceChange = { source -> model.updateSettings { it.copy(sources = source) } },
                onRestart = backend::restart,
                onOpenChecks = { model.navigate { openCommandChecks() } },
                onOpenStations = { model.navigate { openChild(SettingsSection.VEHICLE, SettingsChild.Stations) } },
            )
        }

        SettingsSection.ACCESS -> {
            val access by model.access.collectAsStateWithLifecycle()
            AccessSection(
                state = access,
                insets = settings.insets,
                onOpened = backend.access::refresh,
                onReconnect = model::connect,
                onGrant = model::grant,
                onInsetsChange = { insets -> model.updateSettings { it.copy(insets = insets) } },
                onOpenLicenses = { model.navigate { openChild(SettingsSection.ACCESS, SettingsChild.Licenses) } },
            )
        }
    }
}

@Composable
private fun ColumnScope.Child(
    model: ShellModel,
    child: SettingsChild,
    settings: LauncherSettings,
    canType: Boolean,
) {
    val backend = model.backend
    when (child) {
        is SettingsChild.AppPicker -> {
            val apps by backend.apps.apps.collectAsStateWithLifecycle()
            val config by backend.slots.config.collectAsStateWithLifecycle()
            if (child.slot == config.widgetSlot) {
                WidgetSetSettings(settings.widgets, canEdit = canType, model::updateWidgets)
            } else {
                AppPicker(apps, config[child.slot].app, config.lastOpenModes, canType) { app ->
                    backend.slots.assign(child.slot, app)
                    model.navigate { back() ?: this }
                }
            }
        }

        SettingsChild.Stations -> FavoriteStations(
            load = backend.stations::catalog,
            version = settings.favoriteStations,
            canType = canType,
            onToggle = { station, on -> model.setFavorite(station.status.id, on) },
            onRename = { station, name -> model.renameStation(station.status.id, name) },
        )

        SettingsChild.CommandChecks -> {
            val checks by backend.vehicle.commandChecks.collectAsStateWithLifecycle()
            val step by model.commandTrial.step.collectAsStateWithLifecycle()
            val vehicle by backend.vehicle.state.collectAsStateWithLifecycle()
            CommandChecks(
                checks,
                step,
                isParked = vehicle.drive.freshOrNull()?.isParked == true,
                onStart = model.commandTrial::start,
                onAnswer = model.commandTrial::answer,
            )
        }

        SettingsChild.Licenses -> Licenses()

        SettingsChild.Cars -> CarPicker(settings.vehicle.car, canChoose = canType) { trim ->
            model.chooseCar(trim.id)
            model.navigate { back() ?: this }
        }
    }
}

private fun carActions(model: ShellModel) = object : CarActions {
    override fun pick() = model.navigate { openChild(SettingsSection.VEHICLE, SettingsChild.Cars) }
    override fun edit(field: CarField, shown: Float) = model.editCar(field, shown)
    override fun reset(field: CarField) = model.resetCar(field)
}
