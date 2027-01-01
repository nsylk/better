package dev.better.launcher.slots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.Button
import dev.better.core.design.component.ButtonKind
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import dev.better.launcher.R
import dev.better.launcher.shell.ChannelWait
import dev.better.launcher.ui.AppIcon
import dev.better.launcher.ui.LocalAppCatalog
import dev.better.launcher.ui.Part

/** Содержимое слота, в котором нет работающего окна. Раздел 5.8 UI-спеки. */
@Composable
fun SlotStateContent(slot: SlotId, state: SlotState, isMain: Boolean, actions: SlotActions, channelWait: ChannelWait = ChannelWait.NONE) {
    when (state) {
        SlotState.Empty -> EmptySlot(slot, actions)
        is SlotState.Starting -> StartingSlot(state.app)
        is SlotState.Restoring -> StartingSlot(state.app)
        is SlotState.Lost -> LostSlot(slot, state, isMain, actions, channelWait)
        is SlotState.Fallback -> AppMessage(
            state.app,
            subtitle = stringResource(
                if (state.mode == OpenMode.FULLSCREEN) R.string.slot_opened_fullscreen else R.string.slot_opened_split,
            ),
        ) {
            WideButton(R.string.slot_return_to_window, BetterIcon.WINDOW) { actions.retry(slot) }
            OtherAppButton(slot, actions)
        }

        // Виджеты рисует слот, а не его состояние.
        is SlotState.Running, SlotState.Widgets -> Unit
    }
}

@Composable
private fun EmptySlot(slot: SlotId, actions: SlotActions) {
    val suggestions = LocalSlotSuggestions.current
    Column(
        Modifier.widthIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.slot_choose_app), style = BetterTheme.type.title)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            suggestions.forEach { app -> Part { SuggestedApp(app) { actions.assign(slot, app) } } }
            Part { WideButton(R.string.slot_all_apps, BetterIcon.APPS, ButtonKind.SECONDARY) { actions.chooseApp(slot) } }
        }
    }
}

@Composable
private fun SuggestedApp(app: ComponentRef, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = rememberInteraction()
    Row(
        Modifier
            .press(interaction, onClick)
            .pressEffect(interaction, shape)
            .background(BetterTheme.colors.card, shape)
            .fillMaxWidth()
            .height(80.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app, size = 52.dp)
        Text(LocalAppCatalog.current.label(app), style = BetterTheme.type.strong)
    }
}

@Composable
private fun StartingSlot(app: ComponentRef) {
    Column(
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Spinner(size = 136.dp, strokeWidth = 5.dp)
            AppIcon(app, size = 88.dp)
        }
        Text(LocalAppCatalog.current.label(app), style = BetterTheme.type.title)
    }
}

@Composable
private fun LostSlot(slot: SlotId, state: SlotState.Lost, isMain: Boolean, actions: SlotActions, channelWait: ChannelWait) {
    val name = LocalAppCatalog.current.label(state.app)
    when (state.reason) {
        // Причина одна на оба слота, поэтому говорит о ней один, а второй остаётся рабочим.
        SlotFailure.SHELL_UNAVAILABLE, SlotFailure.SHELL_NEEDS_AUTHORIZATION -> if (!isMain) {
            AppMessage(state.app) {
                WideButton(R.string.slot_expand, BetterIcon.EXPAND, ButtonKind.SECONDARY) { actions.openInSystem(slot) }
            }
        } else if (state.reason == SlotFailure.SHELL_NEEDS_AUTHORIZATION || channelWait == ChannelWait.FOR_ANSWER) {
            SlotMessage(BetterIcon.KEY, stringResource(R.string.slot_needs_authorization), width = ACCESS_WIDTH) {
                WideButton(R.string.slot_show_request, BetterIcon.RESTART, onClick = actions::reconnect)
            }
        } else if (channelWait != ChannelWait.NONE) {
            // Кнопки во всех видах на одних местах: вид меняется сам, и палец не должен промахнуться.
            val picture: @Composable () -> Unit = {
                if (channelWait == ChannelWait.FOR_TAP) AppIcon(state.app, size = 96.dp) else ConnectingIcon(state.app)
            }
            SlotMessage(name, width = ACCESS_WIDTH, picture) {
                WideButton(R.string.action_connect, BetterIcon.RESTART, onClick = actions::connect)
                WideButton(R.string.slot_expand, BetterIcon.EXPAND, ButtonKind.SECONDARY) { actions.openInSystem(slot) }
            }
        } else {
            SlotMessage(BetterIcon.UNPLUGGED, stringResource(R.string.slot_no_access), width = ACCESS_WIDTH) {
                WideButton(R.string.action_connect, BetterIcon.RESTART, onClick = actions::connect)
                OpenFullscreenButton(name) { actions.openInSystem(slot) }
            }
        }

        SlotFailure.NOT_STARTED -> AppMessage(state.app) {
            WideButton(R.string.slot_run, BetterIcon.PLAY) { actions.retry(slot) }
            OtherAppButton(slot, actions)
        }

        SlotFailure.APP_NOT_INSTALLED -> SlotMessage(
            BetterIcon.APP_CRASH,
            stringResource(R.string.slot_not_installed),
        ) {
            WideButton(R.string.slot_other_app, BetterIcon.APPS) { actions.chooseApp(slot) }
        }

        SlotFailure.LAUNCH_FAILED -> SlotMessage(
            BetterIcon.WINDOW,
            stringResource(R.string.slot_no_window, name),
            width = 360.dp,
        ) {
            WideButton(R.string.slot_open_split, BetterIcon.SPLIT) { actions.openSplit(slot) }
            WideButton(R.string.slot_expand, BetterIcon.EXPAND, ButtonKind.SECONDARY) { actions.openInSystem(slot) }
            OtherAppButton(slot, actions)
        }

        SlotFailure.DISPLAY_FAILED -> SlotMessage(BetterIcon.WINDOW, stringResource(R.string.slot_window_failed)) {
            WideButton(R.string.action_retry, BetterIcon.RESTART) { actions.retry(slot) }
            WideButton(R.string.slot_expand, BetterIcon.EXPAND, ButtonKind.SECONDARY) { actions.openInSystem(slot) }
        }

        SlotFailure.TASK_GONE -> SlotMessage(BetterIcon.APP_CRASH, stringResource(R.string.slot_closed, name)) {
            WideButton(R.string.slot_run_again, BetterIcon.RESTART) { actions.restart(slot) }
            OtherAppButton(slot, actions)
        }
    }
}

