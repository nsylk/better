package dev.better.launcher.widgets

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.better.core.data.media.MediaPlayer
import dev.better.core.data.media.MediaProgress
import dev.better.core.design.component.ButtonKind
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.WarningBadge
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.component.selectedBorder
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.pages.PageHeader
import dev.better.launcher.pages.WideCenter
import dev.better.launcher.slots.SlotMessage
import dev.better.launcher.slots.WideButton
import dev.better.launcher.ui.AppIcon
import dev.better.launcher.ui.AwaitData
import dev.better.launcher.ui.Part
import kotlinx.coroutines.delay

interface MusicActions {
    fun playPause()

    fun next()

    fun previous()

    fun seekTo(positionMs: Long)

    /** Касание источника: переносит музыку, показывает его или запускает. */
    fun select(source: MediaPlayer)

    /** Касание обложки: приложение источника на весь экран. */
    fun openPlayer(source: MediaPlayer)

    fun allowAccess()

    fun setUpWidgets()
}

/**
 * Виджет «Музыка»: источники, обложка, ход и кнопки.
 *
 * @param cover обложка, которая уже показана. Меняется вместе с фоном слота, поэтому приходит снаружи
 * @param canSeek на ходу метки нет и перемотка недоступна
 * @param isVisible поверх виджета ничего не лежит. Пока его не видно, ход не обновляется
 * @param isChoosing поверх трека открыт выбор приложения. От него зависит и фон слота, поэтому хранится снаружи
 */
@Composable
fun ColumnScope.MusicWidget(
    state: MusicState,
    cover: Bitmap?,
    actions: MusicActions,
    isWide: Boolean,
    canSeek: Boolean,
    isVisible: Boolean,
    isChoosing: Boolean,
    onChoosing: (Boolean) -> Unit,
    header: PageHeader,
) {
    // Пролистали или закрыли страницей: вернутся к треку, а не к выбору.
    LaunchedEffect(isVisible) { if (!isVisible) onChoosing(false) }
    val shown = (state as? MusicState.Track)?.choice?.takeIf { isChoosing } ?: state
    header(stringResource(R.string.widget_music)) {
        if (shown is MusicState.Track && shown.hasChoice) {
            Sources(shown) { if (it.packageName == shown.failed) onChoosing(true) else actions.select(it) }
        }
    }
    AwaitData(shown == MusicState.Loading)
    when (shown) {
        MusicState.Loading -> WideCenter { Spinner() }
        is MusicState.Track -> TrackView(shown, cover, actions, isWide, canSeek, isVisible)

        is MusicState.Choose -> Message {
            val back = { onChoosing(false) }
            SourceChoice(shown, actions, back, Modifier.returnsToTrack(shown.current != null, back))
        }

        MusicState.NoAccess -> Message {
            SlotMessage(BetterIcon.KEY, stringResource(R.string.music_no_access)) {
                WideButton(R.string.allow, icon = null, onClick = actions::allowAccess)
            }
        }

        MusicState.NoApps -> Message {
            SlotMessage(BetterIcon.MUSIC, stringResource(R.string.music_no_apps), tint = BetterTheme.colors.ink) {
                WideButton(R.string.music_set_up, BetterIcon.WIDGET, ButtonKind.SECONDARY, onClick = actions::setUpWidgets)
            }
        }
    }
}

@Composable
private fun ColumnScope.TrackView(
    state: MusicState.Track,
    cover: Bitmap?,
    actions: MusicActions,
    isWide: Boolean,
    canSeek: Boolean,
    isVisible: Boolean,
) {
    val progress: @Composable () -> Unit = {
        state.progress?.let { TrackLine(it, canSeek && state.canSeek, isVisible, actions::seekTo) }
    }
    val open: (() -> Unit)? = state.selected?.let { { actions.openPlayer(it) } }
    if (isWide) {
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            Part { Cover(cover, 400.dp, open) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(32.dp)) {
                Part { TrackNames(state, TextAlign.Start, titleLines = 2) }
                Part { progress() }
                Part { PlayerButtons(state, actions) }
            }
        }
    } else {
        Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Part { Cover(cover, 272.dp, open) }
            Part { TrackNames(state, TextAlign.Center, titleLines = 1) }
            Part { progress() }
            Part { PlayerButtons(state, actions) }
        }
    }
}

