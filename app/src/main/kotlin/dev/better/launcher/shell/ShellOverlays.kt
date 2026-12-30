package dev.better.launcher.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Button
import dev.better.core.design.component.ButtonKind
import dev.better.core.data.media.MediaRepository
import dev.better.core.data.media.MediaState
import dev.better.core.design.component.FloatingBar
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.Text
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.launcher.R
import dev.better.launcher.menu.MenuLayout
import dev.better.launcher.menu.MenuMetrics
import dev.better.launcher.shell.ShellToast.Message
import dev.better.launcher.shell.ShellToast.Radio
import dev.better.launcher.slots.SlotActions
import dev.better.launcher.widgets.track

/**
 * Сообщение встаёт напротив кнопки, которая не сработала.
 *
 * @param besideNetworks раскрыта капсула «Сети»: сообщение стоит за ней, а не на ней
 */
@Composable
fun BoxScope.ToastHost(toast: ShellToast?, layout: MenuLayout, onRight: Boolean, besideNetworks: Boolean) {
    AnimatedContent(
        toast,
        Modifier.fillMaxSize(),
        transitionSpec = { fadeIn(tween(BetterMotion.STATE)) togetherWith fadeOut(tween(BetterMotion.STATE)) },
        contentKey = { it?.id },
        label = "toast",
    ) { shown ->
        if (shown?.isUndo == true) {
            // Действие было в панели, и сообщение о нём внизу панели, а не у меню.
            Box(Modifier.fillMaxSize().padding(bottom = ShellMetrics.MarginBottom + 16.dp), Alignment.BottomCenter) {
                val menu = ShellMetrics.ContentStart - ShellMetrics.Margin
                ToastBar(shown, Modifier.absoluteOffset(x = if (onRight) -menu / 2 else menu / 2))
            }
            return@AnimatedContent
        }
        Box(Modifier.fillMaxSize(), if (onRight) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft) {
            if (shown != null) {
                // Место выбирается один раз: если капсула закроется раньше, сообщение не прыгнет.
                val isBeside = remember(shown.id) { besideNetworks && shown.message is Message.RadioFailed }
                val shift = ShellMetrics.ContentStart + if (isBeside) MenuMetrics.Width + ShellMetrics.Gutter else 0.dp
                ToastBar(
                    shown,
                    Modifier.absoluteOffset(
                        x = if (onRight) -shift else shift,
                        y = toastTop(shown.message, layout, isBeside),
                    ),
                )
            }
        }
    }
}

/** Напротив кнопки Wi-Fi или Bluetooth. Остальные сообщения — на том же месте. */
private fun toastTop(message: Message, layout: MenuLayout, besideNetworks: Boolean): Dp {
    val isBluetooth = message is Message.RadioFailed && message.radio == Radio.BLUETOOTH
    val hasBothButtons = besideNetworks || layout.networks == MenuLayout.Networks.SEPARATE
    val button = if (isBluetooth && hasBothButtons) MenuMetrics.ButtonZoneHeight else 0.dp
    // В раскрытой капсуле кнопки стоят на 4 dp выше, чем в меню.
    val offset = if (besideNetworks) 0.dp else 4.dp
    return ShellMetrics.Margin + layout.networksTopDp.dp + offset + button
}

