package dev.better.launcher.apps.icons

import android.content.Intent
import android.content.pm.PackageManager

/** Чем выбрать картинку: файлами или галереей. */
enum class ImageSource(private val action: String, val type: String) {
    DOCUMENTS(Intent.ACTION_OPEN_DOCUMENT, "*/*"),
    GALLERY(Intent.ACTION_GET_CONTENT, "image/*"),
    ;

    private val intent get() = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(type)

    companion object {
        /** `null`, если в системе нет ни того, ни другого. */
        fun available(packages: PackageManager): ImageSource? =
            entries.firstOrNull { it.intent.resolveActivity(packages) != null }
    }
}