@Composable
private fun SourceChoice(state: MusicState.Choose, actions: MusicActions, onBack: () -> Unit, modifier: Modifier) {
    val title = if (state.current == null) R.string.music_start else R.string.slot_choose_app
    Box(modifier) {
        SlotMessage(BetterIcon.MUSIC, stringResource(title), tint = BetterTheme.colors.ink, width = 344.dp) {
            state.sources.forEach { SourceRow(it, state, actions, onBack) }
        }
    }
}

/** Выбор поверх трека закрывается сам, если его не трогают, и вместе с виджетом. */
@Composable
private fun Modifier.returnsToTrack(isOverTrack: Boolean, onBack: () -> Unit): Modifier {
    if (!isOverTrack) return this
    val back by rememberUpdatedState(onBack)
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(touches) {
        delay(CHOICE_STAYS_MS)
        back()
    }
    DisposableEffect(Unit) { onDispose { back() } }
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touches++
        }
    }
}

private const val CHOICE_STAYS_MS = 4_000L

@Composable
private fun ColumnScope.Message(content: @Composable () -> Unit) = WideCenter {
    // Вместе с шапкой сообщение стоит по центру слота, а не остатка под шапкой.
    Box(Modifier.padding(bottom = 40.dp)) { content() }
}

@Composable
private fun Sources(state: MusicState.Track, onSelect: (MediaPlayer) -> Unit) {
    val group = stringResource(R.string.music_source)
    val cancel = stringResource(R.string.music_cancel_start)
    val noAnswer = stringResource(R.string.music_no_answer)
    Row(Modifier.semantics { contentDescription = group }, Arrangement.spacedBy(8.dp)) {
        state.sources.forEach { source ->
            val interaction = rememberInteraction()
            val isStarting = source.packageName == state.starting
            val hasFailed = source.packageName == state.failed
            Box(
                Modifier
                    .press(interaction, { onSelect(source) }, label = cancel.takeIf { isStarting }, role = Role.RadioButton)
                    .semantics {
                        contentDescription = source.name
                        selected = source.isSelected
                        if (hasFailed) stateDescription = noAnswer
                    }
                    .pressEffect(interaction, RoundedCornerShape(20.dp))
                    .selectedBorder(source.isSelected, 20.dp)
                    .size(56.dp),
                Alignment.Center,
            ) {
                AppIcon(source.component, size = 40.dp)
                if (isStarting) Spinner(size = 56.dp, strokeWidth = 3.dp)
                if (hasFailed) WarningBadge(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp))
            }
        }
    }
}

