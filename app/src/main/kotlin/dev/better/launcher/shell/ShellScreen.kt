package dev.better.launcher.shell

import android.content.Intent
import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.access.AccessItem
import dev.better.core.data.media.MediaPlayer
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSide
import dev.better.core.data.settings.SlotWidget
import dev.better.core.design.effect.ambientGlow
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.menu.Menu
import dev.better.launcher.menu.MenuActions
import dev.better.launcher.menu.MenuCharge
import dev.better.launcher.menu.MenuLayout
import dev.better.launcher.menu.MenuMetrics
import dev.better.launcher.menu.MenuWeather
import dev.better.launcher.menu.NetworksPopover
import dev.better.launcher.menu.RadioUi
import dev.better.launcher.pages.PageContent
import dev.better.launcher.pages.SidePageHost
import dev.better.launcher.pages.pageGap
import dev.better.launcher.setup.SetupScreen
import dev.better.launcher.slots.LiveSlot
import dev.better.launcher.slots.LocalSlotPreviews
import dev.better.launcher.slots.LocalSlotSuggestions
import dev.better.launcher.slots.SlotActions
import dev.better.launcher.slots.SlotArea
import dev.better.launcher.slots.SlotGeometry
import dev.better.launcher.slots.SlotPictures
import dev.better.launcher.slots.isShellProblem
import dev.better.launcher.slots.mainSlot
import dev.better.launcher.slots.slotSuggestions
import dev.better.launcher.ui.AppCatalog
import dev.better.launcher.ui.AwaitData
import dev.better.launcher.ui.BuildInSteps
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.LocalAppCatalog
import dev.better.launcher.ui.rememberTurn
import dev.better.launcher.widgets.MusicActions
import dev.better.launcher.widgets.MusicState
import dev.better.launcher.widgets.MusicWidget
import dev.better.launcher.widgets.SlotWidgets
import dev.better.launcher.widgets.WidgetActions
import dev.better.launcher.widgets.WidgetSlot
import dev.better.launcher.widgets.page
import dev.better.launcher.widgets.rememberShownCover
import dev.better.launcher.widgets.withoutShownWidget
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
 * @param onFirstFrame на экране уже стоит каркас: фон, капсулы меню и места слотов
 * @param onBuilt меню и оба слота собраны, данные в них пришли
 */
@Composable
fun ShellScreen(
    model: ShellModel,
    insets: WindowInsets,
    modifier: Modifier = Modifier,
    onFirstFrame: () -> Unit = {},
    onBuilt: () -> Unit = {},
) {
    val systemDark = isSystemInDarkTheme()
    LaunchedEffect(systemDark) { model.onSystemThemeChanged(systemDark) }
    val theme by model.theme.collectAsStateWithLifecycle()
    val whenBuilt = {
        model.onBuilt()
        onBuilt()
    }
    BetterTheme(theme) { BuildInSteps(onFirstFrame, whenBuilt) { Shell(model, insets, modifier) } }
}

