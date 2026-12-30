package dev.better.core.data.apps

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.util.Log
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.toComponentName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PackageManagerAppsRepository(
    private val context: Context,
    scope: CoroutineScope,
    io: CoroutineDispatcher,
) : InstalledAppsRepository {

    override val apps: StateFlow<List<InstalledApp>?> = packageChanges()
        .conflate()
        .map { load() }
        .flowOn(io)
        .stateIn(scope, SharingStarted.Eagerly, null)

    override fun launch(component: ComponentRef): Boolean {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(component.toComponentName())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent)
            true
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Приложение не найдено: $component", error)
            false
        } catch (error: SecurityException) {
            Log.w(TAG, "Запуск запрещён: $component", error)
            false
        }
    }

    private fun load(): List<InstalledApp> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(query, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .mapNotNull { it.toInstalledApp(pm) }
            .distinctBy { it.component }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    private fun ResolveInfo.toInstalledApp(pm: PackageManager): InstalledApp? = runCatching {
        InstalledApp(
            component = ComponentRef(activityInfo.packageName, activityInfo.name),
            label = loadLabel(pm).toString(),
            category = AppCategories.of(
                packageName = activityInfo.packageName,
                systemCategory = activityInfo.applicationInfo.category,
                isSystem = activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            ),
            versionCode = pm.getPackageInfo(activityInfo.packageName, 0).longVersionCode,
        )
    }.onFailure { Log.w(TAG, "Пропущено приложение ${activityInfo.packageName}", it) }.getOrNull()

    private fun packageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // Обновление приходит парой «удалено», «добавлено»: без первого ярлык не мигает.
                val isUpdate = intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                    intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                if (!isUpdate) trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        context.registerReceiver(receiver, filter)
        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private companion object {
        const val TAG = "BetterApps"
    }
}