@Composable
private fun SourceRow(source: MediaPlayer, state: MusicState.Choose, actions: MusicActions, onBack: () -> Unit) {
    val interaction = rememberInteraction()
    val shape = RoundedCornerShape(20.dp)
    val isStarting = source.packageName == state.starting
    val isCurrent = source.packageName == state.current
    val opensFullscreen = !isStarting && !isCurrent && state.opensFullscreen(source)
    val label = when {
        isStarting -> stringResource(R.string.music_cancel_start)
        opensFullscreen -> stringResource(R.string.slot_open_named_fullscreen, source.name)
        isCurrent -> null
        else -> stringResource(R.string.player_play)
    }
    Row(
        Modifier
            .press(
                interaction,
                {
                    if (opensFullscreen) actions.openPlayer(source) else actions.select(source)
                    if (isCurrent) onBack()
                },
                label = label,
            )
            .pressEffect(interaction, shape)
            .background(BetterTheme.colors.card, shape)
            .fillMaxWidth()
            .height(80.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        AppIcon(source.component, size = 52.dp)
        Column(Modifier.weight(1f)) {
            Text(source.name, style = BetterTheme.type.strong)
            val caption = BetterTheme.type.caption
            if (source.packageName == state.failed && !isStarting) {
                Text(stringResource(R.string.music_no_answer), style = caption, color = BetterTheme.colors.warnInk)
            } else if (isCurrent && state.isCurrentPlaying) {
                Text(stringResource(R.string.music_playing), style = caption, color = BetterTheme.colors.mute)
            }
        }
        // Дуга шире значка, а место под неё то же: имя при запуске не сдвигается.
        Box(Modifier.size(26.dp), Alignment.Center) {
            when {
                isStarting -> Box(Modifier.requiredSize(40.dp), Alignment.Center) {
                    Spinner(size = 40.dp, strokeWidth = 3.dp)
                    Icon(BetterIcon.CLOSE, size = 20.dp)
                }

                isCurrent -> Icon(BetterIcon.CHEVRON_RIGHT, size = 26.dp)
                opensFullscreen -> Icon(BetterIcon.EXPAND, size = 26.dp)
                else -> Icon(BetterIcon.PLAY, size = 26.dp)
            }
        }
    }
}

@Composable
private fun Cover(cover: Bitmap?, size: Dp, onClick: (() -> Unit)?) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.card)
    val interaction = rememberInteraction()
    val label = stringResource(R.string.music_cover)
    Box(
        Modifier
            .press(interaction, { onClick?.invoke() }, enabled = onClick != null)
            .semantics { contentDescription = label }
            .pressEffect(interaction, shape)
            .size(size),
    ) {
        Crossfade(cover, animationSpec = tween(COVER_FADE_MS), label = "cover") { shown ->
            if (shown == null) {
                Box(Modifier.background(colors.control, shape).fillMaxSize(), Alignment.Center) {
                    Icon(BetterIcon.MUSIC, size = 96.dp, tint = colors.mute)
                }
            } else {
                val shadow = if (colors.isLight) LIGHT_SHADOW else DARK_SHADOW
                val isLight = colors.isLight
                Image(
                    remember(shown) { shown.asImageBitmap() },
                    contentDescription = null,
                    Modifier
                        .softShadow(shape, if (isLight) 32.dp else 40.dp, shadow, if (isLight) 14.dp else 16.dp)
                        .clip(shape)
                        .fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

private val LIGHT_SHADOW = Color(0xFF14161A).copy(alpha = 0.22f)
private val DARK_SHADOW = Color.Black.copy(alpha = 0.35f)

@Composable
private fun TrackNames(state: MusicState.Track, align: TextAlign, titleLines: Int) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        state.title?.let { Text(it, style = BetterTheme.type.title, align = align, maxLines = titleLines) }
        state.artist?.let { Text(it, color = BetterTheme.colors.mute, align = align) }
    }
}

@Composable
private fun PlayerButtons(state: MusicState.Track, actions: MusicActions) {
    Row(
        Modifier.fillMaxWidth(),
        Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        IconButton(
            BetterIcon.PREV,
            stringResource(R.string.player_previous),
            actions::previous,
            size = 64.dp,
            iconSize = 32.dp,
            enabled = state.canPrevious,
        )
        PlayButton(state.isPlaying, state.isBuffering, actions::playPause)
        IconButton(
            BetterIcon.NEXT,
            stringResource(R.string.player_next),
            actions::next,
            size = 64.dp,
            iconSize = 32.dp,
            enabled = state.canNext,
        )
    }
}

@Composable
private fun PlayButton(isPlaying: Boolean, isBuffering: Boolean, onClick: () -> Unit) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(if (BetterTheme.radii.button >= 28.dp) 44.dp else 30.dp)
    val interaction = rememberInteraction()
    val label = stringResource(if (isPlaying) R.string.player_pause else R.string.player_play)
    val glow = if (colors.isLight) 0f else (0.4f * BetterTheme.effects.glow).coerceAtMost(1f)
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .softShadow(shape, 26.dp, colors.primary.copy(alpha = glow))
                .press(interaction, onClick)
                .semantics { contentDescription = label }
                .pressEffect(interaction, shape)
                .background(colors.primary, shape)
                .size(88.dp),
            Alignment.Center,
        ) {
            Icon(if (isPlaying) BetterIcon.PAUSE else BetterIcon.PLAY, size = 40.dp, tint = colors.onPrimary)
        }
        // Сеть отстала: дуга вокруг кнопки, сама кнопка нажимается. Соседние кнопки не сдвигаются.
        if (isBuffering) Box(Modifier.size(88.dp), Alignment.Center) { Spinner(Modifier.requiredSize(104.dp), size = 104.dp) }
    }
}