@Composable
private fun Shell(model: ShellModel, insets: WindowInsets, modifier: Modifier) {
    val saved by model.backend.settings.settings.collectAsStateWithLifecycle()
    // Равные настройки — тот же объект: рабочий стол не пересобирается от каждого сдвига карусели.
    val current = saved.withoutShownWidget()
    val settings = remember(current) { current }
    val all by model.backend.apps.apps.collectAsStateWithLifecycle()
    val known by model.backend.apps.known.collectAsStateWithLifecycle()
    val apps = all ?: known
    val removed = stringResource(R.string.slot_not_installed)
    val catalog = remember(apps, all != null, removed) { AppCatalog(apps, removed, isComplete = all != null) }
    val setup by model.setup.state.collectAsStateWithLifecycle()
    val showsSetup = setup.isShown(settings.setupDone)
    // Закрываясь, мастер показывает последний экран, а не уже изменившееся состояние.
    var lastSetup by remember { mutableStateOf(setup) }
    if (showsSetup) lastSetup = setup

    val hasGlow = rememberTurn(BuildStep.REST)
    val glow = animateFloatAsState(if (hasGlow) 1f else 0f, tween(BetterMotion.GLOW_IN), label = "glow")

    Box(
        modifier
            .fillMaxSize()
            .background(BetterTheme.colors.background)
            .ambientGlow(BetterTheme.tokens, settings.appearance.menuSide == MenuSide.RIGHT) { glow.value }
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

/**
 * Меню, слоты и всё, что открывается поверх них.
 *
 * Данные машины, музыку и сообщения читают сами части: их обновление не должно пересобирать весь стол.
 */
@Composable
private fun Desktop(model: ShellModel, settings: LauncherSettings) {
    val backend = model.backend
    val apps by backend.apps.apps.collectAsStateWithLifecycle()
    val slots by backend.slots.config.collectAsStateWithLifecycle()
    val slotStates by backend.slots.states.collectAsStateWithLifecycle()
    val expanded by backend.slots.expanded.collectAsStateWithLifecycle()
    val asked = model.navigation.collectAsStateWithLifecycle()
    val askedWidgets = model.widgets.collectAsStateWithLifecycle()
    // Пока стол собирается, касание только отмечает кнопку меню. Страница поверх недостроенного стола — это ещё один
    // длинный кадр на занятом главном потоке, и система сочла бы лаунчер зависшим. Сам стол от таких касаний
    // не пересобирается: для него ничего не изменилось.
    val isReady = rememberTurn(BuildStep.SHEETS)
    val navigation by remember(isReady) {
        derivedStateOf { asked.value.let { if (isReady) it else it.copy(page = null, panel = null, controls = null) } }
    }
    // Автозакрытие на ходу считается от появления страницы, а не от касания.
    LaunchedEffect(isReady) { if (isReady) model.onSheetTouched() }
    // Виджет, с которого стол начал собираться: листать к другому по кнопке меню тоже рано.
    val first = remember { arrayOfNulls<SlotWidgets>(1) }
    val widgets by remember(isReady) {
        derivedStateOf {
            if (first[0] == null) first[0] = askedWidgets.value
            if (isReady) askedWidgets.value else askedWidgets.value?.keeping(first[0])
        }
    }
    // Спрашивается, только когда слоту есть что об этом сказать: при обычном запуске это лишняя работа до каркаса.
    val channelWait = if (slotStates.values.any { it.isShellProblem }) {
        model.channelWait.collectAsStateWithLifecycle(model.channelWaitNow()).value
    } else {
        ChannelWait.NONE
    }
    val hasMainSlot = mainSlot(slots.layout, slotStates, expanded) != null
    val music = model.music.collectAsStateWithLifecycle()
    val isDriving = model.isDriving.collectAsStateWithLifecycle()
    // Выбор приложения поверх трека: фон и ореол обложки под ним гаснут.
    var isChoosingMusic by remember { mutableStateOf(false) }
    val artwork by remember(music) { derivedStateOf { (music.value as? MusicState.Track)?.artwork } }
    val hasChoice by remember(music) { derivedStateOf { (music.value as? MusicState.Track)?.choice != null } }
    val cover = rememberShownCover(artwork).takeUnless { isChoosingMusic && hasChoice }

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
                        val state = slotStates[slot] ?: SlotState.Empty
                        LiveSlot(backend.slots, slot, state, settled, pictures, surfaceModifier)
                    },
                    modifier = Modifier.fillMaxSize(),
                    showHalo = navigation.panel == null,
                    widgets = widgets,
                    channelWait = channelWait,
                    cover = cover,
                    widgetSlot = { shown, isWide, slotModifier ->
                        // Страница закрывает малый слот, панель оба.
                        val isCovered = navigation.panel != null ||
                            navigation.page != null && shown.slot == slots.layout.small
                        WidgetSlot(
                            shown,
                            remember(model) { ModelWidgetActions(model) },
                            gap = { widget -> widget.page?.let { pageGap(it, model) } ?: 16.dp },
                            slotModifier,
                            cover,
                        ) { widget, isVisible, header ->
                            val page = widget.page
                            if (page == null) {
                                MusicWidget(
                                    music.value,
                                    cover,
                                    remember(model) { ModelMusicActions(model) },
                                    isWide,
                                    canSeek = !isDriving.value,
                                    isVisible = isVisible && !isCovered,
                                    isChoosingMusic,
                                    { isChoosingMusic = it },
                                    header,
                                )
                            } else {
                                PageContent(page, model, settings, isWide, hasMainSlot, header)
                            }
                        }
                    },
                )
                expanded?.let {
                    val collapsed = it.other
                    val hasPlayer = if (collapsed == slots.widgetSlot) {
                        SlotWidget.MUSIC in settings.widgets.reachable
                    } else {
                        slots[collapsed].app?.let(LocalAppCatalog.current::isPlayer) == true
                    }
                    val media by backend.media.state.collectAsStateWithLifecycle()
                    CollapsedSlotBar(
                        media.takeIf { hasPlayer },
                        slotActions,
                        backend.media,
                        onRight,
                        isPageOpen = navigation.page != null,
                    )
                }
            }

            val hasSheets = rememberTurn(BuildStep.REST)
            if (hasSheets || navigation.isSheetOpen) Box(workArea) {
                val covered = expanded ?: slots.layout.small
                SidePageHost(
                    model = model,
                    page = navigation.page,
                    settings = settings,
                    under = if (covered == widgets?.slot) null else slotFrame(slotStates[covered], pictures[covered]),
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
                    under = if (large == widgets?.slot) null else slotFrame(slotStates[large], pictures[large]),
                    widthDp = areaWidth.value,
                    heightDp = workHeight.value,
                )
            }

            LiveMenu(
                model = model,
                layout = layout,
                asked = asked,
                widgets = askedWidgets,
                isExpanded = expanded != null,
                actions = menuActions,
                onRight = onRight,
                modifier = Modifier
                    .padding(top = ShellMetrics.Margin, bottom = ShellMetrics.MarginBottom)
                    .absoluteOffset(x = if (onRight) maxWidth - MenuMetrics.ZoneWidth else 0.dp),
            )

            NetworksAndToast(model, layout, navigation.networksOpen, menuActions, onRight, maxWidth, workArea)
        }
    }
}

