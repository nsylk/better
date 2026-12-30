package dev.better.core.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Обложка по ссылке из медиасессии: файл плеера или адрес в сети. */
internal class ArtworkLoader(private val context: Context, private val io: CoroutineDispatcher) {

    /** `null`, если ссылка не открылась: остаётся то, что плеер отдал картинкой. */
    suspend fun load(uri: String): Bitmap? = runInterruptible(io) {
        try {
            read(uri)?.let(::decode)
        } catch (error: IOException) {
            Log.w(TAG, "Обложка не загружена: ${error.javaClass.simpleName}")
            null
        } catch (error: SecurityException) {
            Log.w(TAG, "Плеер не открыл доступ к обложке", error)
            null
        }
    }

    private fun read(uri: String): ByteArray? = when (Uri.parse(uri).scheme) {
        "content", "android.resource", "file" -> context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() }
        "https" -> download(uri)
        else -> null
    }

    private fun download(url: String): ByteArray? {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HttpURLConnection.HTTP_OK || connection.contentLength > MAX_BYTES) return null
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val side = minOf(options.outWidth, options.outHeight)
        if (side <= 0) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = sampleSize(side)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    companion object {
        /** Крупнее обложка на экране не бывает: 400 dp, то есть 600 px. */
        const val ENOUGH_PX = 600
        private const val TIMEOUT_MS = 8_000
        private const val MAX_BYTES = 5_000_000
        private const val TAG = "BetterMedia"

        /** Степень двойки, при которой меньшая сторона остаётся не меньше [ENOUGH_PX]. */
        internal fun sampleSize(side: Int): Int {
            var sample = 1
            while (side / (sample * 2) >= ENOUGH_PX) sample *= 2
            return sample
        }
    }
}
