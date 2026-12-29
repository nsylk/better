package dev.better.launcher.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.toComponentName
import dev.better.core.shell.toComponentRef

data class WidgetChoice(val provider: ComponentRef, val label: String, val appLabel: String)

/** Стандартный виджет Android в списке приложений. Один, фиксированного размера. */
interface AndroidWidgets {
    fun choices(): List<WidgetChoice>

    /** Имя выбранного виджета или `null`, если приложение удалено. */
    fun label(widgetId: Int): String?

    fun allocate(): Int

    fun release(widgetId: Int)

    /** `false` — нужен системный запрос из [bindRequest]. */
    fun bind(widgetId: Int, provider: ComponentRef): Boolean

    fun bindRequest(widgetId: Int, provider: ComponentRef): Intent

    /** Экран настройки виджета, если он ему нужен. */
    fun configureRequest(widgetId: Int): Intent?

    @Composable
    fun Content(widgetId: Int, modifier: Modifier)
}

/** `null` в тестах и превью: службы виджетов там нет. */
val LocalAndroidWidgets = staticCompositionLocalOf<AndroidWidgets?> { null }

class SystemAndroidWidgets(private val context: Context) : AndroidWidgets {

    private val manager = AppWidgetManager.getInstance(context)
    private val host = AppWidgetHost(context, HOST_ID)

    /** Виджет обновляется, только пока лаунчер на экране. */
    fun onStart() {
        // Обновления теряются, если пакет виджета как раз переустанавливается. Экран из-за этого падать не должен.
        runCatching { host.startListening() }.onFailure { Log.w(TAG, "Виджет не обновляется", it) }
    }

    fun onStop() {
        runCatching { host.stopListening() }.onFailure { Log.w(TAG, "Подписка на виджет не снята", it) }
    }

    override fun choices(): List<WidgetChoice> {
        val packages = context.packageManager
        return manager.installedProviders
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            .mapNotNull { info ->
                runCatching {
                    val app = packages.getApplicationInfo(info.provider.packageName, 0)
                    WidgetChoice(info.provider.toComponentRef(), info.loadLabel(packages), app.loadLabel(packages).toString())
                }.getOrNull()
            }
            .sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
    }

    override fun label(widgetId: Int): String? = manager.getAppWidgetInfo(widgetId)?.loadLabel(context.packageManager)

    override fun allocate(): Int = host.allocateAppWidgetId()

    override fun release(widgetId: Int) = host.deleteAppWidgetId(widgetId)

    override fun bind(widgetId: Int, provider: ComponentRef): Boolean =
        manager.bindAppWidgetIdIfAllowed(widgetId, provider.toComponentName())

    override fun bindRequest(widgetId: Int, provider: ComponentRef): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.toComponentName())

    override fun configureRequest(widgetId: Int): Intent? =
        manager.getAppWidgetInfo(widgetId)?.configure?.let { screen ->
            Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .setComponent(screen)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }

    @Composable
    override fun Content(widgetId: Int, modifier: Modifier) {
        val info = manager.getAppWidgetInfo(widgetId) ?: return
        BoxWithConstraints(modifier) {
            val width = maxWidth.value.toInt()
            val height = maxHeight.value.toInt()
            key(widgetId) {
                AndroidView(
                    factory = { host.createView(context, widgetId, info) },
                    modifier = Modifier.fillMaxSize(),
                    update = {
                        @Suppress("DEPRECATION") // Замена с SizeF появилась только в Android 12.
                        it.updateAppWidgetSize(null, width, height, width, height)
                    },
                )
            }
        }
    }

    private companion object {
        const val HOST_ID = 0xBE77
        const val TAG = "BetterWidgets"
    }
}
