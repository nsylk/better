package dev.better.launcher.pages

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.design.component.Sheet
import dev.better.core.design.component.SheetHeader
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.shell.ShellMetrics
import dev.better.launcher.shell.ShellModel
import dev.better.launcher.shell.SidePage
import dev.better.launcher.slots.blurred
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.Content
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.rememberAssembly

/** Насколько размытый снимок шире листа: у самого края размытие видно хуже. */
private const val BACKDROP_BLEED = 40f

/**
 * Боковая страница на месте малого слота.
 *
 * @param under кадр слота, который страница закрывает
 * @param fromRight меню справа: страница выезжает справа
 */
@Composable
fun SidePageHost(
    model: ShellModel,
    page: SidePage?,
    settings: LauncherSettings,
    under: Bitmap?,
    heightDp: Float,
    x: Dp,
    fromRight: Boolean,
) {
    // Пока лист закрывается, он показывает последнюю страницу.
    var last by remember { mutableStateOf(page ?: SidePage.CHARGE) }
    if (page != null) last = page
    val close = { model.navigate { closeSheet() } }
    val shift = with(LocalDensity.current) { 24.dp.roundToPx() } * if (fromRight) 1 else -1

    AnimatedVisibility(
        page != null,
        Modifier.absoluteOffset(x = x).width(ShellMetrics.SheetWidth).fillMaxHeight(),
        enter = fadeIn(tween(BetterMotion.PAGE, easing = BetterMotion.EasingIn)) +
            slideInHorizontally(tween(BetterMotion.PAGE, easing = BetterMotion.EasingIn)) { shift },
        exit = fadeOut(tween(BetterMotion.PAGE_CLOSE, easing = BetterMotion.EasingOut)) +
            slideOutHorizontally(tween(BetterMotion.PAGE_CLOSE, easing = BetterMotion.EasingOut)) { shift },
    ) {
        val sigma = BetterTheme.effects.sheetBlur.value
        val backdrop = blurred(
            under.takeIf { sigma > 0f },
            ShellMetrics.SheetWidth.value + 2 * BACKDROP_BLEED,
            heightDp + 2 * BACKDROP_BLEED,
            marginDp = 0f,
            sigmaDp = sigma,
            saturation = 1.3f,
        )
        Sheet(
            title = stringResource(pageTitle(last, model)),
            modifier = Modifier.sheetTouches(model).swipeToClose(fromRight, close),
            backdrop = backdrop,
            backdropBleed = BACKDROP_BLEED.dp,
            hasShadow = false,
        ) {
            val closeLabel = stringResource(R.string.action_close)
            val assembly = rememberAssembly(inPieces = true) { BuildStep.NOW }
            Column(Modifier.fillMaxSize().then(assembly.modifier), Arrangement.spacedBy(pageGap(last, model))) {
                assembly.Content {
                    Part(hasParts = true) {
                        PageContent(last, model, settings) { title, actions ->
                            Part { SheetHeader(title, closeLabel, close, actions = actions) }
                        }
                    }
                }
            }
        }
    }
}

/** Касание листа отодвигает его автоматическое закрытие во время движения. */
fun Modifier.sheetTouches(model: ShellModel): Modifier = pointerInput(model) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            model.onSheetTouched()
        }
    }
}

private fun Modifier.swipeToClose(toRight: Boolean, onClose: () -> Unit): Modifier = pointerInput(toRight) {
    var travelled = 0f
    detectHorizontalDragGestures(
        onDragStart = { travelled = 0f },
        onDragEnd = { if ((if (toRight) travelled else -travelled) > SWIPE.toPx()) onClose() },
    ) { change, amount ->
        change.consume()
        travelled += amount
    }
}

private val SWIPE = 72.dp
