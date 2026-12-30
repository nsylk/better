package dev.better.launcher.apps.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.svg.SvgDecoder
import coil3.toBitmap
import dev.better.core.shell.toComponentName
import dev.better.launcher.ui.IconLoader
import dev.better.launcher.ui.IconRequest

/** Загрузка иконок через Coil: свои источники для приложений и наборов, файлы читаются штатно. */
class CoilIconLoader(private val context: Context, private val packs: SystemIconPacks, private val files: IconFiles) :
    IconLoader {

    private val loader = ImageLoader.Builder(context)
        .components {
            add(SvgDecoder.Factory())
            add(IconKeyer(packs))
            add(IconFetcher.Factory(context, packs))
        }
        .memoryCache { MemoryCache.Builder().maxSizeBytes(CACHE_BYTES).build() }
        // Иконки и так лежат в пакетах, копия на диске не нужна.
        .diskCache(null)
        .build()

    override fun cached(request: IconRequest, sizePx: Int): ImageBitmap? =
        loader.memoryCache?.get(MemoryCache.Key(key(request, sizePx)))?.image?.toBitmap()?.asImageBitmap()

    override suspend fun load(request: IconRequest, sizePx: Int): ImageBitmap? {
        val data: Any = if (request is IconRequest.File) files.file(request.path) else request
        val result = loader.execute(
            ImageRequest.Builder(context)
                .data(data)
                .size(sizePx)
                // Меньшая сторона не меньше плитки: обрезанная до квадрата картинка остаётся чёткой.
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .memoryCacheKey(key(request, sizePx))
                // Глифы перекрашиваются и рисуются в тестах, аппаратный битмап для этого не подходит.
                .allowHardware(false)
                .build(),
        )
        return (result as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
    }

    private fun key(request: IconRequest, sizePx: Int): String = when (request) {
        is IconRequest.System -> "app:${request.component}:${request.versionCode}:$sizePx"
        is IconRequest.Pack ->
            "pack:${request.packageName}:${packs.version(request.packageName)}:${request.drawable}:$sizePx"

        is IconRequest.File -> "file:${request.path}:$sizePx"
    }

    private companion object {
        const val CACHE_BYTES = 32L * 1024 * 1024
    }
}

private class IconKeyer(private val packs: SystemIconPacks) : Keyer<IconRequest> {
    override fun key(data: IconRequest, options: Options): String = when (data) {
        is IconRequest.Pack -> "$data:${packs.version(data.packageName)}"
        else -> data.toString()
    }
}

private class IconFetcher(private val load: () -> Drawable?, private val options: Options) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val drawable = load() ?: return null
        val size = (options.size.width as? coil3.size.Dimension.Pixels)?.px ?: DEFAULT_PX
        return ImageFetchResult(
            image = drawable.toBitmap(size, size, Bitmap.Config.ARGB_8888).asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val context: Context, private val packs: SystemIconPacks) : Fetcher.Factory<IconRequest> {
        override fun create(data: IconRequest, options: Options, imageLoader: ImageLoader): Fetcher? = when (data) {
            is IconRequest.System -> IconFetcher(
                {
                    runCatching { context.packageManager.getActivityIcon(data.component.toComponentName()) }
                        .getOrNull()
                },
                options,
            )

            is IconRequest.Pack -> IconFetcher({ packs.drawable(data.packageName, data.drawable) }, options)
            is IconRequest.File -> null
        }
    }

    private companion object {
        const val DEFAULT_PX = 144
    }
}
