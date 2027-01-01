package dev.better.launcher.slots

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.better.core.data.settings.SlotWidget
import dev.better.core.design.component.FloatingBar
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.Segmented
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotsConfig
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.shell.ChannelWait
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.Content
import dev.better.launcher.ui.rememberAssembly
import dev.better.launcher.ui.rememberTurn
import dev.better.launcher.widgets.SlotWidgets
import dev.better.launcher.widgets.WIDE_WIDGET
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Что слоты просят сделать оболочку. Само состояние слотов меняет `SlotController`. */
interface SlotActions {
    fun showControls(slot: SlotId)
    fun hideControls()
    fun setRatio(ratio: SlotRatio)
    fun swapSides()
    fun expand(slot: SlotId)
    fun collapse()
    fun back(slot: SlotId)
    fun restart(slot: SlotId)
    fun retry(slot: SlotId)
    fun openInSystem(slot: SlotId)
    fun openSplit(slot: SlotId)
    fun chooseApp(slot: SlotId)
    fun assign(slot: SlotId, app: ComponentRef)

    /** «Подключить»: вернуть доступ к окнам. */
    fun connect()

    /** Касание ручки, которое предназначено приложению под ней. */
    fun touch(slot: SlotId, event: MotionEvent)

    /** Закрепить показанный виджет или снова листать. */
    fun toggleWidgetPin()

    /** Показать системный запрос отладки ещё раз. */
    fun reconnect()
}

private val GUTTER = 12.dp

/**
 * Два слота с полосой между ними. Занимает рабочую область рядом с меню.
 *
 * @param controls слот, у которого показаны контролы
 * @param widgets слот, который вместо приложения показывает виджеты
 * @param channelWait чего ждать, пока окна приложений недоступны
 * @param cover обложка трека, от неё ореол «Музыки»
 * @param widgetSlot его содержимое на своём месте. `isWide` — ширины хватает на две колонки
 */
