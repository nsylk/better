package dev.better.core.pip

import android.content.Context
import dev.better.core.pip.display.VirtualDisplayFactory
import dev.better.core.pip.engine.DefaultSlotController
import dev.better.core.pip.engine.VirtualDisplayEngine
import dev.better.core.pip.fallback.FallbackLauncher
import dev.better.core.pip.helper.HelperLink
import dev.better.core.pip.mock.MockSlotControls
import dev.better.core.pip.mock.MockSlotEngine
import dev.better.core.shell.ShellCommandExecutor
import kotlinx.coroutines.CoroutineScope

/** Сборка контроллера слотов. [CoroutineScope] должен работать в главном потоке. */
object SlotControllers {

    class Mock(val controller: SlotController, val controls: MockSlotControls)

    fun mock(scope: CoroutineScope, store: SlotStore): Mock {
        val engine = MockSlotEngine()
        return Mock(DefaultSlotController(scope, store, engine), engine)
    }

    /** Настоящие слоты на виртуальных дисплеях. На машине не проверено. */
    fun virtualDisplay(
        context: Context,
        scope: CoroutineScope,
        store: SlotStore,
        shell: ShellCommandExecutor,
    ): SlotController {
        val engine = VirtualDisplayEngine(
            scope = scope,
            shell = shell,
            helper = HelperLink(scope, shell, context.packageName),
            screens = VirtualDisplayFactory(context),
            opener = FallbackLauncher(context, shell),
        )
        return DefaultSlotController(scope, store, engine)
    }
}
