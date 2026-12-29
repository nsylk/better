package dev.better.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.better.core.data.settings.InsetsSettings
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.launcher.shell.ShellScreen
import dev.better.launcher.ui.LocalAppIconLoader
import dev.better.launcher.ui.SystemAppIconLoader
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val backend get() = (application as BetterApp).backend
    private val shell get() = viewModel.shell
    private val viewModel: ShellViewModel by viewModels()
    private val icons by lazy { SystemAppIconLoader(packageManager) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersive()
        // Домашний экран не закрывается кнопкой «назад»: она закрывает открытое в нём по одному.
        onBackPressedDispatcher.addCallback(this) { shell.back() }
        applyDebugScenario(intent)
        setContent {
            val isLoaded by backend.settings.isLoaded.collectAsStateWithLifecycle()
            val settings by backend.settings.settings.collectAsStateWithLifecycle()
            // До чтения настроек остаётся чёрный фон окна: тема не мигает при запуске.
            if (isLoaded) {
                CompositionLocalProvider(LocalAppIconLoader provides icons) {
                    ShellScreen(shell, stockBars(settings.insets))
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Кнопка «Домой» штатной панели приходит повторным запуском.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) shell.home()
        applyDebugScenario(intent)
    }

    override fun onStart() {
        super.onStart()
        backend.slots.onHostVisibilityChanged(visible = true)
    }

    override fun onStop() {
        backend.slots.onHostVisibilityChanged(visible = false)
        super.onStop()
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
        lifecycleScope.launch { backend.mock?.setScenario(scenario) }
    }
}

/**
 * Нижняя панель DiLink видна всегда. Если система не сообщает о её размере, помогает ручной отступ из настроек:
 * действует больший из двух.
 */
@Composable
private fun stockBars(manual: InsetsSettings): WindowInsets =
    WindowInsets.systemBars.union(WindowInsets(top = manual.topDp.dp, bottom = manual.bottomDp.dp))
