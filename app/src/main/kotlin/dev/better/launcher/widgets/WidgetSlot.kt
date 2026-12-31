package dev.better.launcher.widgets

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import dev.better.launcher.ui.Assembly
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.Content
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.rememberAssembly

interface WidgetActions {
    /** Владелец долистал до виджета: он останется показанным и после перезапуска. */
    fun onShown(widget: SlotWidget)

    /** Точки: листать до виджета. */
    fun turnTo(widget: SlotWidget)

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
 * @param content содержимое виджета. Шапку он рисует сам через `header`: в ней бывают его кнопки.
 * Собранный виджет живёт и вне экрана, `isVisible` говорит, видно ли его
 */
@Composable
fun WidgetSlot(
    widgets: SlotWidgets,
    actions: WidgetActions,
    gap: @Composable (SlotWidget) -> Dp,
    modifier: Modifier = Modifier,
    cover: Bitmap? = null,
    content: @Composable ColumnScope.(widget: SlotWidget, isVisible: Boolean, PageHeader) -> Unit,
) {
    val open by rememberUpdatedState(actions::openControls)
    val touched by rememberUpdatedState(actions::onTouched)
    val touches = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touched()
        }
    }
    // Равный набор — тот же объект: собранные виджеты не пересобираются, когда меняется только показанный.
    val all = remember(widgets.all) { widgets.all }
    val canSwipe = widgets.canSwipe
    val page: @Composable (SlotWidget, Boolean, Assembly?) -> Unit = { widget, isVisible, assembly ->
        WidgetFrame(gap(widget), cover.takeIf { widget == SlotWidget.MUSIC }, assembly) {
            Part(hasParts = true) {
                content(widget, isVisible) { title, extra ->
                    Part { WidgetHeader(title, if (canSwipe) all else emptyList(), widget, actions::turnTo, extra) }
                }
            }
        }
    }
    Box(modifier.then(touches)) {
        val carousel = if (canSwipe) rememberCarousel(all, widgets, actions::onShown) else null
        Box(Modifier.fillMaxSize().handleTouches { open() }) {
            if (carousel != null) Carousel(carousel, page) else page(widgets.shown, true, null)
        }
        HandleMark(isHidden = { carousel?.isMoving == true }, Modifier.align(Alignment.TopCenter)) { open() }
    }
}

@Composable
private fun rememberCarousel(all: List<SlotWidget>, widgets: SlotWidgets, onShown: (SlotWidget) -> Unit): CarouselState {
    val report by rememberUpdatedState(onShown)
    // Другой набор — другая карусель.
    val carousel = remember(all) { CarouselState(all, widgets.shown) { report(it) } }
    // Виджет сменили точками, кнопкой меню или настройкой.
    LaunchedEffect(carousel, widgets.turn) { carousel.turnTo(widgets) }
    LaunchedEffect(carousel, carousel.resizes) { carousel.prepare() }
    return carousel
}

@Composable
private fun Carousel(carousel: CarouselState, page: @Composable (SlotWidget, Boolean, Assembly?) -> Unit) {
    val density = LocalDensity.current
    val base = LocalViewConfiguration.current
    val slop = remember(base, density) {
        object : ViewConfiguration by base {
            override val touchSlop = with(density) { DIRECTION_SLOP.toPx() }
        }
    }
    val guard = remember { SwipeGuard() }
    CompositionLocalProvider(LocalViewConfiguration provides slop, LocalSwipeGuard provides guard) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(BetterTheme.radii.slot))
                .onSizeChanged { carousel.onResized() }
                .carouselTouches(carousel, guard),
        ) {
            carousel.all.forEach { widget -> key(widget) { if (carousel.isAlive(widget)) CarouselItem(carousel, widget, page) } }
        }
    }
}

/** Виджет живёт в своём слое: в движении меняется только сдвиг слоя. */
@Composable
private fun CarouselItem(carousel: CarouselState, widget: SlotWidget, page: @Composable (SlotWidget, Boolean, Assembly?) -> Unit) {
    val isVisible by remember(carousel) { derivedStateOf { widget in carousel.visible } }
    // Виджет, с которым карусель открылась, появляется вместе со слотом. Соседи собираются по частям:
    // пока сосед не готов, едет пустой лист.
    val isFirst = remember(carousel) { Snapshot.withoutReadObservation { isVisible && !carousel.isMoving } }
    val assembly = if (isFirst) {
        null
    } else {
        rememberAssembly(inPieces = true) { if (widget in carousel.visible) BuildStep.NOW else BuildStep.REST }
    }
    LaunchedEffect(carousel) { carousel.onBuilt(widget) }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationX = carousel.offsetOf(widget) * (size.width + WIDGET_SPACING.toPx()) }
            .then(if (isVisible) Modifier else Modifier.clearAndSetSemantics {}),
    ) { page(widget, isVisible, assembly) }
}

@Composable
private fun WidgetFrame(gap: Dp, cover: Bitmap?, assembly: Assembly?, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(BetterTheme.radii.slot)
    Box(Modifier.fillMaxSize().clip(shape).background(BetterTheme.colors.solidSheet.brush)) {
        // Подложка нужна только обложке: пока её не было, собирать её незачем. Появившись, она остаётся и гаснет плавно.
        val hadCover = remember { booleanArrayOf(false) }
        hadCover[0] = hadCover[0] || cover != null
        if (BetterTheme.effects.sheetBlur > 0.dp && hadCover[0]) Part { CoverBackdrop(cover) }
        Column(
            Modifier
                .fillMaxSize()
                .border(1.dp, BetterTheme.colors.sheetBorder, shape)
                .padding(20.dp)
                .then(assembly?.modifier ?: Modifier),
            Arrangement.spacedBy(gap),
        ) {
            if (assembly == null) content() else assembly.Content { content() }
        }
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
    all: List<SlotWidget>,
    current: SlotWidget,
    onNext: (SlotWidget) -> Unit,
    extra: @Composable RowScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, BetterTheme.type.title)
        extra()
        if (all.isNotEmpty()) Dots(all, current, onNext)
    }
}

/** Место в карусели. Касание открывает следующий виджет: запасной путь, если жест не удался. */
@Composable
private fun Dots(all: List<SlotWidget>, current: SlotWidget, onNext: (SlotWidget) -> Unit) {
    val interaction = rememberInteraction()
    val index = all.indexOf(current)
    val label = stringResource(R.string.widget_position, index + 1, all.size)
    Box(
        Modifier
            .press(interaction, { onNext(all[(index + 1) % all.size]) })
            .pressEffect(interaction, RoundedCornerShape(12.dp))
            .height(56.dp)
            .widthIn(min = 56.dp)
            .semantics { contentDescription = label },
        Alignment.CenterEnd,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(all.size) {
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
private fun HandleMark(isHidden: () -> Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val label = stringResource(R.string.slot_controls)
    val open by rememberUpdatedState(onOpen)
    val alpha by animateFloatAsState(if (isHidden()) 0f else 1f, tween(BetterMotion.STATE), label = "handle")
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