/** Тот же набор, но показан прежний виджет. */
private fun SlotWidgets.keeping(first: SlotWidgets?): SlotWidgets =
    if (first == null || first.shown !in all) this else copy(shown = first.shown, turn = first.turn)

/** Меню со своими данными: они меняются чаще остального. */
@Composable
private fun LiveMenu(
    model: ShellModel,
    layout: MenuLayout,
    asked: State<ShellNavigation>,
    widgets: State<SlotWidgets?>,
    isExpanded: Boolean,
    actions: MenuActions,
    onRight: Boolean,
    modifier: Modifier,
) {
    val navigation = asked.value
    // Раздел открыт и тогда, когда он в слоте виджетов и ничем не закрыт.
    val openPage = navigation.page ?: widgets.value?.shown?.page?.takeIf { navigation.panel == null && !isExpanded }
    val menu by model.menu.collectAsStateWithLifecycle()
    AwaitData(menu.charge == MenuCharge.Loading || menu.weather == MenuWeather.Loading)
    Menu(menu, layout, navigation, actions, onRight, modifier, openPage)
}

/** Раскрытая капсула «Сети» и сообщения у меню. */
@Composable
private fun BoxScope.NetworksAndToast(
    model: ShellModel,
    layout: MenuLayout,
    isNetworksOpen: Boolean,
    actions: MenuActions,
    onRight: Boolean,
    width: Dp,
    workArea: Modifier,
) {
    val menu by model.menu.collectAsStateWithLifecycle()
    val toast by model.toast.collectAsStateWithLifecycle()
    val showsNetworks = isNetworksOpen && layout.networks == MenuLayout.Networks.COLLAPSED
    var networkTouches by remember { mutableIntStateOf(0) }
    // Пока тоггл ждёт ответа или висит сообщение о нём, капсула не закрывается сама.
    val isBusy = toast != null || menu.wifi == RadioUi.PENDING || menu.bluetooth == RadioUi.PENDING
    LaunchedEffect(showsNetworks, isBusy, networkTouches) {
        if (!showsNetworks || isBusy) return@LaunchedEffect
        delay(BetterMotion.CONTROLS_HIDE_AFTER)
        model.navigate { closeNetworks() }
    }
    if (showsNetworks) {
        Box(workArea.pointerInput(Unit) { detectTapGestures { model.navigate { closeNetworks() } } })
    }
    AnimatedVisibility(
        showsNetworks,
        Modifier
            .absoluteOffset(
                x = if (onRight) width - ShellMetrics.ContentStart - MenuMetrics.Width else ShellMetrics.ContentStart,
                y = ShellMetrics.Margin + layout.networksTopDp.dp,
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        networkTouches++
                    }
                }
            },
        enter = fadeIn(tween(BetterMotion.STATE)),
        exit = fadeOut(tween(BetterMotion.STATE)),
    ) { NetworksPopover(menu, actions) }
    ToastHost(toast, layout, onRight, besideNetworks = showsNetworks)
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

