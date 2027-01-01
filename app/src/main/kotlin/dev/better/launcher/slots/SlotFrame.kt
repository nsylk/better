package dev.better.launcher.slots

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Text
import dev.better.core.design.effect.LowResBlur
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.shell.ChannelWait
import dev.better.launcher.ui.AppIcon
import dev.better.launcher.ui.Assembly
import dev.better.launcher.ui.Content
import dev.better.launcher.ui.LocalAppCatalog
import dev.better.launcher.widgets.COVER_FADE_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt

/**
 * Рамка слота: скругление, живая картинка или состояние, ручка сверху. Ореол рисует [SlotGlow].
 *
 * @param isWide большой слот показывает подробное сообщение, малый — короткое
 * @param picture уменьшенный кадр, размывается под завесой
 * @param isResizing слот движется или меняет ширину
 * @param isRedrawing приложение ещё не нарисовалось в новом размере
 * @param onReveal владелец не хочет ждать и коснулся завесы
 * @param assembly при запуске содержимое появляется в свой черёд, а поверхность нужна раньше: без неё приложение ждёт
 * @param channelWait чего ждать, пока окна приложений недоступны
 * @param surface живая картинка. Лежит под состоянием, чтобы дисплей был готов до запуска
 */
@Composable
fun SlotFrame(
    slot: SlotId,
    state: SlotState,
    isWide: Boolean,
    picture: Bitmap?,
    isResizing: Boolean,
    isRedrawing: Boolean,
    onReveal: () -> Unit,
    actions: SlotActions,
    assembly: Assembly,
    modifier: Modifier = Modifier,
    channelWait: ChannelWait = ChannelWait.NONE,
    surface: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(BetterTheme.radii.slot)
    val isBlank = (state as? SlotState.Running)?.display != null && isRedrawing
    // Запущенное приложение ещё не нарисовалось: до первого кадра слот показывает запуск, а не завесу.
    var isLaunching by remember { mutableStateOf(false) }
    if (state is SlotState.Starting || state is SlotState.Restoring) isLaunching = true else if (!isBlank) isLaunching = false
    val shown = if (state is SlotState.Running && isLaunching) SlotState.Starting(state.app) else state
    val running = shown as? SlotState.Running
    val preview = running?.takeIf { it.display == null }?.let { LocalSlotPreviews.current.of(it.app) }
    Box(modifier) {
        Box(Modifier.fillMaxSize().clip(shape)) {
            // Слот, который возвращается из-под раскрытого соседа, получает поверхность только на своём месте:
            // новая поверхность чёрная и видна сквозь соседнюю, пока та не закрыта завесой.
            var isPlaced by remember { mutableStateOf(!isResizing) }
            if (!isResizing) isPlaced = true
            if (state.needsSurface && isPlaced) surface()
            Box(Modifier.fillMaxSize().then(assembly.modifier)) {
                assembly.Content {
                    if (running != null) {
                        if (running.display == null) MockPicture(running.app, preview)
                        SlotVeil(
                            running.app,
                            preview ?: picture,
                            isShown = isResizing || isBlank,
                            isWaiting = isBlank && !isResizing,
                            onReveal = onReveal,
                        )
                    }
                    var last by remember { mutableStateOf(shown) }
                    if (running == null) last = shown
                    AnimatedVisibility(
                        running == null,
                        enter = EnterTransition.None,
                        exit = fadeOut(tween(BetterMotion.STATE)),
                    ) {
                        StatePlate(shape, onTap = onReveal.takeIf { isLaunching }) { SlotStateContent(slot, last, isWide, actions, channelWait) }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().then(assembly.modifier)) {
            assembly.Content {
                // Без доступа к окнам контролы ничего не меняют: слот сам предлагает подключение.
                if (state != SlotState.Empty && !state.isShellProblem && !(running != null && isResizing)) {
                    Handle(
                        onPicture = running != null,
                        // На завесе и в состояниях слота касаться нечего, кроме самой ручки.
                        app = running?.takeIf { it.display != null && !isBlank }?.let { { event -> actions.touch(slot, event) } },
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) { actions.showControls(slot) }
                }
            }
        }
    }
}

/** Место слота при запуске: та же подложка, на которую потом ложится содержимое. */
@Composable
internal fun EmptyPlate(modifier: Modifier) {
    val shape = RoundedCornerShape(BetterTheme.radii.slot)
    Box(
        modifier
            .clip(shape)
            .background(BetterTheme.colors.solidSheet.brush)
            .border(1.dp, BetterTheme.colors.sheetBorder, shape),
    )
}

/** Непрозрачная подложка сообщения: сквозь неё не видно ни пустой поверхности, ни соседнего ореола. */
@Composable
private fun StatePlate(shape: Shape, onTap: (() -> Unit)?, content: @Composable () -> Unit) {
    val tap by rememberUpdatedState(onTap)
    Box(
        Modifier
            .fillMaxSize()
            .background(BetterTheme.colors.solidSheet.brush)
            .border(1.dp, BetterTheme.colors.sheetBorder, shape)
            .pointerInput(Unit) { detectTapGestures { tap?.invoke() } }
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * Поверхность нужна до запуска приложения. После [SlotFailure.DISPLAY_FAILED] тоже: контроллер не дождался
 * её вовремя и сам повторит запуск, как только она появится. Так бывает при медленном старте и после мастера.
 */
internal val SlotState.needsSurface: Boolean
    get() = when (this) {
        is SlotState.Starting, is SlotState.Restoring -> true
        is SlotState.Running -> display != null
        is SlotState.Lost -> reason == SlotFailure.DISPLAY_FAILED
        SlotState.Empty, SlotState.Widgets, is SlotState.Fallback -> false
    }

private val SlotState.isShellProblem: Boolean
    get() = this is SlotState.Lost &&
        (reason == SlotFailure.SHELL_UNAVAILABLE || reason == SlotFailure.SHELL_NEEDS_AUTHORIZATION)

private val HANDLE_OUTLINE = 2.dp

/**
 * Зона 120 × 56 dp: 16 dp поля экрана над слотом и 40 dp внутри.
 *
 * @param app куда уходят касания, которые предназначены приложению, координаты от угла слота. `null`, если его нет
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Handle(onPicture: Boolean, app: ((MotionEvent) -> Unit)?, modifier: Modifier, onOpen: () -> Unit) {
    val label = stringResource(R.string.slot_controls)
    val mute = BetterTheme.colors.mute
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val touches = remember(scope, density) { HandleTouches(scope, density) }
    touches.onOpen = onOpen
    touches.app = app
    Box(
        modifier
            .offset(y = (-HandleGesture.MARGIN).dp)
            .size(HandleGesture.WIDTH.dp, HandleGesture.HEIGHT.dp)
            .onPlaced { touches.origin = it.positionInParent() }
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    onOpen()
                    true
                }
            }
            .pointerInteropFilter(onTouchEvent = touches::onEvent)
            .padding(top = if (onPicture) 24.dp - HANDLE_OUTLINE else 24.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val shape = RoundedCornerShape(3.dp)
        Box(
            if (onPicture) {
                // Тёмный контур держит ручку видимой на светлом окне.
                Modifier
                    .border(HANDLE_OUTLINE, Color.Black.copy(alpha = 0.55f), RoundedCornerShape(5.dp))
                    .padding(HANDLE_OUTLINE)
                    .size(56.dp, 6.dp)
                    .background(Color.White, shape)
            } else {
                Modifier.size(56.dp, 6.dp).background(mute, shape)
            },
        )
    }
}

/** Mock: живой картинки нет, вместо неё иконка и имя приложения. */
@Composable
private fun MockPicture(app: ComponentRef, preview: Bitmap?) {
    val label = LocalAppCatalog.current.label(app)
    if (preview != null) {
        Image(
            preview.asImageBitmap(),
            contentDescription = label,
            modifier = Modifier.fillMaxSize(),
            alignment = Alignment.BottomCenter,
            contentScale = ContentScale.Crop,
        )
        return
    }
    val colors = BetterTheme.colors
    Box(
        Modifier.fillMaxSize().background(colors.solidSheet.brush),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(app, size = 96.dp)
            Text(label, style = BetterTheme.type.title)
        }
    }
}

private const val HALO_SIGMA = 34f
private const val HALO_MARGIN = 72f
private const val HALO_INSET = 6f

/**
 * Ореол работающего слота. Лежит под обоими слотами: иначе свет одного окна ложился бы на соседнее.
 *
 * @param picture уменьшенный кадр живой поверхности
 */
@Composable
fun SlotGlow(state: SlotState, picture: Bitmap?, modifier: Modifier) {
    val running = state as? SlotState.Running ?: return
    if (!BetterTheme.effects.slotHalo) return
    val frame = if (running.display == null) LocalSlotPreviews.current.of(running.app) else picture
    if (frame != null) SlotHalo(frame, modifier)
}

/** Ореол слота с «Музыкой»: свет обложки вместо кадра приложения. */
@Composable
fun CoverGlow(cover: Bitmap?, modifier: Modifier) {
    if (cover != null && BetterTheme.effects.slotHalo) SlotHalo(cover, modifier, COVER_FADE_MS)
}

/** Размытая копия кадра, которая выглядывает из-под слота. Новый кадр плавно сменяет прежний. */
@Composable
private fun SlotHalo(frame: Bitmap, modifier: Modifier, crossfadeMs: Int = HALO_CROSSFADE_MS) {
    val strength = if (BetterTheme.colors.isLight) 0.35f else 0.5f
    BoxWithConstraints(modifier) {
        val width = maxWidth.value - 2 * HALO_INSET
        val height = maxHeight.value - 2 * HALO_INSET
        val halo = blurred(frame, width, height, HALO_MARGIN, HALO_SIGMA, saturation = 1.5f)
        var previous by remember { mutableStateOf<ImageBitmap?>(null) }
        val progress = remember { Animatable(0f) }
        LaunchedEffect(halo) {
            if (halo == null) return@LaunchedEffect
            progress.snapTo(0f)
            progress.animateTo(1f, tween(crossfadeMs))
            previous = halo
        }
        // Рисуется без отдельного слоя: слой обрезал бы ореол по границе слота.
        Box(
            Modifier.matchParentSize().drawBehind {
                previous?.let { if (progress.value < 1f) halo(it, strength * (1f - progress.value)) }
                halo?.let { halo(it, strength * progress.value) }
            },
        )
    }
}

private fun DrawScope.halo(image: ImageBitmap, alpha: Float) {
    val shift = (HALO_INSET - HALO_MARGIN).dp.toPx().roundToInt()
    drawImage(
        image,
        dstOffset = IntOffset(shift, shift),
        dstSize = IntSize(size.width.roundToInt() - 2 * shift, size.height.roundToInt() - 2 * shift),
        alpha = alpha,
        filterQuality = FilterQuality.High,
    )
}

private const val HALO_CROSSFADE_MS = 600

/** Где считается размытие. Тесты подменяют, чтобы кадр был готов сразу. */
val LocalBlurContext = staticCompositionLocalOf<CoroutineContext> { Dispatchers.Default }

/** Размытие считается вне главного потока, до готовности возвращает `null`. */
@Composable
fun blurred(
    frame: Bitmap?,
    widthDp: Float,
    heightDp: Float,
    marginDp: Float,
    sigmaDp: Float,
    saturation: Float,
): ImageBitmap? {
    val context = LocalBlurContext.current
    return produceState<ImageBitmap?>(null, frame, widthDp, heightDp, sigmaDp) {
        value = frame?.let {
            withContext(context) { LowResBlur.blur(it, widthDp, heightDp, marginDp, sigmaDp, saturation) }
        }
    }.value
}
