package dev.better.launcher.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.better.core.data.settings.AppWidgetSettings
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.widget.AndroidWidgets
import dev.better.launcher.widget.WidgetChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Выбор виджета: привязка, при отказе системы её запрос, затем экран настройки самого виджета.
 * Если на любом шаге отказались, номер виджета освобождается.
 */
@Composable
fun ColumnScope.WidgetPicker(widgets: AndroidWidgets, onDone: (AppWidgetSettings?) -> Unit) {
    val choices by produceState<List<WidgetChoice>?>(null, widgets) {
        value = withContext(Dispatchers.IO) { widgets.choices() }
    }
    val pick = rememberWidgetBinding(widgets, onDone)
    val list = choices
    when {
        list == null -> Spinner()
        list.isEmpty() -> Text(stringResource(R.string.nothing_found), color = BetterTheme.colors.mute)
        else -> SettingsBody {
            RowsCard {
                list.forEachIndexed { index, choice ->
                    LinkRow(choice.label, choice.appLabel, { pick(choice) }, last = index == list.lastIndex)
                }
            }
        }
    }
}

@Composable
private fun rememberWidgetBinding(
    widgets: AndroidWidgets,
    onDone: (AppWidgetSettings?) -> Unit,
): (WidgetChoice) -> Unit {
    var pending by remember { mutableStateOf<AppWidgetSettings?>(null) }

    fun finish(accepted: Boolean) {
        val widget = pending ?: return
        pending = null
        if (!accepted) widgets.release(widget.appWidgetId)
        onDone(widget.takeIf { accepted })
    }

    val configure = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        finish(it.resultCode == Activity.RESULT_OK)
    }

    fun configureOrFinish() {
        val widget = pending ?: return
        val request = widgets.configureRequest(widget.appWidgetId)
        if (request == null) {
            finish(accepted = true)
            return
        }
        try {
            configure.launch(request)
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Экран настройки виджета не найден", error)
            finish(accepted = true)
        } catch (error: SecurityException) {
            Log.w(TAG, "Экран настройки виджета закрыт для других приложений", error)
            finish(accepted = true)
        }
    }

    val bind = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) configureOrFinish() else finish(accepted = false)
    }

    return { choice ->
        val id = widgets.allocate()
        pending = AppWidgetSettings(id, choice.provider)
        if (widgets.bind(id, choice.provider)) {
            configureOrFinish()
        } else {
            try {
                bind.launch(widgets.bindRequest(id, choice.provider))
            } catch (error: ActivityNotFoundException) {
                Log.w(TAG, "Запрос на привязку виджета недоступен", error)
                finish(accepted = false)
            }
        }
    }
}

private const val TAG = "BetterWidgetPicker"
