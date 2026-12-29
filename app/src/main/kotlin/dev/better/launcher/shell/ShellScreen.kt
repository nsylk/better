package dev.better.launcher.shell

import android.content.Intent
import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSide
import dev.better.core.design.effect.ambientGlow
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotSurfaceView
import dev.better.core.shell.ComponentRef
import dev.better.launcher.menu.Menu
import dev.better.launcher.menu.MenuActions
import dev.better.launcher.menu.MenuLayout
import dev.better.launcher.menu.MenuMetrics
import dev.better.launcher.menu.NetworksPopover
import dev.better.launcher.pages.SidePageHost
import dev.better.launcher.setup.SetupScreen
import dev.better.launcher.slots.LocalSlotPreviews
import dev.better.launcher.slots.LocalSlotSuggestions
import dev.better.launcher.slots.SlotActions
import dev.better.launcher.slots.SlotArea
import dev.better.launcher.slots.SlotGeometry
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
    val settings by model.backend.settings.settings.collectAsStateWithLifecycle()
    val apps by model.backend.apps.apps.collectAsStateWithLifecycle()
    val catalog = remember(apps) { AppCatalog(apps.orEmpty()) }
    val setup by model.setup.state.collectAsStateWithLifecycle()
    val showsSetup = setup.isShown(settings.setupDone)
    // Закрываясь, мастер показывает последний экран, а не уже изменившееся состояние.
    var lastSetup by remember { mutableStateOf(setup) }
    if (showsSetup) lastSetup = setup

    Box(
        modifier
            .fillMaxSize()
            .background(BetterTheme.colors.background)
            .ambientGlow(BetterTheme.tokens, settings.appearance.menuSide == MenuSide.RIGHT)
            .windowInsetsPadding(insets),
    ) {
        CompositionLocalProvider(LocalAppCatalog provides catalog) {
            // Пока идёт настройка, слотов на экране нет: приложения не запускаются раньше, чем их выбрали.
            if (!showsSetup) Desktop(model, settings)
            AnimatedVisibility(showsSetup, enter = panelEnter(), exit = panelExit()) {
                SetupScreen(
                    model,
                    lastSetup,
                    settings,
                    Modifier
                        .padding(horizontal = ShellMetrics.Margin)
                        .padding(top = ShellMetrics.Margin, bottom = ShellMetrics.MarginBottom)
                        .fillMaxSize(),
                )
            }
        }
    }
}

/** Меню, слоты и всё, что открывается поверх них. */
@Composable
private fun Desktop(model: ShellModel, settings: LauncherSettings) {
    val backend = model.backend
    val apps by backend.apps.apps.collectAsStateWithLifecycle()
    val slots by backend.slots.config.collectAsStateWithLifecycle()
    val slotStates by backend.slots.states.collectAsStateWithLifecycle()
    val expanded by backend.slots.expanded.collectAsStateWithLifecycle()
    val navigation by model.navigation.collectAsStateWithLifecycle()
    val menu by model.menu.collectAsStateWithLifecycle()
    val toast by model.toast.collectAsStateWithLifecycle()
    val media by backend.media.state.collectAsStateWithLifecycle()

    val suggestions = remember(apps, slots) { slotSuggestions(apps.orEmpty(), slots) }
    val pictures = remember { SlotPictures() }
    val slotActions = remember(model) { ModelSlotActions(model) }
    val environment = LocalLauncherEnvironment.current
    val menuActions = remember(model, environment) { ModelMenuActions(model, environment) }
    val onRight = settings.appearance.menuSide == MenuSide.RIGHT

    CompositionLocalProvider(LocalSlotSuggestions provides suggestions) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val areaWidth = maxWidth - ShellMetrics.ContentStart - ShellMetrics.Margin
            val workHeight = maxHeight - ShellMetrics.Margin - ShellMetrics.MarginBottom
            val layout = MenuLayout.of(settings.menu.enabledItems, workHeight.value.toInt())

            val workArea = Modifier
                .padding(top = ShellMetrics.Margin, bottom = ShellMetrics.MarginBottom)
                .fillMaxHeight()
                .absoluteOffset(x = if (onRight) ShellMetrics.Margin else ShellMetrics.ContentStart)
                .width(areaWidth)

            Box(workArea) {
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
                    showHalo = navigation.panel == null,
                )
                expanded?.let {
                    CollapsedSlotBar(slots[it.other].app, media, slotActions, backend.media, onRight)
                }
            }

            Box(workArea) {
                val covered = expanded ?: slots.layout.small
                SidePageHost(
                    model = model,
                    page = navigation.page,
                    settings = settings,
                    under = slotFrame(slotStates[covered], pictures[covered]),
                    heightDp = workHeight.value,
                    x = sidePageX(slots.layout, expanded, onRight, areaWidth.value).dp,
                    fromRight = onRight,
                )
                // Панель закрывает оба слота, под ней виден большой.
                val large = expanded ?: slots.layout.small.other
                PanelHost(
                    model = model,
                    panel = navigation.panel,
                    settings = settings,
                    under = slotFrame(slotStates[large], pictures[large]),
                    widthDp = areaWidth.value,
                    heightDp = workHeight.value,
                )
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
                    y = ShellMetrics.Margin + layout.networksTopDp.dp,
                ),
                enter = fadeIn(tween(BetterMotion.STATE)),
                exit = fadeOut(tween(BetterMotion.STATE)),
            ) { NetworksPopover(menu, menuActions) }

            ToastHost(toast, layout, onRight)
        }
    }
}

