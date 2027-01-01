package dev.better.launcher.slots

import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotState

/** Приложение не открыть, потому что закрыт канал к окнам: причина не в приложении и одна на оба слота. */
internal val SlotState?.isShellProblem: Boolean
    get() = this is SlotState.Lost &&
        (reason == SlotFailure.SHELL_UNAVAILABLE || reason == SlotFailure.SHELL_NEEDS_AUTHORIZATION)

/**
 * Слот, который говорит о доступе к окнам за оба: в нём дуга, причина и «Подключить». Раздел 5.8 UI-спеки.
 *
 * Обычно это большой. Если о доступе ему сказать нечего, например в нём виджеты, говорит малый, иначе кнопки
 * не было бы нигде. Пока большой только запускается, место остаётся за ним: слоты открываются по очереди,
 * и кнопка прыгала бы из одного в другой.
 */
internal fun mainSlot(layout: SlotLayout, states: Map<SlotId, SlotState>, expanded: SlotId?): SlotId? {
    if (expanded != null) return expanded.takeIf { states[it].isShellProblem }
    val small = layout.small
    val large = small.other
    val isLargeStarting = states[large].let { it is SlotState.Starting || it is SlotState.Restoring }
    return when {
        states[large].isShellProblem || isLargeStarting -> large
        states[small].isShellProblem -> small
        else -> null
    }
}
