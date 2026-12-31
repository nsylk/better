package dev.better.core.pip

import android.view.MotionEvent
import android.view.Surface
import dev.better.core.pip.engine.SlotEvent
import dev.better.core.pip.engine.SlotStateMachine
import dev.better.core.pip.engine.startsByItself
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Управление слотами. Живёт столько же, сколько процесс, а не экран.
 *
 * Действия возвращаются сразу, результат виден в [states]. Вызываются из главного потока.
 */
interface SlotController {
    val states: StateFlow<Map<SlotId, SlotState>>

    /** Пропорции, стороны и настройки слотов. Меняются методами ниже и сразу сохраняются. */
    val config: StateFlow<SlotsConfig>

    /** Слот, раскрытый на всю рабочую область. Не сохраняется. */
    val expanded: StateFlow<SlotId?>

    fun setRatio(ratio: SlotRatio)

    fun swapSides()

    /** Слот с виджетами на весь экран не раскрывается, а раскрытый сворачивается, когда их включают. */
    fun expand(slot: SlotId)

    fun collapse()

    /**
     * Назначает приложение, `null` освобождает слот. Если приложение уже открыто в другом слоте,
     * слоты обмениваются приложениями: одна задача не может быть на двух дисплеях.
     */
    fun assign(slot: SlotId, app: ComponentRef?)

    /**
     * Переводит слот на виджеты. Дисплей освобождается, приложение запоминается: плеер продолжает играть
     * без окна, остальные закрываются. Если виджеты были в другом слоте, туда возвращается его приложение.
     */
    fun showWidgets(slot: SlotId)

    /** Возвращает в слот приложение, которое было до виджетов. [assign] тоже выводит слот из этого режима. */
    fun showApp(slot: SlotId)

    /** Масштаб, способ открытия, автозапуск и возврат после сна. Приложение меняется через [assign]. */
    fun configure(slot: SlotId, transform: (SlotConfig) -> SlotConfig)

    /** Закрывает приложение и запускает заново. */
    fun restart(slot: SlotId)

    /** Запуск из состояния [SlotState.Lost] или возврат в окно из [SlotState.Fallback]. */
    fun retry(slot: SlotId)

    /** Кнопка «назад» внутри слота. Системная относится к основному экрану. */
    fun back(slot: SlotId)

    /** Слот, которого касались последним. `null`, пока касаний не было или слот освободился. */
    val lastTouched: StateFlow<SlotId?>

    /** Касание виджета: «назад» после него в чужое приложение не уходит. Касания приложений слот видит сам. */
    fun onWidgetsTouched()

    /**
     * «Назад» штатной панели, когда в лаунчере закрывать нечего: уходит в [lastTouched].
     * `false`, если отправлять некуда.
     */
    fun backInLastTouched(): Boolean

    /**
     * Открывает приложение слота на весь экран: для ввода текста и для видео с защитой.
     * Когда лаунчер снова на экране, приложение само возвращается в слот.
     */
    fun openInSystem(slot: SlotId)

    /**
     * Экран лаунчера показан или скрыт. Пока он скрыт, приложения не возвращаются в слоты:
     * пользователь мог открыть одно из них на весь экран. При показе всё проверяется.
     */
    fun onHostVisibilityChanged(visible: Boolean)

    /** Подключает поверхность слота. Повторный вызов с новым размером меняет размер дисплея. */
    fun attachSurface(slot: SlotId, surface: Surface, widthPx: Int, heightPx: Int, densityDpi: Int)

    /**
     * Отпускает поверхность. Чужая пропускается: при смене экрана старый уходит позже,
     * чем новый подключил свою.
     */
    fun detachSurface(slot: SlotId, surface: Surface)

    /** Передаёт касание приложению. Координаты относительно поверхности слота, в пикселях. */
    fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean
}

/** Где хранятся настройки слотов. Реализует слой данных. */
interface SlotStore {
    val config: Flow<SlotsConfig>

    suspend fun update(transform: (SlotsConfig) -> SlotsConfig)
}

/** Чем слоты станут сразу после запуска. Экран показывает это, пока контроллера ещё нет. */
fun SlotsConfig.statesBeforeStart(): Map<SlotId, SlotState> = SlotId.entries.associateWith { slot ->
    val app = this[slot].app
    val event = when {
        !seeded -> null
        widgetSlot == slot -> SlotEvent.WidgetsShown
        app != null -> SlotEvent.Assigned(app, startsByItself(slot))
        else -> null
    }
    if (event == null) SlotState.Empty else SlotStateMachine.reduce(SlotState.Empty, event)
}
