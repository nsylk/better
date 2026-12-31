package dev.better.core.data.access

import android.util.Log
import java.io.File
import java.io.IOException

/**
 * Помнит, что владелец назначил better домашним экраном.
 *
 * Android 12 после сбоя снимает только кнопку, роль остаётся. Android 11 снимает и роль, и по ней
 * уже не понять, кто это сделал. Подсказывает то, что открывает кнопка: системный выбор означает,
 * что экран не назначен никому, то есть снят системой. Другой экран означает выбор владельца.
 */
internal class HomeMemory(private val mark: File) {

    private var isRemembered: Boolean? = null

    /** [home] — пакет, который открывает кнопка «Домой». Спрашивают из разных потоков. */
    @Synchronized
    fun isAssigned(isRoleHeld: Boolean, home: String?, own: String): Boolean {
        when {
            isRoleHeld -> remember(true)
            home != null && home != CHOOSER && home != own -> remember(false)
        }
        return remembered()
    }

    private fun remembered(): Boolean = isRemembered ?: mark.exists().also { isRemembered = it }

    private fun remember(value: Boolean) {
        if (remembered() == value) return
        isRemembered = value
        try {
            mark.parentFile?.mkdirs()
            if (value) mark.createNewFile() else mark.delete()
        } catch (error: IOException) {
            Log.w("BetterAccess", "Назначение домашнего экрана не записано", error)
        }
    }

    companion object {
        /** Так система называет выбор из нескольких экранов. */
        const val CHOOSER = "android"
    }
}
