package dev.better.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.channels.Channel

/** Порядок появления экрана при запуске, раздел 5.12 UI-спеки. Каркас рисуется сразу и в очередь не встаёт. */
enum class BuildStep {
    /** Владелец смотрит на это место и ждёт: мастер, виджет под пальцем, открытая страница. */
    NOW,

    /** Вместе с меню создаются поверхности слотов: без них приложения не запускаются. */
    MENU,
    LARGE_SLOT,
    SMALL_SLOT,

    /** Рабочий стол стоит целиком: можно открывать страницы, панели и контролы поверх него. */
    SHEETS,
    REST,
}

/**
 * Очередь сборки экрана. Собрать всё одним куском на медленном запуске дольше, чем система ждёт ответа, и она
 * считает лаунчер зависшим. Поэтому каждый шаг собирается отдельным кадром, а между кадрами система получает ответ.
 *
 * Мельче видимое почти не делится: кадр стоит и сам по себе, и полный экран пришёл бы заметно позже. Исключение — слот
 * с виджетами: одним кадром он собирается дольше, чем система ждёт ответа. Лист, каркас страницы и две половины
 * содержимого идут отдельными кадрами, а показывается виджет целиком. Открытая страница и невидимое собираются
 * порциями кусков, размер следует из того, сколько занял прошлый кадр: на быстрой машине это два-три кадра.
 */
@Stable
class BuildQueue(private val nanoTime: () -> Long = System::nanoTime) {
    private val waiting = mutableListOf<Turn>()
    private val arrived = Channel<Unit>(Channel.CONFLATED)

    /** Первая половина видимого виджета собрана. */
    private var isHalfway = false

    /** Сколько видимых мест ждут данных. */
    internal var awaited = 0
        set(value) {
            field = value
            arrived.trySend(Unit)
        }

    internal fun add(turn: Turn) {
        waiting += turn
        arrived.trySend(Unit)
    }

    internal fun remove(turn: Turn) {
        waiting -= turn
    }

    /** @param onBuilt всё, что видно, собрано вместе с данными. Остались свечение и соседние виджеты */
    suspend fun run(onBuilt: () -> Unit) {
        var portion = 1
        var isBuilt = false
        while (true) {
            if (!isBuilt && awaited == 0 && waiting.none { it.step() < BuildStep.SHEETS }) {
                isBuilt = true
                onBuilt()
            }
            if (waiting.isEmpty()) {
                portion = 1
                arrived.receive()
                continue
            }
            val taken = take(portion)
            // Очередь двигается в самом кадре: сборка и показ попадают в него вместе, наполовину готового не видно.
            val startedAt = withFrameNanos {
                taken.forEach { it.isCome = true }
                nanoTime()
            }
            // Продолжение запускается, когда кадр уже собран, измерен и нарисован.
            val perPart = (nanoTime() - startedAt) / taken.size
            portion = (FRAME_BUDGET_NS / perPart.coerceAtLeast(1)).coerceIn(1, 2L * portion).toInt()
        }
    }

    /** Что собрать следующим кадром на ближайшем шаге. Показ собранного идёт после всех кусков. */
    private fun take(portion: Int): List<Turn> {
        val step = waiting.minOf { it.step() }
        val same = waiting.filter { it.step() == step }
        val parts = same.filter { !it.isReveal }
        val taken = when (step) {
            BuildStep.MENU, BuildStep.SHEETS -> same
            BuildStep.LARGE_SLOT, BuildStep.SMALL_SLOT -> takeVisible(parts, same)
            BuildStep.NOW, BuildStep.REST -> parts.take(portion)
        }.ifEmpty { same }
        waiting -= taken.toSet()
        return taken
    }

    /** Каркас страницы — отдельно, её куски — двумя половинами. Вместе со второй виджет показывается. */
    private fun takeVisible(parts: List<Turn>, all: List<Turn>): List<Turn> {
        if (parts.any { it.hasParts }) return parts.take(1)
        isHalfway = !isHalfway && parts.size > 1
        return if (isHalfway) parts.take((parts.size + 1) / 2) else all
    }

    private companion object {
        /** Дольше кадр не нужен: на эмуляторе без ускорения отдельная часть занимает 150–400 мс. */
        const val FRAME_BUDGET_NS = 400_000_000L
    }
}

/** Часы, по которым очередь видит цену кадра. Тесты подменяют: снимок не должен зависеть от скорости компьютера. */
val LocalBuildClock = staticCompositionLocalOf<() -> Long> { System::nanoTime }

/** `null` — собирать сразу: части в отдельных тестах и предпросмотрах. */
val LocalBuildQueue = staticCompositionLocalOf<BuildQueue?> { null }

