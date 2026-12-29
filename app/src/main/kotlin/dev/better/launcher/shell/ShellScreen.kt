package dev.better.launcher.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSide
import dev.better.core.design.effect.ambientGlow
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotSurfaceView
import dev.better.core.shell.ComponentRef
import dev.better.launcher.menu.Menu
import dev.better.launcher.menu.MenuActions
import dev.better.launcher.menu.MenuLayout
import dev.better.launcher.menu.MenuMetrics
import dev.better.launcher.menu.NetworksPopover
import dev.better.launcher.slots.LocalSlotSuggestions
import dev.better.launcher.slots.SlotActions
import dev.better.launcher.slots.SlotArea
import dev.better.launcher.slots.SlotPictures
import dev.better.launcher.slots.slotSuggestions
import dev.better.launcher.ui.AppCatalog
import dev.better.launcher.ui.LocalAppCatalog
import kotlinx.coroutines.delay

/** Поля рабочей области, раздел 1 UI-спеки. */
object ShellMetrics {
    val Margin = 16.dp
    val MarginBottom = 8.dp
    val Gutter = 12.dp
    val SheetWidth = 384.dp

    /** От края экрана до слотов: поле, меню, промежуток. */
    val ContentStart = Margin + MenuMetrics.Width + Gutter
}

/**
 * Рабочий стол целиком.
 *
 * @param insets место штатных полос: фон рисуется и под ними, содержимое — нет
 */
@Composable
fun ShellScreen(model: ShellModel, insets: WindowInsets, modifier: Modifier = Modifier) {
    val systemDark = isSystemInDarkTheme()
    LaunchedEffect(systemDark) { model.onSystemThemeChanged(systemDark) }
    val theme by model.theme.collectAsStateWithLifecycle()
    BetterTheme(theme) { Shell(model, insets, modifier) }
}

@Composable
private fun Shell(model: ShellModel, insets: WindowInsets, modifier: Modifier) {
    val backend = model.backend
    val settings by backend.settings.settings.collectAsStateWithLifecycle()
    val apps by backend.apps.apps.collectAsStateWithLifecycle()
    val slots by backend.slots.config.collectAsStateWithLifecycle()
    val slotStates by backend.slots.states.collectAsStateWithLifecycle()
    val expanded by backend.slots.expanded.collectAsStateWithLifecycle()
    val navigation by model.navigation.collectAsStateWithLifecycle()
    val menu by model.menu.collectAsStateWithLifecycle()
    val toast by model.toast.collectAsStateWithLifecycle()

    val catalog = remember(apps) { AppCatalog(apps.orEmpty()) }
    val suggestions = remember(apps, slots) { slotSuggestions(apps.orEmpty(), slots) }
    val pictures = remember { SlotPictures() }
    val slotActions = remember(model) { ModelSlotActions(model) }
    val menuActions = remember(model) { ModelMenuActions(model) }
    val onRight = settings.appearance.menuSide == MenuSide.RIGHT

    CompositionLocalProvider(LocalAppCatalog provides catalog, LocalSlotSuggestions provides suggestions) {
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                .background(BetterTheme.colors.background)
                .ambientGlow(BetterTheme.tokens, onRight)
                .windowInsetsPadding(insets),
        ) {
            val workHeight = maxHeight - ShellMetrics.Margin - ShellMetrics.MarginBottom
            val layout = MenuLayout.of(settings.menu.enabledItems, workHeight.value.toInt())

            Box(
                Modifier
                    .padding(top = ShellMetrics.Margin, bottom = ShellMetrics.MarginBottom)
                    .fillMaxHeight()
                    .absoluteOffset(x = if (onRight) ShellMetrics.Margin else ShellMetrics.ContentStart)
                    .width(maxWidth - ShellMetrics.ContentStart - ShellMetrics.Margin),
            ) {
                SlotArea(
                    config = slots,
                    states = slotStates,
                    expanded = expanded,
                    controls = navigation.controls,
                    menuOnRight = onRight,
                    pictures = pictures,
                    actions = slotActions,
                    surface = { slot, settled, surfaceModifier ->
                        LiveSlot(model, slot, settled, pictures, surfaceModifier)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                expanded?.let { CollapsedSlotBar(it.other, slots, slotActions, onRight) }
            }

            Menu(
                state = menu,
                layout = layout,
                navigation = navigation,
                actions = menuActions,
                onRight = onRight,
                modifier = Modifier
                    .padding(top = ShellMetrics.Margin, bottom = ShellMetrics.MarginBottom)
                    .absoluteOffset(x = if (onRight) maxWidth - MenuMetrics.ZoneWidth else 0.dp),
            )

            val besideMenu = if (onRight) 0.dp else ShellMetrics.ContentStart
            AnimatedVisibility(
                navigation.networksOpen && layout.networks == MenuLayout.Networks.COLLAPSED,
                Modifier.absoluteOffset(
                    x = if (onRight) maxWidth - ShellMetrics.ContentStart - MenuMetrics.Width else besideMenu,
                    y = NetworksTop,
                ),
                enter = fadeIn(tween(BetterMotion.STATE)),
                exit = fadeOut(tween(BetterMotion.STATE)),
            ) { NetworksPopover(menu, menuActions) }

            ToastHost(toast, layout, onRight)
        }
    }
}

/** Верх капсулы сетей: поле, капсула состояния и промежуток. */
internal val NetworksTop = ShellMetrics.Margin + 200.dp + ShellMetrics.Gutter

/**
 * Живая картинка слота. Во время смены пропорций поверхность растягивает последний кадр,
 * а новый размер дисплей получает один раз, когда движение закончилось.
 */
@Composable
private fun LiveSlot(
    model: ShellModel,
    slot: SlotId,
    settled: Boolean,
    pictures: SlotPictures,
    modifier: Modifier,
) {
    val holder = remember { arrayOfNulls<SlotSurfaceView>(1) }
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        AndroidView(
            factory = { SlotSurfaceView(it).also { view -> holder[0] = view } },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.bind(model.backend.slots, slot)
                if (settled) view.holder.setFixedSize(width, height)
            },
            onRelease = { holder[0] = null },
        )
    }
    val halo = BetterTheme.effects.slotHalo || BetterTheme.effects.sheetBlur > 0.dp
    LaunchedEffect(slot, halo) {
        while (halo) {
            holder[0]?.let { pictures.capture(slot, it) }
            delay(HALO_REFRESH_MS)
        }
    }
}