/** Состояние, которое не ошибка: иконка и имя приложения вместо предупреждения. */
@Composable
private fun AppMessage(app: ComponentRef, subtitle: String? = null, buttons: @Composable ColumnScope.() -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app, size = 96.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(LocalAppCatalog.current.label(app), style = BetterTheme.type.title)
            subtitle?.let { Text(it, color = BetterTheme.colors.mute) }
        }
        Column(Modifier.widthIn(max = 320.dp), Arrangement.spacedBy(12.dp), content = buttons)
    }
}

@Composable
private fun OtherAppButton(slot: SlotId, actions: SlotActions) =
    WideButton(R.string.slot_other_app, BetterIcon.APPS, ButtonKind.SECONDARY) { actions.chooseApp(slot) }

@Composable
internal fun WideButton(
    text: Int,
    icon: BetterIcon?,
    kind: ButtonKind = ButtonKind.PRIMARY,
    pending: Boolean = false,
    onClick: () -> Unit,
) = Button(stringResource(text), onClick, Modifier.fillMaxWidth(), icon, kind, pending = pending, sidePadding = SIDE_PADDING)

private val SIDE_PADDING = 12.dp

/** Длинное имя не обрезается, а в малом слоте его нет совсем: вместо него остаётся «На весь экран». */
@Composable
private fun OpenFullscreenButton(name: String, onClick: () -> Unit) = BoxWithConstraints {
    val named = stringResource(R.string.slot_open_named_fullscreen, name)
    val measured = rememberTextMeasurer().measure(named, BetterTheme.type.action, softWrap = false).size.width
    val available = with(LocalDensity.current) { (maxWidth - SIDE_PADDING * 2 - ICON_AND_GAP).toPx() }
    Button(
        if (maxWidth >= ACCESS_WIDTH && measured <= available) named else stringResource(R.string.slot_expand),
        onClick,
        Modifier.fillMaxWidth(),
        BetterIcon.EXPAND,
        ButtonKind.SECONDARY,
        sidePadding = SIDE_PADDING,
    )
}

private val ICON_AND_GAP = 34.dp

/** Кнопки сообщения о доступе. В малом слоте они уже: сколько есть места. */
private val ACCESS_WIDTH = 380.dp

/** Иконка в круге, одна фраза и кнопки. Так же говорят и широкие виджеты. */
@Composable
internal fun SlotMessage(
    icon: BetterIcon,
    title: String,
    tint: Color = BetterTheme.colors.warnInk,
    width: Dp = 320.dp,
    buttons: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val radius = if (BetterTheme.radii.button >= 28.dp) 48.dp else 32.dp
    SlotMessage(
        title,
        width,
        picture = {
            Box(
                Modifier.background(BetterTheme.colors.control, RoundedCornerShape(radius)).fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, size = 48.dp, tint = tint) }
        },
        buttons,
    )
}

/** Приложение в дуге, как при запуске, но размером с обычную иконку сообщения. */
@Composable
private fun ConnectingIcon(app: ComponentRef) {
    Spinner(size = 96.dp, strokeWidth = 5.dp)
    AppIcon(app, size = 64.dp)
}

/** @param picture место 96 × 96 */
@Composable
private fun SlotMessage(
    title: String,
    width: Dp,
    picture: @Composable () -> Unit,
    buttons: (@Composable ColumnScope.() -> Unit)?,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) { picture() }
        Text(
            title,
            Modifier.widthIn(max = 420.dp),
            style = BetterTheme.type.title,
            align = TextAlign.Center,
            maxLines = 2,
        )
        buttons?.let { Column(Modifier.widthIn(max = width), Arrangement.spacedBy(12.dp), content = it) }
    }
}
