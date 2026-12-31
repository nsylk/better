package dev.better.launcher

import android.app.Application
import dev.better.core.data.BackendServices
import dev.better.launcher.shell.DayNightMemory
import dev.better.launcher.shell.StoredDayNightMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BetterApp : Application() {

    /** Слоты и источники данных живут столько же, сколько процесс, и переживают пересоздание экрана. */
    lateinit var backend: BackendServices
        private set

    lateinit var dayNightMemory: DayNightMemory
        private set

    override fun onCreate() {
        super.onCreate()
        // В процессе службы доступа к музыке экрана нет, и остальное там не нужно.
        if (getProcessName() != packageName) return
        // Файл читается в фоне с этого места, и к первому кадру ждать его уже не приходится.
        dayNightMemory = StoredDayNightMemory(this)
        backend = BackendServices.create(this, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
}
