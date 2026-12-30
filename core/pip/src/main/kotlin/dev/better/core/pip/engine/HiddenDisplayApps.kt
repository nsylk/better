package dev.better.core.pip.engine

import dev.better.core.pip.HiddenApps
import dev.better.core.pip.display.HiddenDisplay
import dev.better.core.pip.display.HiddenDisplayFactory
import dev.better.core.pip.fallback.AppOpener
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.helper.SlotHelperClient
import dev.better.core.shell.ComponentRef

/** Один скрытый дисплей на все приложения без окна. Вызывается из главного потока. */
internal class HiddenDisplayApps(
    private val helper: SlotHelperClient,
    private val opener: AppOpener,
    private val displays: HiddenDisplayFactory,
) : HiddenApps {

    private var display: HiddenDisplay? = null

    override suspend fun open(app: ComponentRef): Boolean {
        val target = opener.resolve(app) ?: return false
        val screen = display ?: displays.create()?.also { display = it } ?: return false
        screen.setOn(true)
        val status = helper.request { id ->
            Request.Launch(id, screen.displayId, target.packageName, target.className)
        }
        return status == Status.OK
    }

    override fun setVisible(isVisible: Boolean) {
        display?.setOn(isVisible)
    }

    override suspend fun moveToMain(packageName: String): Boolean {
        val id = display?.displayId ?: return false
        return helper.request { Request.MoveToMain(it, id, packageName) } == Status.OK
    }

    override suspend fun release() {
        display?.release()
        display = null
    }
}
