package dev.better.launcher

import android.app.Application
import dev.better.core.data.BackendServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BetterApp : Application() {

    /** Слоты и источники данных живут столько же, сколько процесс, и переживают пересоздание экрана. */
    lateinit var backend: BackendServices
        private set

    override fun onCreate() {
        super.onCreate()
        backend = BackendServices.create(this, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
}
