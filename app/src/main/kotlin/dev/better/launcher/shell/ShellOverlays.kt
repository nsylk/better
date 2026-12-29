package dev.better.launcher.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Button
import dev.better.core.design.component.ButtonKind
import dev.better.core.design.component.FloatingBar
import dev.better.core.design.component.Text
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotsConfig
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.launcher.R
import dev.better.launcher.menu.MenuLayout
import dev.better.launcher.shell.ShellToast.Message
import dev.better.launcher.shell.ShellToast.Radio
import dev.better.launcher.slots.SlotActions
import dev.better.launcher.ui.AppIcon
import dev.better.launcher.ui.LocalAppCatalog

/** Сообщение встаёт напротив кнопки, которая не сработала. */
@Composable
fun BoxScope.ToastHost(toast: ShellToast?, layout: MenuLayout, onRight: Boolean) {
    AnimatedContent(
        toast,
        Modifier.fillMaxSize(),
        transitionSpec = { fadeIn(tween(BetterMotion.STATE)) togetherWith fadeOut(tween(BetterMotion.STATE)) },
        contentKey = { it?.id },
        label = "toast",
    ) { shown ->
        Box(Modifier.fillMaxSize(), if (onRight) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft) {
            if (shown != null) {
                val shift = ShellMetrics.ContentStart
                ToastBar(
                    shown,
                    Modifier.absoluteOffset(x = if (onRight) -shift else shift, y = toastTop(shown.message, layout)),
                )
            }
        }
    }
}

/** Сообщение стоит напротив кнопки Wi-Fi или Bluetooth. Остальные сообщения — на том же месте. */
private fun toastTop(message: Message, layout: MenuLayout): Dp {
    val index = if (message is Message.RadioFailed && message.radio == Radio.BLUETOOTH &&
        layout.networks == MenuLayout.Networks.SEPARATE
    ) {
        1
    } else {
        0
    }
    return NetworksTop + 4.dp + 60.dp * index
}

@Composable
private fun ToastBar(toast: ShellToast, modifier: Modifier) {
    FloatingBar(
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        PaddingValues(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
    ) {
        Icon(toastIcon(toast.message), size = 28.dp, tint = BetterTheme.colors.warnInk)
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
    Message.ShortcutRemoved, Message.StationRemoved -> BetterIcon.TRASH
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

    is Message.CommandFailed -> stringResource(R.string.toast_command_failed, commandName(message.command))
    Message.ShortcutRemoved -> stringResource(R.string.toast_shortcut_removed)
    Message.StationRemoved -> stringResource(R.string.toast_station_removed)
}

@Composable
fun commandName(id: VehicleCommandId): String = id.name

/** Второй слот, пока первый раскрыт на всю область: приложение и возврат к двум слотам. */
@Composable
fun BoxScope.CollapsedSlotBar(slot: SlotId, config: SlotsConfig, actions: SlotActions, onRight: Boolean) {
    val app = config[slot].app
    Box(Modifier.fillMaxSize(), if (onRight) AbsoluteAlignment.BottomRight else AbsoluteAlignment.BottomLeft) {
        if (app != null && LocalAppCatalog.current.isPlayer(app)) {
            FloatingBar(Modifier.padding(16.dp)) {
                AppIcon(app, size = 56.dp)
                Text(
                    LocalAppCatalog.current.label(app),
                    Modifier.padding(horizontal = 4.dp),
                    BetterTheme.type.strong,
                )
                Button(
                    stringResource(R.string.slot_restore_two),
                    actions::collapse,
                    icon = BetterIcon.COLLAPSE,
                    kind = ButtonKind.SECONDARY,
                    height = 56.dp,
                )
            }
        } else {
            FloatingBar(Modifier.padding(16.dp)) {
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