@Composable
fun SlotArea(
    config: SlotsConfig,
    states: Map<SlotId, SlotState>,
    expanded: SlotId?,
    controls: SlotId?,
    menuOnRight: Boolean,
    pictures: SlotPictures,
    actions: SlotActions,
    surface: @Composable (SlotId, settled: Boolean, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    showHalo: Boolean = true,
    widgets: SlotWidgets? = null,
    channelWait: ChannelWait = ChannelWait.NONE,
    cover: Bitmap? = null,
    widgetSlot: @Composable (SlotWidgets, isWide: Boolean, Modifier) -> Unit = { _, _, _ -> },
) {
    BoxWithConstraints(modifier) {
        val areaWidth = maxWidth.value
        val geometry = SlotGeometry.of(config.layout, menuOnRight, areaWidth, GUTTER.value)
        val goal = SlotPlaces.of(geometry, expanded, areaWidth)
        val motion = remember { SlotMotion(goal) }
        LaunchedEffect(goal) { motion.follow(goal) }
        val settled = motion.isSettled(goal)
        val small by rememberUpdatedState(config.layout.small)
        val places = motion.places

        fun placed(slot: SlotId) = Modifier
            .zIndex(places[slot].width)
            .absoluteOffset(x = places[slot].x.dp)
            .width(places[slot].width.dp)
            .fillMaxHeight()

        // Завеса держится и после движения, пока приложение не перестроится под новый размер.
        LaunchedEffect(settled) { if (!settled) SlotId.entries.forEach(pictures::expectRedraw) }

        // Живёт дольше самого слота: вернувшись из-под раскрытого соседа, он не собирается по частям заново.
        val assemblies = SlotId.entries.associateWith { slot ->
            key(slot) {
                rememberAssembly(inPieces = slot == widgets?.slot) {
                    if (slot == small) BuildStep.SMALL_SLOT else BuildStep.LARGE_SLOT
                }
            }
        }
        val hasSurfaces = rememberTurn(BuildStep.MENU)
        val main = mainSlot(config.layout, states, expanded)
        // Раскрытый слот накрывает соседа, и тот исчезает, только когда движение закончилось.
        val visible = SlotId.entries.filter { expanded == null || expanded == it || !settled }
        // Под открытой панелью ореол выглядывал бы из-за её краёв.
        if (rememberTurn(BuildStep.REST) && showHalo) {
            Box(Modifier.fillMaxSize()) {
                visible.forEach { slot ->
                    key(slot) {
                        if (slot == widgets?.slot) {
                            CoverGlow(cover.takeIf { widgets.shown == SlotWidget.MUSIC }, placed(slot))
                        } else {
                            SlotGlow(states[slot] ?: SlotState.Empty, pictures[slot], placed(slot))
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            visible.forEach { slot ->
                key(slot) {
                    val assembly = assemblies.getValue(slot)
                    if (slot == widgets?.slot) {
                        assembly.Content {
                            // Завеса не нужна: виджет перестраивается вместе с шириной.
                            widgetSlot(widgets, places[slot].width >= WIDE_WIDGET.value, placed(slot).then(assembly.modifier))
                        }
                    } else if (hasSurfaces) {
                        SlotFrame(
                            slot = slot,
                            state = states[slot] ?: SlotState.Empty,
                            isMain = slot == main,
                            picture = pictures[slot],
                            isResizing = !settled,
                            isRedrawing = pictures.isRedrawing(slot),
                            onReveal = { pictures.reveal(slot) },
                            actions = actions,
                            assembly = assembly,
                            channelWait = channelWait,
                            modifier = placed(slot),
                        ) { surface(slot, settled, Modifier.fillMaxSize()) }
                    }
                    // Приложение успело нарисоваться раньше своего шага: прятать его незачем.
                    val hasPicture = (states[slot] as? SlotState.Running)?.display != null && !pictures.isRedrawing(slot)
                    if (!assembly.isShown && !hasPicture) EmptyPlate(placed(slot).then(assembly.beforeModifier))
                }
            }
        }

        val scope = rememberCoroutineScope()
        val free = areaWidth - GUTTER.value
        val dragging = motion.isDragging
        val current by rememberUpdatedState(geometry)
        fun dragged(leftWidth: Float) =
            SlotPlaces.of(current.copy(leftWidth = leftWidth, rightWidth = free - leftWidth), null, areaWidth)
        if (rememberTurn(BuildStep.REST) || controls != null) SlotControls(
            slot = controls,
            expanded = expanded,
            widgets = widgets,
            places = places,
            isDragging = dragging,
            visibleRatio = if (dragging) {
                SlotGeometry.nearestVisibleRatio(places.dividerX - GUTTER.value / 2, areaWidth, GUTTER.value)
            } else {
                SlotGeometry.visibleRatio(config.layout.ratio, menuOnRight)
            },
            actions = actions,
            onSelectRatio = { actions.setRatio(SlotGeometry.visibleRatio(it, menuOnRight)) },
            onDrag = { delta ->
                val limit = free * MIN_SHARE
                val left = motion.places.dividerX - GUTTER.value / 2 + delta
                motion.drag(dragged(left.coerceIn(limit, free - limit)))
            },
            onDragEnd = {
                val left = motion.places.dividerX - GUTTER.value / 2
                val nearest = SlotGeometry.nearestVisibleRatio(left, areaWidth, GUTTER.value)
                actions.setRatio(SlotGeometry.visibleRatio(nearest, menuOnRight))
                val width = free * nearest.first / (nearest.first + nearest.second)
                scope.launch { motion.release(dragged(width)) }
            },
        )
    }
}

/** Меньше четверти ширины слот не сжимается даже во время перетаскивания. */
private const val MIN_SHARE = 0.25f

@Composable
private fun SlotControls(
    slot: SlotId?,
    expanded: SlotId?,
    widgets: SlotWidgets?,
    places: SlotPlaces,
    isDragging: Boolean,
    visibleRatio: SlotRatio,
    actions: SlotActions,
    onSelectRatio: (SlotRatio) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    // Последний слот остаётся известен, пока контролы гаснут.
    var last by remember { mutableStateOf(slot ?: SlotId.A) }
    if (slot != null) last = slot
    val visible = slot != null

    var touches by remember { mutableIntStateOf(0) }
    val hide by rememberUpdatedState(actions::hideControls)
    LaunchedEffect(slot, touches, isDragging) {
        // Пока палец на полосе, контролы не гаснут, даже если он замер.
        if (slot == null || isDragging) return@LaunchedEffect
        delay(BetterMotion.CONTROLS_HIDE_AFTER)
        hide()
    }

    Box(
        if (!visible) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                // Любое касание контролов отодвигает скрытие, тап мимо скрывает сразу.
                .pointerInput(Unit) {
                    awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); touches++ } }
                }
                .pointerInput(Unit) { detectTapGestures { hide() } }
        },
    ) {
        AnimatedVisibility(
            visible && !isDragging,
            Modifier.absoluteOffset(x = places[last].x.dp).width(places[last].width.dp).padding(top = 16.dp),
            enter = fadeIn(tween(BetterMotion.STATE)) + slideInVertically(tween(BetterMotion.STATE)) { -it / 9 },
            exit = fadeOut(tween(BetterMotion.STATE)) + slideOutVertically(tween(BetterMotion.STATE)) { -it / 9 },
        ) {
            Box(contentAlignment = Alignment.TopCenter) {
                if (last == widgets?.slot) WidgetBar(widgets, actions) else SlotBar(last, expanded != null, actions)
            }
        }

        AnimatedVisibility(
            visible && expanded == null,
            Modifier.fillMaxSize(),
            enter = fadeIn(tween(BetterMotion.STATE)),
            exit = fadeOut(tween(BetterMotion.STATE)),
        ) {
            Box(Modifier.fillMaxSize()) {
                Divider(places.dividerX, onDrag, onDragEnd)
                RatioBar(visibleRatio, onSelectRatio, actions::swapSides, places.dividerX)
            }
        }
    }
}

/** Пять действий со слотом. Удержание показывает подпись. */
@Composable
private fun SlotBar(slot: SlotId, isExpanded: Boolean, actions: SlotActions) {
    FloatingBar {
        IconButton(BetterIcon.BACK, stringResource(R.string.action_back), { actions.back(slot) }, hint = true)
        IconButton(BetterIcon.RESTART, stringResource(R.string.slot_restart), { actions.restart(slot) }, hint = true)
        IconButton(BetterIcon.APPS, stringResource(R.string.slot_change_app), { actions.chooseApp(slot) }, hint = true)
        if (isExpanded) {
            IconButton(BetterIcon.COLLAPSE, stringResource(R.string.slot_restore_two), actions::collapse, hint = true)
        } else {
            IconButton(BetterIcon.EXPAND, stringResource(R.string.slot_expand), { actions.expand(slot) }, hint = true)
        }
        IconButton(
            BetterIcon.EXTERNAL,
            stringResource(R.string.slot_open_in_system),
            { actions.openInSystem(slot) },
            hint = true,
        )
    }
}

/** Перезапускать и раскрывать у виджетов нечего: остаётся выбор содержимого и закрепление. */
@Composable
private fun WidgetBar(widgets: SlotWidgets, actions: SlotActions) {
    FloatingBar {
        IconButton(
            BetterIcon.APPS,
            stringResource(R.string.slot_change_content),
            { actions.chooseApp(widgets.slot) },
            hint = true,
        )
        IconButton(
            BetterIcon.PIN,
            stringResource(R.string.widget_pin),
            actions::toggleWidgetPin,
            selected = widgets.isPinned,
            hint = true,
        )
    }
}

@Composable
private fun Divider(
    x: Float,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val colors = BetterTheme.colors
    val density = LocalDensity.current.density
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val color = if (colors.isLight && BetterTheme.family == ThemeFamily.RIVIAN) colors.accent else colors.selected
    val glow = if (colors.isLight) 0f else (0.6f * BetterTheme.effects.glow).coerceAtMost(1f)
    Box(
        Modifier
            .absoluteOffset(x = (x - ZONE / 2).dp)
            .fillMaxHeight()
            .width(ZONE.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag(0f) },
                    onDragEnd = { end() },
                    onDragCancel = { end() },
                ) { change, amount ->
                    change.consume()
                    drag(amount / density)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .softShadow(RoundedCornerShape(4.dp), 18.dp, colors.accent.copy(alpha = glow))
                .size(8.dp, 112.dp)
                .background(color, RoundedCornerShape(4.dp)),
        )
    }
}

/** Ширина зоны, за которую можно тянуть полосу. */
private const val ZONE = 56

@Composable
private fun RatioBar(selected: SlotRatio, onSelect: (SlotRatio) -> Unit, onSwap: () -> Unit, centerX: Float) {
    Box(Modifier.fillMaxSize(), AbsoluteAlignment.BottomLeft) {
        FloatingBar(
            Modifier
                .absoluteOffset(x = (centerX - RATIO_BAR_WIDTH / 2).dp)
                .padding(bottom = 40.dp),
        ) {
            Segmented(
                options = SlotRatio.entries,
                selected = selected,
                onSelect = onSelect,
                label = stringResource(R.string.slot_ratio),
                modifier = Modifier.width(216.dp),
            ) { "${it.first}:${it.second}" }
            IconButton(BetterIcon.SWAP_SIDES, stringResource(R.string.slot_swap), onSwap)
        }
    }
}

private const val RATIO_BAR_WIDTH = 296
