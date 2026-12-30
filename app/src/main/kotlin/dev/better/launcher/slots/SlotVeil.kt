package dev.better.launcher.slots

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Spinner
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.shell.ComponentRef
import dev.better.launcher.ui.AppIcon
import kotlinx.coroutines.delay

/** Насколько размытый снимок шире слота: у самого края размытие видно хуже. */
private val BLEED = 40.dp

/** Через сколько ожидание кадра показывается дугой. */
private const val SHOW_SPINNER_AFTER = 1_000L

/**
 * Завеса на то время, пока слот меняет размер: ни растянутого, ни чёрного кадра под ней не видно.
 *
 * @param isWaiting слот уже на месте, а приложение ещё не нарисовалось
 * @param onReveal касание, когда ожидание затянулось и видна дуга
 */
@Composable
fun SlotVeil(app: ComponentRef, picture: Bitmap?, isShown: Boolean, isWaiting: Boolean, onReveal: () -> Unit) {
    val colors = BetterTheme.colors
    // Проявляется только над живой картинкой, когда слот сдвинулся. Если приложение ещё не нарисовалось, под ней чёрное.
    val alpha by animateFloatAsState(
        targetValue = if (isShown) 1f else 0f,
        animationSpec = if (isWaiting) snap() else tween(BetterMotion.STATE),
        label = "veil",
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Размытие готовится заранее и под размер в покое: в движении копия только растягивается.
        var rest by remember { mutableStateOf(DpSize(maxWidth, maxHeight)) }
        if (!isShown) rest = DpSize(maxWidth, maxHeight)
        val sigma = BetterTheme.effects.sheetBlur.value
        val backdrop = blurred(
            picture.takeIf { sigma > 0f },
            (rest.width + BLEED * 2).value,
            (rest.height + BLEED * 2).value,
            marginDp = 0f,
            sigmaDp = sigma,
            saturation = 1.3f,
        )
        if (!isShown && alpha == 0f) return@BoxWithConstraints

        var isLong by remember { mutableStateOf(false) }
        LaunchedEffect(isWaiting) {
            isLong = false
            if (!isWaiting) return@LaunchedEffect
            delay(SHOW_SPINNER_AFTER)
            isLong = true
        }
        val reveal by rememberUpdatedState(onReveal)
        Box(
            Modifier
                .fillMaxSize()
                .alpha(alpha)
                .background(colors.background)
                .drawBehind {
                    if (backdrop == null) return@drawBehind
                    val bleed = BLEED.roundToPx()
                    drawImage(
                        backdrop,
                        dstOffset = IntOffset(-bleed, -bleed),
                        dstSize = IntSize(size.width.toInt() + 2 * bleed, size.height.toInt() + 2 * bleed),
                        filterQuality = FilterQuality.High,
                    )
                }
                .background(if (backdrop == null) colors.solidSheet.brush else colors.sheet.brush)
                .border(1.dp, colors.sheetBorder, RoundedCornerShape(BetterTheme.radii.slot))
                // Касания не уходят приложению, которого не видно.
                .pointerInput(Unit) { detectTapGestures { if (isLong) reveal() } },
            Alignment.Center,
        ) {
            if (isLong) Spinner(size = 136.dp, strokeWidth = 5.dp)
            AppIcon(app, size = 88.dp)
        }
    }
}
