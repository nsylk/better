package dev.better.core.data.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.better.core.data.BackendServices
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.SystemHomeStatus
import dev.better.core.data.media.MediaScene
import dev.better.core.data.settings.ShellMode
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.debug.WirelessProbe
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.mock.VehicleScenario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Управление отладочной сборкой через `adb shell am broadcast`, см. `docs/BUILD.md`.
 * В релизную сборку не входит.
 */
class DebugCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val backend = BackendServices.active ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                handle(context.applicationContext, backend, intent)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, backend: BackendServices, intent: Intent) {
        VehicleScenario.fromKey(intent.getStringExtra("scenario"))?.let { backend.mock.setScenario(it) }

        VehicleSource.entries.firstOrNull { it.name.equals(intent.getStringExtra("car"), ignoreCase = true) }
            ?.let { backend.vehicle.setSource(it) }

        val slots = backend.slots
        val slot = intent.getStringExtra("slot")?.let { name -> SlotId.entries.firstOrNull { it.name == name } }
        if (slot != null) {
            intent.getStringExtra("app")?.let { slots.assign(slot, ComponentRef.parse(it)) }
            when (intent.getStringExtra("do")) {
                "restart" -> slots.restart(slot)
                "retry" -> slots.retry(slot)
                "back" -> slots.back(slot)
                "expand" -> slots.expand(slot)
                "system" -> slots.openInSystem(slot)
                "clear" -> slots.assign(slot, null)
                "widgets" -> slots.showWidgets(slot)
                "app" -> slots.showApp(slot)
            }
            intent.getStringExtra("scale")?.toFloatOrNull()?.let { value ->
                slots.configure(slot) { it.copy(scale = value) }
            }
        }
        when (intent.getStringExtra("layout")) {
            "swap" -> slots.swapSides()
            "collapse" -> slots.collapse()
            "1:2" -> slots.setRatio(SlotRatio.ONE_TWO)
            "1:1" -> slots.setRatio(SlotRatio.ONE_ONE)
            "2:1" -> slots.setRatio(SlotRatio.TWO_ONE)
        }
        when (intent.getStringExtra("media")) {
            "play" -> backend.media.playPause()
            "next" -> backend.media.next()
            "previous" -> backend.media.previous()
            null -> Unit
            else -> intent.getStringExtra("media")?.let(backend.media::select)
        }
        intent.getStringExtra("resume")?.let { value ->
            backend.settings.update { it.copy(widgets = it.widgets.copy(resumeMusic = value == "on")) }
        }
        // Виды музыкального виджета без плеера, только в режиме Mock.
        MediaScene.entries.firstOrNull { it.name.equals(intent.getStringExtra("music"), ignoreCase = true) }
            ?.let { backend.mock.media?.show(it) }
        intent.getStringExtra("launch")?.let { name ->
            Log.i(TAG, "launch=${ComponentRef.parse(name)?.let(backend.apps::launch)}")
        }
        intent.getStringExtra("wifi")?.let { value ->
            Log.i(TAG, "wifi=$value confirmed=${backend.connectivity.setWifi(value == "on")}")
        }
        if (intent.getStringExtra("probe") == "wireless") {
            // Дольше срока жизни приёмника, поэтому результат приходит отдельной строкой журнала.
            CoroutineScope(Dispatchers.Default).launch { Log.i(TAG, "wireless: ${WirelessProbe.run(context)}") }
        }
        AccessItem.entries.firstOrNull { it.name.equals(intent.getStringExtra("grant"), ignoreCase = true) }?.let {
            Log.i(TAG, "grant $it=${backend.access.grant(it)} access=${backend.access.state.value}")
        }
        Log.i(TAG, "car=${backend.vehicle.source.value} ${backend.vehicle.state.value}")
        Log.i(TAG, "wifi=${backend.connectivity.wifi.value} media=${backend.media.state.value} players=${backend.media.players.value}")
        backend.access.refresh()
        Log.i(TAG, "access=${backend.access.state.value} home=${SystemHomeStatus(context).resolvedHome()}")
        Log.i(TAG, "shell=${backend.shell.state.value} states=${slots.states.value} config=${slots.config.value}")

        val mode = ShellMode.entries.firstOrNull { it.name.equals(intent.getStringExtra("shell"), ignoreCase = true) }
        if (mode != null) {
            backend.settings.update { it.copy(sources = it.sources.copy(shell = mode)) }
            // update() возвращается после записи на диск, поэтому завершать процесс уже безопасно.
            backend.restart()
        }
    }

    private companion object {
        const val TAG = "BetterDebug"
    }
}
