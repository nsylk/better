package dev.better.launcher.widgets

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.SlotWidget
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.pages.PageHeader
import dev.better.launcher.slots.HandleGesture
import dev.better.launcher.slots.HandleGesture.Verdict
import dev.better.launcher.slots.blurred
import kotlinx.coroutines.flow.drop

interface WidgetActions {
    /** Владелец долистал до виджета: он останется показанным и после перезапуска. */
    fun onShown(widget: SlotWidget)

    fun openControls()

    /** Палец коснулся слота: «Назад» после этого не уходит приложению в соседнем. */
    fun onTouched()
}

/** С этой ширины виджет раскладывается в две колонки: слот 768 dp. */
val WIDE_WIDGET = 720.dp

/**
 * Слот с виджетами: карусель по кругу или один закреплённый. Завесы и поверхности здесь нет,
 * содержимое перестраивается вместе с шириной слота.
 *
 * @param gap промежуток между шапкой и содержимым виджета
 * @param cover обложка трека: в Rivian она размытая лежит под листом «Музыки»
 * @param content содержимое виджета. Шапку он рисует сам через `header`: в ней бывают его кнопки
 */
@Composable
fun WidgetSlot(
    widgets: SlotWidgets,
    actions: WidgetActions,
    gap: @Composable (SlotWidget) -> Dp,
    modifier: Modifier = Modifier,
    cover: Bitmap? = null,
    content: @Composable ColumnScope.(SlotWidget, PageHeader) -> Unit,
) {
    val open by rememberUpdatedState(actions::openControls)
    val touched by rememberUpdatedState(actions::onTouched)
    val touches = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touched()
        }
    }
    Box(modifier.then(touches)) {
        var isMoving = false
        Box(Modifier.fillMaxSize().handleTouches { open() }) {
            val page: @Composable (SlotWidget) -> Unit = { widget ->
                WidgetFrame(gap(widget), cover.takeIf { widget == SlotWidget.MUSIC }) {
                    content(widget) { title, extra -> WidgetHeader(title, widgets, widget, { actions.onShown(it) }, extra) }
                }
            }
            if (widgets.canSwipe) {
                // Другой набор — другая карусель: номера прежней к нему не подходят.
                key(widgets.all) {
                    val pager = rememberCarousel(widgets, actions::onShown)
                    isMoving = pager.isScrollInProgress
                    Carousel(pager, page = { page(widgets.all[it % widgets.all.size]) })
                }
            } else {
                page(widgets.shown)
            }
        }
        HandleMark(isHidden = isMoving, Modifier.align(Alignment.TopCenter)) { open() }
    }
}

/** Столько кругов в каждую сторону: до края карусели владелец не долистает. */
private const val TURNS = 1_000

@Composable
private fun rememberCarousel(widgets: SlotWidgets, onShown: (SlotWidget) -> Unit): PagerState {
    val size = widgets.all.size
    val pager = rememberPagerState(initialPage = TURNS * size + widgets.all.indexOf(widgets.shown)) { 2 * TURNS * size }
    val current by rememberUpdatedState(widgets)
    val shown by rememberUpdatedState(onShown)
    fun widgetAt(page: Int) = widgets.all[page % size]
    val command = remember(pager) { CarouselCommand() }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            // Остановка на полпути к чужой команде — не выбор владельца.
            if (!command.isRunning && widgetAt(page) != current.shown) shown(widgetAt(page))
        }
    }
    // Виджет сменили точками, кнопкой меню или настройкой.
    LaunchedEffect(widgets.shown) {
        val from = pager.settledPage
        val steps = widgets.copy(shown = widgetAt(from)).stepsTo(widgets.shown)
        if (steps == 0) return@LaunchedEffect
        command.run { pager.turnTo(from + steps) }
    }
    return pager
}

/**
 * Листает до [page], даже если на карусели лежит палец: кнопка важнее. Обычная анимация пагера уступает и пальцу,
 * и доводке прерванного жеста, поэтому приоритет держится до самого конца.
 */
