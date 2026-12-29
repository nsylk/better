package dev.better.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import dev.better.core.vehicle.mock.VehicleScenario
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val backend get() = (application as BetterApp).backend

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersive()
        // Домашний экран не закрывается кнопкой «назад».
        onBackPressedDispatcher.addCallback(this) {}
        applyDebugScenario(intent)
        setContent { Box(Modifier.fillMaxSize().background(Color.Black)) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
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
