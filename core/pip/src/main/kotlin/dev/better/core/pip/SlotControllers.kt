package dev.better.core.pip

import dev.better.core.pip.engine.DefaultSlotController
import dev.better.core.pip.mock.MockSlotControls
import dev.better.core.pip.mock.MockSlotEngine
import kotlinx.coroutines.CoroutineScope

/** Сборка контроллера слотов. [CoroutineScope] должен работать в главном потоке. */
object SlotControllers {

    class Mock(val controller: SlotController, val controls: MockSlotControls)

    fun mock(scope: CoroutineScope, store: SlotStore): Mock {
        val engine = MockSlotEngine()
        return Mock(DefaultSlotController(scope, store, engine), engine)
    }
}
