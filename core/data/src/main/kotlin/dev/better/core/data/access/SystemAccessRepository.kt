package dev.better.core.data.access

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import dev.better.core.data.media.MediaAccessService
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SystemAccessRepository(
    private val context: Context,
    private val shell: ShellCommandExecutor,
    /** Плеер и погода перечитывают источники, когда доступ появился. */
    private val onGranted: (AccessItem) -> Unit = {},
) : AccessRepository {

    private val listener = ComponentRef(context.packageName, MediaAccessService::class.java.name)

    private val roles = context.getSystemService(RoleManager::class.java)

    private val _state = MutableStateFlow(read())
    override val state: StateFlow<Map<AccessItem, Boolean>> = _state.asStateFlow()

    override fun refresh() {
        _state.value = read()
    }

    override suspend fun grant(item: AccessItem): Boolean {
        val command = when (item) {
            AccessItem.HOME -> ShellCommand.SetHomeActivity(ownHome() ?: return false)
            AccessItem.LOCATION -> ShellCommand.GrantPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            AccessItem.MEDIA -> ShellCommand.AllowNotificationListener(listener)
        }
        if (!shell.exec(command).isSuccess) return false
        // Успех команды ещё не доступ: решает то, что видит система, а она применяет его не сразу.
        repeat(CHECKS) {
            refresh()
            if (_state.value[item] == true) {
                onGranted(item)
                return true
            }
            delay(CHECK_EVERY_MS)
        }
        return false
    }

    private fun read(): Map<AccessItem, Boolean> = mapOf(
        // Не resolveActivity: на Android 12 он называет better, даже когда кнопка Home открывает другой экран.
        AccessItem.HOME to (roles?.isRoleHeld(RoleManager.ROLE_HOME) == true),
        AccessItem.LOCATION to (
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            ),
        AccessItem.MEDIA to Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            .orEmpty().split(':').any { ComponentRef.parse(it) == listener },
    )

    private fun ownHome(): ComponentRef? = context.packageManager
        .resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName),
            0,
        )
        ?.activityInfo?.let { ComponentRef(it.packageName, it.name) }

    private companion object {
        const val CHECKS = 20
        const val CHECK_EVERY_MS = 250L
    }
}