private suspend fun PagerState.turnTo(page: Int) {
    val step = layoutInfo.pageSize + layoutInfo.pageSpacing
    if (layoutInfo.pageSize == 0) return scrollToPage(page)
    scroll(MutatePriority.PreventUserInput) {
        updateTargetPage(page)
        val distance = (page - currentPage - currentPageOffsetFraction) * step
        var passed = 0f
        animate(0f, distance, animationSpec = tween(BetterMotion.PANEL, easing = BetterMotion.EasingIn)) { value, _ ->
            passed += scrollBy(value - passed)
        }
    }
    // Доли пикселя, которые накопились за анимацию.
    if (currentPageOffsetFraction != 0f) scrollToPage(page)
}

/** Карусель листает не палец, а точки, кнопка меню или настройка. */
private class CarouselCommand {
    var isRunning = false
        private set

    suspend fun run(action: suspend () -> Unit) {
        isRunning = true
        try {
            action()
        } finally {
            isRunning = false
        }
    }
}

/** Первые 12 dp решают, чей жест: вбок листает карусель, вниз прокручивает содержимое. */
private val DIRECTION_SLOP = 12.dp

/** С этого сдвига виджет перелистывается, даже если палец остановился. */
private val TURN_FROM = 64.dp

@Composable
private fun Carousel(pager: PagerState, page: @Composable (Int) -> Unit) {
    val density = LocalDensity.current
    val base = LocalViewConfiguration.current
    val slop = remember(base, density) {
        object : ViewConfiguration by base {
            override val touchSlop = with(density) { DIRECTION_SLOP.toPx() }
        }
    }
    val width = with(density) { pager.layoutInfo.pageSize.toDp() }
    val threshold = if (width > TURN_FROM) TURN_FROM / width else 0.5f
    // Библиотека помнит порог, с которым создана, а ширина известна не сразу и меняется вместе со слотом.
    val fling = key(threshold) {
        PagerDefaults.flingBehavior(
            pager,
            snapAnimationSpec = tween(BetterMotion.PANEL, easing = BetterMotion.EasingIn),
            snapPositionalThreshold = threshold,
        )
    }
    CompositionLocalProvider(LocalViewConfiguration provides slop) {
        HorizontalPager(
            pager,
            Modifier.fillMaxSize().clip(RoundedCornerShape(BetterTheme.radii.slot)),
            pageSpacing = 12.dp,
            flingBehavior = fling,
        ) { page(it) }
    }
}

@Composable
private fun WidgetFrame(gap: Dp, cover: Bitmap?, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(BetterTheme.radii.slot)
    Box(Modifier.fillMaxSize().clip(shape).background(BetterTheme.colors.solidSheet.brush)) {
        if (BetterTheme.effects.sheetBlur > 0.dp) CoverBackdrop(cover)
        Column(
            Modifier.fillMaxSize().border(1.dp, BetterTheme.colors.sheetBorder, shape).padding(20.dp),
            Arrangement.spacedBy(gap),
            content = content,
        )
    }
}

/** Плотность листа над обложкой: второй текст читается и на белой, и на чёрной. */
internal fun coverSheetAlpha(isLight: Boolean): Float = if (isLight) 0.80f else 0.76f

/** Размытая обложка и лист над ней. Новая обложка проявляется вместе с картинкой в виджете. */
@Composable
private fun CoverBackdrop(cover: Bitmap?) {
    val sheet = BetterTheme.colors.sheet.start.copy(alpha = coverSheetAlpha(BetterTheme.colors.isLight))
    val sigma = BetterTheme.effects.sheetBlur + COVER_EXTRA_BLUR
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth + COVER_BLEED * 2
        val height = maxHeight + COVER_BLEED * 2
        val image = blurred(cover, width.value, height.value, marginDp = 0f, sigma.value, saturation = 1.2f)
        Crossfade(image, animationSpec = tween(COVER_FADE_MS), label = "backdrop") { shown ->
            if (shown != null) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Image(shown, null, Modifier.requiredSize(width, height), contentScale = ContentScale.FillBounds)
                    Box(Modifier.fillMaxSize().background(sheet))
                }
            }
        }
    }
}

/** Размытие сильнее, чем под страницей: снимок приложения бледный, а обложка яркая. */
private val COVER_EXTRA_BLUR = 14.dp

/** Обложка шире слота, чтобы у его краёв не было видно края картинки. */
private val COVER_BLEED = 60.dp