private const val HALO_REFRESH_MS = 10_000L

private class ModelMenuActions(private val model: ShellModel) : MenuActions {
    override fun openPage(page: SidePage) = model.navigate { togglePage(page) }
    override fun openApps() = model.navigate { toggleApps() }
    override fun openSettings() = model.navigate { toggleSettings() }
    override fun toggleRadio(radio: ShellToast.Radio) = model.toggleRadio(radio)
    override fun toggleNetworks() = model.navigate { toggleNetworks() }

    // Что открывают «Куда ехать», «Телефон», «Камеры» и «Погасить экран», решает менеджер.
    override fun runSection(item: MenuItem) = Unit
}

private class ModelSlotActions(private val model: ShellModel) : SlotActions {
    private val slots get() = model.backend.slots

    override fun showControls(slot: SlotId) = model.navigate { showControls(slot) }
    override fun hideControls() = model.navigate { hideControls() }
    override fun setRatio(ratio: SlotRatio) = slots.setRatio(ratio)
    override fun swapSides() = slots.swapSides()

    override fun expand(slot: SlotId) {
        model.navigate { hideControls() }
        slots.expand(slot)
    }

    override fun collapse() {
        model.navigate { hideControls() }
        slots.collapse()
    }

    override fun back(slot: SlotId) = slots.back(slot)
    override fun restart(slot: SlotId) = slots.restart(slot)
    override fun retry(slot: SlotId) = slots.retry(slot)
    override fun openInSystem(slot: SlotId) = slots.openInSystem(slot)

    override fun openSplit(slot: SlotId) {
        slots.configure(slot) { it.copy(openMode = OpenMode.DILINK_SPLIT) }
        slots.restart(slot)
    }

    override fun chooseApp(slot: SlotId) = model.navigate { openPicker(slot) }
    override fun assign(slot: SlotId, app: ComponentRef) = slots.assign(slot, app)
    override fun openAccess() = model.navigate { openSettings(SettingsSection.ACCESS) }
}
