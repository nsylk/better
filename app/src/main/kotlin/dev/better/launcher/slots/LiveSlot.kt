package dev.better.launcher.slots

import android.view.SurfaceHolder
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotSurfaceView
import dev.better.core.pip.appOrNull
import kotlinx.coroutines.delay

/**
 * Живая картинка слота. Пока слот движется, поверхность сохраняет прежний размер под завесой,
 * а новый дисплей получает один раз, в конце: каждая смена размера заставляет приложение перерисоваться.
 */
@Composable
fun LiveSlot(
    controller: SlotController,
    slot: SlotId,
    state: SlotState,
    settled: Boolean,
    pictures: SlotPictures,
    modifier: Modifier,
) {
    val app by rememberUpdatedState(state.appOrNull?.packageName.orEmpty())
    val isRunning = state is SlotState.Running
    val current by rememberUpdatedState(state)
    val isDrawn = remember { snapshotFlow { (current as? SlotState.Running)?.isDrawn } }
    val holder = remember { arrayOfNulls<SlotSurfaceView>(1) }
    // Растёт с каждой новой поверхностью и каждым её размером.
    var generation by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier) {
        val place = DpSize(maxWidth, maxHeight)
        var surface by remember { mutableStateOf(place) }
        LaunchedEffect(slot, settled, place, generation, isRunning) {
            val view = holder[0]
            if (!settled || view == null) return@LaunchedEffect
            if (surface != place) {
                pictures.keepLast(slot, view)
                surface = place
                // Дальше эффект начнётся заново, когда поверхность получит этот размер.
                delay(SURFACE_CHANGE_MS)
            }
            if (isRunning) {
                pictures.awaitRedraw(slot, app, view, isDrawn)
            } else {
                // Приложение запускается, а в поверхности ещё прежнее: его кадр за новый не считается.
                pictures.expectRedraw(slot)
                pictures.keepLast(slot, view)
            }
        }
        AndroidView(
            factory = { context ->
                SlotSurfaceView(context).also { view ->
                    holder[0] = view
                    view.holder.addCallback(
                        SurfaceWatch(
                            onChanged = { generation++ },
                            // Лаунчер ушёл с экрана. Завеса ждёт уже сейчас, чтобы при возврате не мелькнуло пустое окно.
                            onDestroyed = { pictures.expectRedraw(slot) },
                        ),
                    )
                }
            },
            modifier = Modifier.wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true).size(surface),
            update = { it.bind(controller, slot) },
            onRelease = { holder[0] = null },
        )
    }
    val needsPicture = BetterTheme.effects.slotHalo || BetterTheme.effects.sheetBlur > 0.dp
    LaunchedEffect(slot, needsPicture) {
        while (needsPicture) {
            delay(PICTURE_REFRESH_MS)
            holder[0]?.takeIf { !pictures.isRedrawing(slot) }?.let { pictures.capture(slot, app, it) }
        }
    }
}

private const val PICTURE_REFRESH_MS = 10_000L
private const val SURFACE_CHANGE_MS = 1_000L

private class SurfaceWatch(private val onChanged: () -> Unit, private val onDestroyed: () -> Unit) :
    SurfaceHolder.Callback {
    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = onChanged()
    override fun surfaceDestroyed(holder: SurfaceHolder) = onDestroyed()
}