@Composable
private fun WidgetHeader(
    title: String,
    widgets: SlotWidgets,
    current: SlotWidget,
    onNext: (SlotWidget) -> Unit,
    extra: @Composable RowScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, BetterTheme.type.title)
        extra()
        if (widgets.canSwipe) Dots(widgets.copy(shown = current), onNext)
    }
}

/** Место в карусели. Касание открывает следующий виджет: запасной путь, если жест не удался. */
@Composable
private fun Dots(widgets: SlotWidgets, onNext: (SlotWidget) -> Unit) {
    val interaction = rememberInteraction()
    val index = widgets.all.indexOf(widgets.shown)
    val label = stringResource(R.string.widget_position, index + 1, widgets.all.size)
    Box(
        Modifier
            .press(interaction, { onNext(widgets.next) })
            .pressEffect(interaction, RoundedCornerShape(12.dp))
            .height(56.dp)
            .widthIn(min = 56.dp)
            .semantics { contentDescription = label },
        Alignment.CenterEnd,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(widgets.all.size) {
                val isCurrent = it == index
                Box(
                    Modifier
                        .size(if (isCurrent) 24.dp else 8.dp, 8.dp)
                        .background(
                            if (isCurrent) BetterTheme.colors.selected else BetterTheme.colors.mute,
                            RoundedCornerShape(4.dp),
                        ),
                )
            }
        }
    }
}

/**
 * Ручка поверх шапки, под которой бывают кнопки виджета. Протянуть вниз или задержать палец — контролы слота,
 * остальное достаётся содержимому: касание — кнопке, сдвиг вбок — карусели.
 */
private fun Modifier.handleTouches(onMargin: Boolean = false, onOpen: () -> Unit): Modifier = pointerInput(onMargin) {
    val zoneWidth = HandleGesture.WIDTH.dp.toPx()
    val zoneHeight = (HandleGesture.HEIGHT - HandleGesture.MARGIN).dp.toPx()
    // Поле экрана над слотом ничьё: там контролы открывает и простое касание.
    val top = if (onMargin) 0 else HandleGesture.MARGIN
    awaitEachGesture {
        // Проход «сверху вниз»: ручка видит касание раньше содержимого и может его забрать.
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val left = (size.width - zoneWidth) / 2
        if (down.position.x !in left..left + zoneWidth || down.position.y > zoneHeight) return@awaitEachGesture
        fun dpX(x: Float) = (x - left).toDp().value
        fun dpY(y: Float) = y.toDp().value + top
        val gesture = HandleGesture(dpX(down.position.x), dpY(down.position.y), overApp = true)
        val verdict = withTimeoutOrNull(HandleGesture.HOLD_MS) {
            var result = Verdict.WAIT
            while (result == Verdict.WAIT) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                result = when {
                    change == null -> Verdict.NOTHING
                    !change.pressed -> gesture.onUp()
                    else -> gesture.onMove(dpX(change.position.x), dpY(change.position.y))
                }
            }
            result
        } ?: gesture.onHold()
        if (verdict != Verdict.CONTROLS) return@awaitEachGesture
        onOpen()
        // Остаток жеста содержимому не нужен: иначе отпущенный палец нажал бы кнопку под ручкой.
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
}

/** Полоска ручки и касание поля экрана над слотом. Пока карусель движется, ручки не видно. */
@Composable
private fun HandleMark(isHidden: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val label = stringResource(R.string.slot_controls)
    val open by rememberUpdatedState(onOpen)
    val alpha by animateFloatAsState(if (isHidden) 0f else 1f, tween(BetterMotion.STATE), label = "handle")
    Box(
        modifier
            .offset(y = (-HandleGesture.MARGIN).dp)
            .size(HandleGesture.WIDTH.dp, HandleGesture.MARGIN.dp)
            .semantics {
                contentDescription = label
                onClick {
                    open()
                    true
                }
            }
            .handleTouches(onMargin = true) { open() },
    )
    Box(
        modifier
            .padding(top = 8.dp)
            .alpha(alpha)
            .size(56.dp, 6.dp)
            .background(BetterTheme.colors.mute, RoundedCornerShape(3.dp)),
    )
}
