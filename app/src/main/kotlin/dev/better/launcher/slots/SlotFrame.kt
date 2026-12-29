package dev.better.launcher.slots

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.effect.LowResBlur
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.ui.AppIcon
import dev.better.launcher.ui.LocalAppCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt

/**
 * Рамка слота: ореол, скругление, живая картинка или состояние, ручка сверху.
 *
 * @param isWide большой слот показывает подробное сообщение, малый — короткое
 * @param surface живая картинка. Лежит под состоянием, чтобы дисплей был готов до запуска
 */
@Composable
fun SlotFrame(
    slot: SlotId,
    state: SlotState,
    isWide: Boolean,
    picture: Bitmap?,
    actions: SlotActions,
    modifier: Modifier = Modifier,
    /** Под открытой панелью ореол выглядывал бы из-за её краёв. */
    showHalo: Boolean = true,
    surface: @Composable () -> Unit,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.slot)
    val running = state as? SlotState.Running
    val preview = running?.takeIf { it.display == null }?.let { LocalSlotPreviews.current.of(it.app) }
    Box(modifier) {
        if (showHalo && BetterTheme.effects.slotHalo && running != null) {
            val frame = preview ?: picture
            if (frame != null) SlotHalo(frame, Modifier.matchParentSize())
        }
        Box(Modifier.fillMaxSize().clip(shape)) {
            val needsSurface = when (state) {
                is SlotState.Starting, is SlotState.Restoring -> true
                is SlotState.Running -> state.display != null
                SlotState.Empty, is SlotState.Lost, is SlotState.Fallback -> false
            }
            if (needsSurface) surface()
            when {
                running == null -> Box(
                    Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .background(colors.sheet.brush)
                        .border(1.dp, colors.sheetBorder, shape)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) { SlotStateContent(slot, state, isWide, actions) }

                running.display == null -> MockPicture(running.app, preview)
            }
        }
        // Без доступа к окнам контролы ничего не меняют: слот сам предлагает подключение.
        if (state != SlotState.Empty && !state.isShellProblem) {
            Handle(onPicture = running != null, Modifier.align(Alignment.TopCenter)) { actions.showControls(slot) }
        }
    }
}

private val SlotState.isShellProblem: Boolean
    get() = this is SlotState.Lost &&
        (reason == SlotFailure.SHELL_UNAVAILABLE || reason == SlotFailure.SHELL_NEEDS_AUTHORIZATION)

/** Зона 120 × 56 dp: 16 dp поля экрана над слотом и 40 dp внутри. */
@Composable
private fun Handle(onPicture: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.slot_controls)
    val mute = BetterTheme.colors.mute
    Box(
        modifier
            .offset(y = (-16).dp)
            .size(120.dp, 56.dp)
            .press(rememberInteraction(), onClick)
            .semantics { contentDescription = label }
            .padding(top = if (onPicture) 23.dp else 24.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val shape = RoundedCornerShape(3.dp)
        Box(
            if (onPicture) {
                // Тёмный контур держит ручку видимой на светлом окне.
                Modifier
                    .border(1.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                    .padding(1.dp)
                    .size(56.dp, 6.dp)
                    .background(Color.White.copy(alpha = 0.86f), shape)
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
        Modifier.fillMaxSize().background(colors.background).background(colors.sheet.brush),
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

/** Размытая копия кадра, которая выглядывает из-под слота. Новый кадр плавно сменяет прежний. */
@Composable
private fun SlotHalo(frame: Bitmap, modifier: Modifier) {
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
            progress.animateTo(1f, tween(HALO_CROSSFADE_MS))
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