private class ModelMenuActions(
    private val model: ShellModel,
    private val environment: LauncherEnvironment,
) : MenuActions {
    override fun openPage(page: SidePage) = model.openPage(page)
    override fun openApps() = model.navigate { toggleApps() }
    override fun openSettings() = model.navigate { toggleSettings() }
    override fun toggleRadio(radio: ShellToast.Radio) = model.toggleRadio(radio)
    override fun toggleNetworks() = model.navigate { toggleNetworks() }

    override fun runSection(item: MenuItem) {
        if (item == MenuItem.PHONE) environment.open(Intent(Intent.ACTION_DIAL))
    }
}

private class ModelMusicActions(private val model: ShellModel) : MusicActions {
    private val media get() = model.backend.media

    override fun playPause() = media.playPause()
    override fun next() = media.next()
    override fun previous() = media.previous()
    override fun seekTo(positionMs: Long) = media.seekTo(positionMs)
    override fun select(source: MediaPlayer) = media.select(source.packageName)
    override fun openPlayer(source: MediaPlayer) {
        model.backend.apps.launch(source.component)
    }

    override fun allowAccess() = model.grant(AccessItem.MEDIA)
    override fun setUpWidgets() {
        model.widgets.value?.let { widgets -> model.navigate { openPicker(widgets.slot) } }
    }
}

private class ModelWidgetActions(private val model: ShellModel) : WidgetActions {
    override fun onShown(widget: SlotWidget) = model.onWidgetShown(widget)
    override fun turnTo(widget: SlotWidget) = model.turnToWidget(widget)
    override fun onTouched() = model.backend.slots.onWidgetsTouched()
    override fun openControls() {
        model.widgets.value?.let { widgets -> model.navigate { showControls(widgets.slot) } }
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

    override fun toggleWidgetPin() = model.toggleWidgetPin()
    override fun chooseApp(slot: SlotId) = model.navigate { openPicker(slot) }
    override fun assign(slot: SlotId, app: ComponentRef) = slots.assign(slot, app)
    override fun connect() = model.connect()
    override fun reconnect() = model.reconnect()

    override fun touch(slot: SlotId, event: MotionEvent) {
        slots.dispatchTouch(slot, event)
    }
}
