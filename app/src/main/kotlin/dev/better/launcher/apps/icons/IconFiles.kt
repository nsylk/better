package dev.better.launcher.apps.icons

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** `null` в тестах и превью: файлов там нет. */
val LocalIconFiles = staticCompositionLocalOf<IconFiles?> { null }

/**
 * Свои картинки ярлыков. Файл копируется к себе: адрес `content://` перестаёт работать,
 * когда исходник удалён или доступ отозван.
 */
class IconFiles(private val root: File, private val resolver: ContentResolver) {

    /** Путь к копии относительно каталога приложения или `null`, если прочитать не удалось. */
    suspend fun import(shortcutId: String, source: Uri): String? = withContext(Dispatchers.IO) {
        val extension = EXTENSIONS[resolver.getType(source)] ?: return@withContext null
        // Время в имени меняет ключ кеша, иначе новая картинка показалась бы старой.
        val file = File(directory(), "${safeName(shortcutId)}-${System.currentTimeMillis()}.$extension")
        try {
            val input = resolver.openInputStream(source) ?: return@withContext null
            input.use { from -> file.outputStream().use { to -> copyLimited(from, to) } }
            "$FOLDER/${file.name}"
        } catch (error: IOException) {
            Log.w(TAG, "Картинка не скопирована", error)
            file.delete()
            null
        } catch (error: SecurityException) {
            Log.w(TAG, "Нет доступа к картинке", error)
            file.delete()
            null
        }
    }

    fun file(path: String): File = File(root, path)

    /** Удаляет картинки, на которые не ссылается ни один ярлык. */
    suspend fun keepOnly(paths: Set<String>) = withContext(Dispatchers.IO) {
        directory().listFiles().orEmpty().filter { "$FOLDER/${it.name}" !in paths }.forEach { it.delete() }
    }

    private fun directory() = File(root, FOLDER).apply { mkdirs() }

    private fun copyLimited(from: java.io.InputStream, to: java.io.OutputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = from.read(buffer)
            if (read < 0) return
            total += read
            if (total > MAX_BYTES) throw IOException("Картинка больше ${MAX_BYTES / 1_000_000} МБ")
            to.write(buffer, 0, read)
        }
    }

    companion object {
        val MIME_TYPES = arrayOf("image/png", "image/webp", "image/svg+xml")
        private val EXTENSIONS = mapOf("image/png" to "png", "image/webp" to "webp", "image/svg+xml" to "svg", "image/jpeg" to "jpg")
        private const val FOLDER = "icons"
        private const val TAG = "BetterIconFiles"
        private const val MAX_BYTES = 10_000_000L

        internal fun safeName(id: String): String = id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)
    }
}