@Composable
private fun ToastBar(toast: ShellToast, modifier: Modifier) {
    FloatingBar(
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        PaddingValues(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
    ) {
        val tint = if (toast.isUndo) BetterTheme.colors.ink else BetterTheme.colors.warnInk
        Icon(toastIcon(toast.message), size = 28.dp, tint = tint)
        Text(toastText(toast.message), Modifier.padding(start = 4.dp, end = 8.dp), BetterTheme.type.strong)
        Button(
            stringResource(if (toast.isUndo) R.string.action_undo else R.string.action_retry),
            toast.onAction,
            kind = ButtonKind.SECONDARY,
            height = 56.dp,
        )
    }
}

private fun toastIcon(message: Message): BetterIcon = when (message) {
    is Message.RadioFailed -> when (message.radio) {
        Radio.WIFI -> if (message.enabling) BetterIcon.WIFI_OFF else BetterIcon.WIFI
        Radio.BLUETOOTH -> if (message.enabling) BetterIcon.BLUETOOTH_OFF else BetterIcon.BLUETOOTH
    }

    is Message.CommandFailed -> BetterIcon.ALERT
    Message.ShortcutRemoved -> BetterIcon.TRASH
    Message.CarEditsReset -> BetterIcon.RESET
}

@Composable
private fun toastText(message: Message): String = when (message) {
    is Message.RadioFailed -> stringResource(
        when (message.radio) {
            Radio.WIFI -> if (message.enabling) R.string.toast_wifi_on_failed else R.string.toast_wifi_off_failed
            Radio.BLUETOOTH ->
                if (message.enabling) R.string.toast_bluetooth_on_failed else R.string.toast_bluetooth_off_failed
        },
    )

    is Message.CommandFailed -> stringResource(commandFailure(message.command))
    Message.ShortcutRemoved -> stringResource(R.string.toast_shortcut_removed)
    Message.CarEditsReset -> stringResource(R.string.toast_car_edits_reset)
}

/** У каждой команды свой текст: «не сработал», «не сработала» и «не сработали» одним шаблоном не согласовать. */
private fun commandFailure(id: VehicleCommandId): Int = when (id) {
    VehicleCommandId.TRUNK -> R.string.failed_trunk
    VehicleCommandId.WINDOWS -> R.string.failed_windows
    VehicleCommandId.SUNSHADE -> R.string.failed_sunshade
    VehicleCommandId.STEERING_HEAT -> R.string.failed_steering
    VehicleCommandId.DRIVER_SEAT_HEAT, VehicleCommandId.PASSENGER_SEAT_HEAT -> R.string.failed_seat
    VehicleCommandId.RECIRCULATION -> R.string.failed_recirculation
    VehicleCommandId.FRONT_DEFROST -> R.string.failed_front_defrost
    VehicleCommandId.REAR_DEFROST -> R.string.failed_rear_defrost
}

@Composable
fun commandName(id: VehicleCommandId): String = stringResource(
    when (id) {
        VehicleCommandId.TRUNK -> R.string.command_trunk
        VehicleCommandId.WINDOWS -> R.string.command_windows
        VehicleCommandId.SUNSHADE -> R.string.command_sunshade
        VehicleCommandId.STEERING_HEAT -> R.string.command_steering
        VehicleCommandId.DRIVER_SEAT_HEAT, VehicleCommandId.PASSENGER_SEAT_HEAT -> R.string.command_seat
        VehicleCommandId.RECIRCULATION -> R.string.command_recirculation
        VehicleCommandId.FRONT_DEFROST -> R.string.command_front_defrost
        VehicleCommandId.REAR_DEFROST -> R.string.command_rear_defrost
    },
)

/**
 * Второй слот, пока первый раскрыт на всю область. Если в нём плеер или виджет «Музыка», здесь мини-плеер,
 * иначе одна кнопка возврата к двум слотам.
 *
 * @param media плеер этого слота, `null` — плеера в нём нет
 * @param isPageOpen у меню открыта страница: полоса встаёт рядом с ней, а не прячется под неё
 */
@Composable
fun BoxScope.CollapsedSlotBar(
    media: MediaState?,
    actions: SlotActions,
    controls: MediaRepository,
    onRight: Boolean,
    isPageOpen: Boolean,
) {
    // Движется вместе со страницей и с той же скоростью.
    val shift by animateDpAsState(
        if (isPageOpen) ShellMetrics.SheetWidth else 0.dp,
        if (isPageOpen) {
            tween(BetterMotion.PAGE, easing = BetterMotion.EasingIn)
        } else {
            tween(BetterMotion.PAGE_CLOSE, easing = BetterMotion.EasingOut)
        },
        label = "beside page",
    )
    Box(Modifier.fillMaxSize(), if (onRight) AbsoluteAlignment.BottomRight else AbsoluteAlignment.BottomLeft) {
        FloatingBar(Modifier.absoluteOffset(x = if (onRight) -shift else shift).padding(16.dp)) {
            val track = media?.track
            if (track != null) {
                MiniPlayer(track, controls)
                IconButton(BetterIcon.COLLAPSE, stringResource(R.string.slot_restore_two), actions::collapse)
            } else {
                Button(
                    stringResource(R.string.slot_restore_two),
                    actions::collapse,
                    icon = BetterIcon.COLLAPSE,
                    kind = ButtonKind.SECONDARY,
                    height = 56.dp,
                )
            }
        }
    }
}

@Composable
private fun MiniPlayer(media: MediaState.Active, controls: MediaRepository) {
    val shape = RoundedCornerShape(if (BetterTheme.radii.button >= 28.dp) 28.dp else 18.dp)
    val artwork = media.artwork
    if (artwork != null) {
        Image(artwork.asImageBitmap(), null, Modifier.size(56.dp).clip(shape), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.background(BetterTheme.colors.control, shape).size(56.dp), Alignment.Center) {
            Icon(BetterIcon.MUSIC, size = 26.dp)
        }
    }
    Column(Modifier.width(208.dp).padding(horizontal = 4.dp)) {
        media.title?.let { Text(it, style = BetterTheme.type.strong) }
        media.artist?.let { Text(it, style = BetterTheme.type.caption, color = BetterTheme.colors.mute) }
    }
    IconButton(
        if (media.isPlaying) BetterIcon.PAUSE else BetterIcon.PLAY,
        stringResource(if (media.isPlaying) R.string.player_pause else R.string.player_play),
        controls::playPause,
        selected = true,
    )
    IconButton(BetterIcon.NEXT, stringResource(R.string.player_next), controls::next, enabled = media.canSkipNext)
}
