package dev.better.core.data.access

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** Другие домашние экраны видны благодаря `queries` в манифесте: без них система называла бы только better. */
internal class SystemHomeStatus(private val context: Context) : HomeStatus {

    private val roles = context.getSystemService(RoleManager::class.java)

    override val isAssigned: Boolean get() = roles?.isRoleHeld(RoleManager.ROLE_HOME) == true

    override val isBound: Boolean get() = resolvedHome() == context.packageName

    /** Пакет, который откроет кнопка «Домой». `android` означает выбор из нескольких экранов. */
    fun resolvedHome(): String? = context.packageManager
        .resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        ?.activityInfo?.packageName
}
