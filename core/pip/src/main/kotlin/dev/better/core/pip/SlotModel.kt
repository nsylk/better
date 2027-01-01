package dev.better.core.pip

import dev.better.core.shell.ComponentRef
import kotlinx.serialization.Serializable

/** Слот — это окно приложения, а не место на экране. Место задаёт [SlotLayout]. */
@Serializable
enum class SlotId {
    /** По умолчанию карты. Запускается первым. */
    A,

    /** По умолчанию плеер. */
    B,
    ;

    val other: SlotId get() = if (this == A) B else A
}

/** Ширина первого слота от меню к ширине второго. Подписи на кнопках пресетов — это же отношение. */
@Serializable
enum class SlotRatio(val first: Int, val second: Int) {
    ONE_TWO(1, 2),
    ONE_ONE(1, 1),
    TWO_ONE(2, 1),
    ;

    val mirrored: SlotRatio
        get() = when (this) {
            ONE_TWO -> TWO_ONE
            ONE_ONE -> ONE_ONE
            TWO_ONE -> ONE_TWO
        }
}

@Serializable
data class SlotLayout(
    val ratio: SlotRatio = SlotRatio.ONE_TWO,
    /** Слот рядом с меню. */
    val first: SlotId = SlotId.B,
) {
    val second: SlotId get() = first.other

    /** Слоты по порядку от меню. */
    val order: List<SlotId> get() = listOf(first, second)

    fun weightOf(slot: SlotId): Int = if (slot == first) ratio.first else ratio.second

    /** Слот, место которого занимает боковая страница. При 1:1 это слот у меню. */
    val small: SlotId get() = if (ratio.first <= ratio.second) first else second

    /** Меняет слоты местами. Каждое окно сохраняет свою ширину, поэтому приложения не меняют размер. */
    fun swapped(): SlotLayout = SlotLayout(ratio.mirrored, second)
}

@Serializable
enum class OpenMode {
    /** В окне лаунчера на виртуальном дисплее. */
    IN_SLOT,

    /** Штатное деление экрана DiLink 5.0, 50/50. */
    DILINK_SPLIT,

    /** Системное деление Android. */
    ANDROID_SPLIT,
    FULLSCREEN,
}

@Serializable
data class SlotConfig(
    val app: ComponentRef? = null,
    val openMode: OpenMode = OpenMode.IN_SLOT,
    /** Масштаб интерфейса приложения, от [MIN_SCALE] до [MAX_SCALE]. Больше — крупнее. */
    val scale: Float = 1f,
    val autostart: Boolean = true,
    val restoreAfterSleep: Boolean = true,
) {
    companion object {
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.25f
    }
}

/** Всё о слотах, что хранится в настройках. */
@Serializable
data class SlotsConfig(
    val layout: SlotLayout = SlotLayout(),
    val a: SlotConfig = SlotConfig(),
    val b: SlotConfig = SlotConfig(),
    /** Каким способом приложение открылось в прошлый раз, по имени пакета. Нет записи — не проверено. */
    val lastOpenModes: Map<String, OpenMode> = emptyMap(),
    /**
     * Слот, который занят виджетами. Одно поле на оба слота, поэтому двух таких слотов быть не может.
     * Приложение этого слота остаётся в его [SlotConfig] и возвращается вместе с окном.
     */
    val widgetSlot: SlotId? = null,
    /** Приложения по умолчанию уже подставлялись. */
    val seeded: Boolean = false,
) {
    operator fun get(slot: SlotId): SlotConfig = if (slot == SlotId.A) a else b

    fun with(slot: SlotId, config: SlotConfig): SlotsConfig =
        if (slot == SlotId.A) copy(a = config) else copy(b = config)
}

sealed interface SlotState {
    /** Приложение не выбрано. Слот показывает выбор приложения. */
    data object Empty : SlotState

    data class Starting(val app: ComponentRef) : SlotState

    /**
     * Приложение работает в слоте. [display] равен `null` в Mock-режиме:
     * живой картинки нет, интерфейс рисует заглушку с иконкой приложения.
     */
    data class Running(
        val app: ComponentRef,
        val display: SlotDisplay?,
        /**
         * Окно приложения нарисовано, по словам системы. Её собственная стартовая заставка не считается.
         * `false` возвращается, если экран приложения создаётся заново, например после смены размера.
         * `null` — узнать не удалось: Mock, молчит помощник или прошивка этого не говорит.
         */
        val isDrawn: Boolean? = null,
    ) : SlotState

    /** Приложения в слоте нет. Слот показывает причину и кнопку повтора. */
    data class Lost(val app: ComponentRef, val reason: SlotFailure) : SlotState

    data class Restoring(val app: ComponentRef) : SlotState

    /** Слот показывает виджеты, рисует их интерфейс. Окна приложения и его дисплея нет. */
    data object Widgets : SlotState

    /** Приложение открыто не в слоте, а другим способом. Слот предлагает вернуть его в окно. */
    data class Fallback(val app: ComponentRef, val mode: OpenMode) : SlotState
}

val SlotState.appOrNull: ComponentRef?
    get() = when (this) {
        SlotState.Empty, SlotState.Widgets -> null
        is SlotState.Starting -> app
        is SlotState.Running -> app
        is SlotState.Lost -> app
        is SlotState.Restoring -> app
        is SlotState.Fallback -> app
    }

data class SlotDisplay(val displayId: Int, val widthPx: Int, val heightPx: Int, val densityDpi: Int)

enum class SlotFailure {
    /** Автозапуск выключен. Это не ошибка: слот показывает кнопку запуска. */
    NOT_STARTED,

    /** Нет привилегированного канала. Действие: раздел «Доступ» в настройках. */
    SHELL_UNAVAILABLE,

    /** На экране ГУ нужно подтвердить запрос отладки. */
    SHELL_NEEDS_AUTHORIZATION,
    APP_NOT_INSTALLED,

    /** Приложение не появилось на дисплее слота: виновато оно само, окно и канал работают. */
    LAUNCH_FAILED,

    /** Приложение работало и закрылось. */
    TASK_GONE,

    /**
     * Окно не открылось: не создан дисплей или не ответил помощник. Приложение ни при чём, повтор уместен:
     * он заново поднимает помощник. Когда возвращается канал или поверхность, слот запускается сам.
     */
    DISPLAY_FAILED,
}