/**
 * Страница занимает место малого слота, при 1:1 — слота у меню. Поверх раскрытого слота она встаёт у меню.
 */
internal fun sidePageX(layout: SlotLayout, expanded: SlotId?, menuOnRight: Boolean, areaWidth: Float): Float {
    val sheet = ShellMetrics.SheetWidth.value
    val onLeftEdge = if (expanded != null) {
        !menuOnRight
    } else {
        SlotGeometry.of(layout, menuOnRight, areaWidth, ShellMetrics.Gutter.value).leftSlot == layout.small
    }
    return if (onLeftEdge) 0f else areaWidth - sheet
}

/** Кадр слота для размытия: снимок поверхности или картинка-заглушка. */
@Composable
private fun slotFrame(state: SlotState?, picture: Bitmap?): Bitmap? {
    val running = state as? SlotState.Running ?: return null
    return if (running.display == null) LocalSlotPreviews.current.of(running.app) else picture
}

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
        val current = DpSize(maxWidth, maxHeight)
        var surface by remember { mutableStateOf(current) }
        if (settled && surface != current) surface = current
        AndroidView(
            factory = { SlotSurfaceView(it).also { view -> holder[0] = view } },
            modifier = Modifier
                .wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true)
                .size(surface)
                .graphicsLayer {
                    scaleX = current.width / surface.width
                    scaleY = current.height / surface.height
                    transformOrigin = TransformOrigin(0f, 0f)
                },
            update = { it.bind(model.backend.slots, slot) },
            onRelease = { holder[0] = null },
        )
    }
    val halo = BetterTheme.effects.slotHalo || BetterTheme.effects.sheetBlur > 0.dp
    LaunchedEffect(slot, halo) {
        while (halo) {
            val captured = holder[0]?.let { pictures.capture(slot, it) } == true
            delay(if (captured) HALO_REFRESH_MS else FIRST_FRAME_RETRY_MS)
        }
    }
}

private const val HALO_REFRESH_MS = 10_000L
private const val FIRST_FRAME_RETRY_MS = 1_000L

private class ModelMenuActions(
    private val model: ShellModel,
    private val environment: LauncherEnvironment,
) : MenuActions {
    override fun openPage(page: SidePage) = model.navigate { togglePage(page) }
    override fun openApps() = model.navigate { toggleApps() }
    override fun openSettings() = model.navigate { toggleSettings() }
    override fun toggleRadio(radio: ShellToast.Radio) = model.toggleRadio(radio)
    override fun toggleNetworks() = model.navigate { toggleNetworks() }

    override fun runSection(item: MenuItem) {
        if (item == MenuItem.PHONE) environment.open(Intent(Intent.ACTION_DIAL))
    }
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
    }

    override fun chooseApp(slot: SlotId) = model.navigate { openPicker(slot) }
    override fun assign(slot: SlotId, app: ComponentRef) = slots.assign(slot, app)
    override fun openAccess() = model.navigate { openSettings(SettingsSection.ACCESS) }
    override fun reconnect() = model.reconnect()
}