/** Место в очереди. [isReveal] — показ того, что собрано по кускам. [hasParts] — внутри куска есть свои куски. */
internal class Turn(
    private val queue: BuildQueue,
    val isReveal: Boolean = false,
    val hasParts: Boolean = false,
    val step: () -> BuildStep,
) : RememberObserver {
    var isCome by mutableStateOf(false)

    override fun onRemembered() {
        if (!isCome) queue.add(this)
    }

    override fun onForgotten() = queue.remove(this)
    override fun onAbandoned() = Unit
}

/**
 * Очередь на экране: всё внутри [content] появляется по шагам.
 *
 * @param onFirstFrame каркас уже нарисован
 * @param onBuilt всё, что видно, собрано, и данные пришли
 */
@Composable
fun BuildInSteps(onFirstFrame: () -> Unit = {}, onBuilt: () -> Unit = {}, content: @Composable () -> Unit) {
    val clock = LocalBuildClock.current
    val queue = remember(clock) { BuildQueue(clock) }
    LaunchedEffect(queue) {
        withFrameNanos {}
        onFirstFrame()
        queue.run(onBuilt)
    }
    CompositionLocalProvider(LocalBuildQueue provides queue, content = content)
}

/** Дошла ли очередь. */
@Composable
fun rememberTurn(step: BuildStep): Boolean {
    val queue = LocalBuildQueue.current ?: return true
    return remember(queue) { Turn(queue) { step } }.isCome
}

/**
 * Часть экрана, которая появляется целиком. Место под неё занято с первого кадра.
 *
 * Собранная по кускам ждёт показа: её содержимое измерено, но не стоит на экране, не рисуется и не ловит касаний.
 */
@Stable
class Assembly internal constructor(internal val queue: BuildQueue?, inPieces: Boolean, internal val step: () -> BuildStep) {
    internal val start = queue?.let { Turn(it, step = step) }
    internal val reveal = if (inPieces) queue?.let { Turn(it, isReveal = true, step = step) } else start

    val isStarted get() = start?.isCome != false
    val isShown get() = reveal?.isCome != false

    /** Ставится на узел, внутри которого лежит содержимое. */
    val modifier: Modifier = if (queue == null) Modifier else Modifier.placedIf { isShown }

    /** Ставится на то, что занимает место до содержимого. Сменяются они в одном проходе раскладки, вместе их не видно. */
    val beforeModifier: Modifier = if (queue == null) Modifier else Modifier.placedIf { !isShown }
}

private fun Modifier.placedIf(isPlaced: () -> Boolean) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { if (isPlaced()) placeable.place(0, 0) }
}

/**
 * @param inPieces собирать по кускам, см. [Part]
 * @param step спрашивается каждый раз заново: сосед карусели, до которого долистали, строится раньше остальных
 */
@Composable
fun rememberAssembly(inPieces: Boolean = false, step: () -> BuildStep): Assembly {
    val queue = LocalBuildQueue.current
    val assembly = remember(queue) { Assembly(queue, inPieces, step) }
    if (assembly.start != null) Turns(assembly)
    return assembly
}

@Composable
private fun Turns(assembly: Assembly) {
    remember(assembly) { assembly.start }
    // Встаёт в очередь вместе с содержимым и пропускает вперёд все его куски.
    if (assembly.reveal !== assembly.start && assembly.isStarted) remember(assembly) { assembly.reveal }
}

private val LocalAssembly = staticCompositionLocalOf<Assembly?> { null }

/** Содержимое сборки. */
@Composable
fun Assembly.Content(content: @Composable () -> Unit) {
    if (isStarted) CompositionLocalProvider(LocalAssembly provides this, content = content)
}

/**
 * Кусок сборки. Отдельным кадром он собирается, только пока её не видно.
 *
 * @param hasParts внутри есть свои куски: сборку показывают только после них
 */
@Composable
fun Part(hasParts: Boolean = false, content: @Composable () -> Unit) {
    val assembly = LocalAssembly.current
    val turn = remember(assembly) {
        val isBuilding = Snapshot.withoutReadObservation { assembly != null && !assembly.isShown }
        if (isBuilding) assembly?.queue?.let { Turn(it, hasParts = hasParts, step = assembly.step) } else null
    }
    if (turn?.isCome != false) content()
}

/** На видимом месте ещё нет данных: метка полного экрана их ждёт. */
@Composable
fun AwaitData(isLoading: Boolean) {
    val queue = LocalBuildQueue.current ?: return
    val around = LocalAssembly.current
    if (!isLoading) return
    DisposableEffect(queue) {
        val isVisible = around == null || around.step() < BuildStep.REST
        if (isVisible) queue.awaited++
        onDispose { if (isVisible) queue.awaited-- }
    }
}
