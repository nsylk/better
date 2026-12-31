package dev.better.launcher

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.better.launcher.shell.ShellModel
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Держит состояние оболочки, пока жив домашний экран. */
class ShellViewModel(application: Application) : AndroidViewModel(application) {
    val shell = (application as BetterApp).run { ShellModel(backend, viewModelScope, DeviceClock, dayNightMemory) }
}

/** Часовой пояс читается каждый раз: лаунчер живёт неделями, а пояс меняется в дороге. */
private object DeviceClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = system(zone)
    override fun instant(): Instant = Instant.now()
}