/**
 * Полоса хода с временем. Перемотка идёт за пальцем, а плеер получает её один раз, когда палец отпущен.
 * Касание полосы карусели не достаётся.
 */
@Composable
private fun TrackLine(progress: MediaProgress, canSeek: Boolean, isVisible: Boolean, onSeek: (Long) -> Unit) {
    val duration = progress.durationMs ?: return
    val colors = BetterTheme.colors
    val position = currentPosition(progress, isVisible)
    var dragged by remember { mutableStateOf<Long?>(null) }
    // Плеер ответил на перемотку или сменил трек: дальше показывается его место.
    LaunchedEffect(progress) { dragged = null }
    val shown = (dragged ?: position).coerceIn(0, duration)
    val share = if (duration > 0) shown.toFloat() / duration else 0f
    val label = stringResource(R.string.music_progress)
    val value = stringResource(R.string.music_position, trackTime(shown), trackTime(duration))
    val seek by rememberUpdatedState(onSeek)
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(8.dp), Alignment.Center) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val radius = CornerRadius(size.height / 2)
                    drawRoundRect(colors.control, cornerRadius = radius)
                    drawRoundRect(colors.selected, size = Size(size.width * share, size.height), cornerRadius = radius)
                    if (canSeek) {
                        // В начале и в конце трека метка остаётся внутри полосы.
                        val knob = 10.dp.toPx()
                        val x = (size.width * share).coerceIn(knob, size.width - knob)
                        drawCircle(colors.ink, knob, Offset(x, size.height / 2))
                    }
                },
            )
            Box(
                Modifier
                    .requiredHeight(56.dp)
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = label
                        stateDescription = value
                        progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f)
                        if (canSeek) {
                            setProgress { target ->
                                seek((target.coerceIn(0f, 1f) * duration).toLong())
                                true
                            }
                        } else {
                            disabled()
                        }
                    }
                    .then(if (canSeek) Modifier.keepsSwipe().seekTouches(duration, { dragged = it }) { seek(it) } else Modifier),
            )
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(trackTime(shown), style = BetterTheme.type.caption, color = colors.mute)
            Text(trackTime(duration), style = BetterTheme.type.caption, color = colors.mute)
        }
    }
}

private fun Modifier.seekTouches(
    durationMs: Long,
    onMove: (Long?) -> Unit,
    onSeek: (Long) -> Unit,
): Modifier = pointerInput(durationMs) {
    fun at(x: Float) = ((x / size.width).coerceIn(0f, 1f) * durationMs).toLong()
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        var target = at(down.position.x)
        onMove(target)
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
            if (change == null) {
                onMove(null)
                break
            }
            change.consume()
            target = at(change.position.x)
            onMove(target)
            if (!change.pressed) {
                onSeek(target)
                break
            }
        }
    }
}

/** Место в треке, раз в секунду. На паузе, под панелью и пока лаунчер не на экране, не обновляется. */
@Composable
private fun currentPosition(progress: MediaProgress, isVisible: Boolean): Long {
    fun now() = progress.positionAt(SystemClock.elapsedRealtime())
    var position by remember(progress) { mutableLongStateOf(now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(progress, isVisible, lifecycle) {
        if (!isVisible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                position = now()
                val before = position
                // Время меняется на экране ровно тогда, когда у трека начинается новая секунда.
                delay(SECOND_MS - before % SECOND_MS)
                if (now() == before) break
            }
        }
    }
    return position
}

private const val SECOND_MS = 1_000L

/** Обложка, фон и ореол сменяются вместе. */
const val COVER_FADE_MS = BetterMotion.PANEL

/**
 * Обложка для показа. Новая появляется сразу, а прежняя на чужом треке держится недолго:
 * крупная картинка приходит чуть позже названия, и без задержки между ними мелькала бы плитка.
 */
@Composable
fun rememberShownCover(artwork: Bitmap?): Bitmap? {
    var shown by remember { mutableStateOf(artwork) }
    LaunchedEffect(artwork) {
        if (artwork == null) delay(COVER_WAIT_MS)
        shown = artwork
    }
    return shown
}

private const val COVER_WAIT_MS = 300L
