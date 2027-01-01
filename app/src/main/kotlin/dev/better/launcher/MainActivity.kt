package dev.better.launcher

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.better.core.data.settings.InsetsSettings
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.launcher.apps.icons.CoilIconLoader
import dev.better.launcher.apps.icons.IconFiles
import dev.better.launcher.apps.icons.ImageSource
import dev.better.launcher.apps.icons.LocalIconFiles
import dev.better.launcher.apps.icons.LocalIconPacks
import dev.better.launcher.apps.icons.SystemIconPacks
import dev.better.launcher.shell.LauncherEnvironment
import dev.better.launcher.shell.LocalLauncherEnvironment
import dev.better.launcher.shell.ShellScreen
import dev.better.launcher.ui.LocalIconLoader
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

class MainActivity : ComponentActivity() {

    private val backend get() = (application as BetterApp).backend
    private val shell get() = viewModel.shell
    private val viewModel: ShellViewModel by viewModels()
    private val iconPacks by lazy { SystemIconPacks(applicationContext) }
    private val iconFiles by lazy { IconFiles(filesDir, contentResolver) }
    private val icons by lazy { CoilIconLoader(applicationContext, iconPacks, iconFiles) }

    private val environment = object : LauncherEnvironment {
        override fun open(intent: Intent): Boolean = try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Открыть нечем: ${intent.action}", error)
            false
        }

        override val imageSource get() = ImageSource.available(packageManager)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        replacePrevious()
        applyImmersive()
        // Домашний экран не закрывается кнопкой «назад»: она закрывает открытое в нём по одному.
        onBackPressedDispatcher.addCallback(this) { shell.back() }
        applyDebugScenario(intent)
        showContentInSteps()
    }

    /**
     * Первый запуск в процессе идёт по шагам, каждый отдельным сообщением главного потока: окно, состояние оболочки,
     * экран. Одним куском на медленном запуске это дольше, чем система ждёт ответа, и она считает лаунчер зависшим.
     * Когда экран создаётся заново, всё уже загружено, и чёрного промежутка быть не должно.
     */
    private fun showContentInSteps() {
        if (isWarm) return showContent()
        // Выполняется после первого кадра окна.
        window.decorView.post {
            backend.onWindowShown()
            if (isDestroyed) return@post
            if (backend.settings.isLoaded.value) viewModel.shell
            window.decorView.post { if (!isDestroyed) showContent() }
        }
    }

    private fun showContent() {
        isWarm = true
        setContent {
            val isLoaded by backend.settings.isLoaded.collectAsStateWithLifecycle()
            val settings by backend.settings.settings.collectAsStateWithLifecycle()
            // До чтения настроек остаётся чёрный фон окна: тема не мигает при запуске.
            if (isLoaded) {
                CompositionLocalProvider(
                    LocalIconLoader provides icons,
                    LocalIconPacks provides iconPacks,
                    LocalIconFiles provides iconFiles,
                    LocalLauncherEnvironment provides environment,
                ) {
                    ShellScreen(
                        shell,
                        stockBars(settings.insets),
                        onFirstFrame = ::onFirstFrame,
                        onBuilt = ::onBuilt,
                    )
                }
            }
        }
    }

    private fun onBuilt() {
        Log.i(START_TAG, "экран")
        backend.onScreenBuilt()
    }

    /** До каркаса окно чёрное: по этой метке, а не по первому кадру окна, меряется запуск. */
    private fun onFirstFrame() {
        Log.i(START_TAG, "каркас")
        reportFullyDrawn()
        backend.onFirstFrame()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Кнопка «Домой» штатной панели приходит повторным запуском.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) shell.home()
        applyDebugScenario(intent)
    }

    private var wasHidden = false

    override fun onStart() {
        super.onStart()
        if (wasHidden) shell.setup.onReturned()
        wasHidden = false
        backend.slots.onHostVisibilityChanged(visible = true)
    }

    override fun onStop() {
        wasHidden = true
        // Заменённый экран останавливается позже, чем показан новый: слоты уже не его.
        if (current?.get() === this) backend.slots.onHostVisibilityChanged(visible = false)
        super.onStop()
    }

    /**
     * «Домой» открывает лаунчер в отдельной задаче. Если до этого его открыли значком, как после установки,
     * экранов стало бы два, и уходящий забрал бы поверхности слотов у нового. Остаётся последний.
     */
    private fun replacePrevious() {
        val previous = current?.get()
        current = WeakReference(this)
        if (previous == null || previous.isDestroyed || previous.taskId == taskId) return
        // Поверхности отпускаются сразу, до того как их займёт новый экран.
        previous.setContentView(View(previous))
        previous.finishAndRemoveTask()
    }

    override fun onResume() {
        super.onResume()
        applyImmersive()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    /** `adb shell am start -n dev.better.launcher/.MainActivity --es scenario charging`, только в отладочной сборке. */
    private fun applyDebugScenario(intent: Intent) {
        if (!BuildConfig.DEBUG) return
        val scenario = VehicleScenario.fromKey(intent.getStringExtra("scenario")) ?: return
        lifecycleScope.launch { backend.mock.setScenario(scenario) }
    }

    private companion object {
        const val TAG = "BetterMain"

        /** Метки запуска читает `tools/device-report.sh`. */
        const val START_TAG = "BetterStart"

        /** Экран в этом процессе уже показывали: классы загружены, состояние оболочки создано. */
        var isWarm = false

        /** Последний созданный экран. */
        var current: WeakReference<MainActivity>? = null
    }
}

/**
 * Нижняя панель DiLink видна всегда. Если система не сообщает о её размере, помогает ручной отступ из настроек:
 * действует больший из двух.
 *
 * Верхняя полоса скрыта и в расчёт не входит: при каждом возврате из другого приложения она видна ещё мгновение,
 * и раскладка прыгала бы вниз и обратно, а приложения в слотах перестраивались бы дважды.
 */
@Composable
private fun stockBars(manual: InsetsSettings): WindowInsets =
    WindowInsets.navigationBars.union(WindowInsets(top = manual.topDp.dp, bottom = manual.bottomDp.dp))
