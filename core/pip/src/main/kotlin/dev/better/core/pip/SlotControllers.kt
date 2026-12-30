package dev.better.core.pip

import android.content.Context
import dev.better.core.pip.display.VirtualDisplayFactory
import dev.better.core.pip.display.VirtualHiddenDisplayFactory
import dev.better.core.pip.engine.DefaultSlotController
import dev.better.core.pip.engine.HiddenDisplayApps
import dev.better.core.pip.engine.VirtualDisplayEngine
import dev.better.core.pip.fallback.FallbackLauncher
import dev.better.core.pip.helper.HelperLink
import dev.better.core.pip.mock.MockSlotControls
import dev.better.core.pip.mock.MockSlotEngine
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellCommandExecutor
import kotlinx.coroutines.CoroutineScope

/** Сборка контроллера слотов. [CoroutineScope] должен работать в главном потоке. */
object SlotControllers {

    class Mock(val controller: SlotController, val controls: MockSlotControls)

    fun mock(scope: CoroutineScope, store: SlotStore): Mock {
        val engine = MockSlotEngine()
        return Mock(DefaultSlotController(scope, store, engine), engine)
    }

    class Real(val controller: SlotController, val hidden: HiddenApps)

    /**
     * Настоящие слоты на виртуальных дисплеях. На машине не проверено.
     *
     * @param keepRunning взяться держать приложение без окна, когда его слот отдан виджетам
     * @param isPlaying приложение играет: пока его слот скрыт, дисплей не гаснет
     */
    fun virtualDisplay(
        context: Context,
        scope: CoroutineScope,
        store: SlotStore,
        shell: ShellCommandExecutor,
        keepRunning: suspend (ComponentRef) -> Boolean = { false },
        isPlaying: (ComponentRef) -> Boolean = { false },
    ): Real {
        val helper = HelperLink(scope, shell, context.packageName)
        val opener = FallbackLauncher(context, shell)
        val engine = VirtualDisplayEngine(
            scope = scope,
            shell = shell,
            helper = helper,
            screens = VirtualDisplayFactory(context),
            opener = opener,
            keepRunning = keepRunning,
            isPlaying = isPlaying,
        )
        return Real(
            controller = DefaultSlotController(scope, store, engine),
            hidden = HiddenDisplayApps(helper, opener, VirtualHiddenDisplayFactory(context)),
        )
    }
}
