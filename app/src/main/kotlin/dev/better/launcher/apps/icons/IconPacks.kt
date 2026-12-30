package dev.better.launcher.apps.icons

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.Xml
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.res.ResourcesCompat
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

data class IconPackInfo(val packageName: String, val label: String)

/** Установленные наборы иконок. */
interface IconPacks {
    suspend fun installed(): List<IconPackInfo>

    /** `null`, если набор удалён или в нём нет `appfilter.xml`. */
    suspend fun filter(packageName: String): AppFilter?

    object None : IconPacks {
        override suspend fun installed(): List<IconPackInfo> = emptyList()
        override suspend fun filter(packageName: String): AppFilter? = null
    }
}

val LocalIconPacks = staticCompositionLocalOf<IconPacks> { IconPacks.None }

class SystemIconPacks(context: Context) : IconPacks {

    private val packages: PackageManager = context.packageManager

    private data class Key(val packageName: String, val version: Long)

    private val cache = ConcurrentHashMap<Key, AppFilter>()

    override suspend fun installed(): List<IconPackInfo> = withContext(Dispatchers.IO) {
        THEME_ACTIONS
            .flatMap { packages.queryIntentActivities(Intent(it), 0) }
            .distinctBy { it.activityInfo.packageName }
            .map { IconPackInfo(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(packages).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    override suspend fun filter(packageName: String): AppFilter? = withContext(Dispatchers.IO) {
        val version = version(packageName) ?: return@withContext null
        val key = Key(packageName, version)
        cache[key] ?: read(packageName)?.also { cache[key] = it }
    }

    /** Версия набора входит в ключ кеша иконок. `null`, если набор удалён. */
    fun version(packageName: String): Long? = try {
        packages.getPackageInfo(packageName, 0).longVersionCode
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun drawable(packageName: String, name: String): Drawable? = try {
        val resources = packages.getResourcesForApplication(packageName)
        val id = identifier(resources, name, "drawable", packageName)
        if (id == 0) null else ResourcesCompat.getDrawable(resources, id, null)
    } catch (error: PackageManager.NameNotFoundException) {
        Log.w(TAG, "Набор иконок удалён: $packageName", error)
        null
    } catch (error: Resources.NotFoundException) {
        Log.w(TAG, "В наборе $packageName нет картинки $name", error)
        null
    }

    /** Сначала `res/xml`, затем `assets`: так файл лежит в большинстве наборов. */
    private fun read(packageName: String): AppFilter? = try {
        val resources = packages.getResourcesForApplication(packageName)
        val id = identifier(resources, FILE, "xml", packageName)
        val filter = if (id != 0) {
            resources.getXml(id).use { AppFilterParser.parse(it) }
        } else {
            resources.assets.open("$FILE.xml").use { stream ->
                AppFilterParser.parse(Xml.newPullParser().apply { setInput(stream, null) })
            }
        }
        filter.withExisting { identifier(resources, it, "drawable", packageName) != 0 }
    } catch (error: PackageManager.NameNotFoundException) {
        Log.w(TAG, "Набор иконок удалён: $packageName", error)
        null
    } catch (error: IOException) {
        Log.w(TAG, "В наборе нет appfilter.xml: $packageName", error)
        null
    } catch (error: org.xmlpull.v1.XmlPullParserException) {
        Log.w(TAG, "appfilter.xml повреждён: $packageName", error)
        null
    }

    // Ресурсы чужого пакета доступны только по имени.
    @android.annotation.SuppressLint("DiscouragedApi")
    private fun identifier(resources: Resources, name: String, type: String, packageName: String) =
        resources.getIdentifier(name, type, packageName)

    private companion object {
        const val TAG = "BetterIconPacks"
        const val FILE = "appfilter"
        val THEME_ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
    }
}

/** Порядок картинок на экране выбора: подходящая приложению первой, затем весь набор. */
fun AppFilter.ordered(component: ComponentRef, query: String): List<String> {
    val best = match(component)
    val needle = query.trim().lowercase()
    return (listOfNotNull(best) + drawables.filter { it != best })
        .filter { needle.isEmpty() || needle.replace(' ', '_') in it.lowercase() }
}
