package dev.better.core.data.access

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.io.File

/** Другие домашние экраны видны благодаря `queries` в манифесте: без них система называла бы только better. */
internal class SystemHomeStatus(private val context: Context) : HomeStatus {

    private val roles = context.getSystemService(RoleManager::class.java)
    private val memory = HomeMemory(File(context.filesDir, "home/assigned"))

    override val isAssigned: Boolean
        get() = memory.isAssigned(
            isRoleHeld = roles?.isRoleHeld(RoleManager.ROLE_HOME) == true,
            home = resolvedHome(),
            own = context.packageName,
        )

    override val isBound: Boolean get() = resolvedHome() == context.packageName

    /** Пакет, который откроет кнопка «Домой», или [HomeMemory.CHOOSER]. */
    fun resolvedHome(): String? = context.packageManager
        .resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        ?.activityInfo?.packageName
}
