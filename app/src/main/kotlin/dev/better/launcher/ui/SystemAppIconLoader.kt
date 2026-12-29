package dev.better.launcher.ui

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dev.better.core.data.apps.InstalledApp
import dev.better.core.shell.toComponentName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Иконки из пакетов. Ключ кеша включает версию: после обновления приложения иконка перечитывается. */
class SystemAppIconLoader(private val packages: PackageManager) : AppIconLoader {

    private data class Key(val component: String, val version: Long, val sizePx: Int)

    private val cache = object : LruCache<Key, ImageBitmap>(CACHE_KB) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * BYTES_PER_PIXEL / 1024
    }

    override suspend fun load(app: InstalledApp, sizePx: Int): ImageBitmap? {
        val key = Key(app.component.flatten(), app.versionCode, sizePx)
        cache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                packages.getActivityIcon(app.component.toComponentName())
                    .toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            }.getOrNull()
        }?.also { cache.put(key, it) }
    }

    private companion object {
        const val CACHE_KB = 24 * 1024
        const val BYTES_PER_PIXEL = 4
    }
}
