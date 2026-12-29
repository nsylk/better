package dev.better.core.shell

import android.content.ComponentName
import kotlinx.serialization.Serializable

/**
 * Компонент Android без зависимости от `android.content.ComponentName`.
 *
 * Хранится в настройках, подставляется в команды shell и проверяется при создании:
 * недопустимое имя не может дойти до командной строки.
 */
@Serializable
data class ComponentRef(val packageName: String, val className: String) {

    init {
        require(PackageNames.isValid(packageName)) { "Недопустимое имя пакета: $packageName" }
        require(CLASS_NAME.matches(className)) { "Недопустимое имя класса: $className" }
    }

    /** Полная запись `package/class`, как её понимает `am start -n`. */
    fun flatten(): String = "$packageName/$className"

    override fun toString(): String = flatten()

    companion object {
        private val CLASS_NAME = Regex("[A-Za-z_][A-Za-z0-9_$]*(\\.[A-Za-z_][A-Za-z0-9_$]*)*")

        /** Разбирает `package/class` и `package/.Class`. Возвращает `null` для любой другой записи. */
        fun parse(flat: String): ComponentRef? {
            val slash = flat.indexOf('/')
            if (slash <= 0 || slash == flat.lastIndex) return null
            val pkg = flat.substring(0, slash)
            val cls = flat.substring(slash + 1).let { if (it.startsWith('.')) pkg + it else it }
            return runCatching { ComponentRef(pkg, cls) }.getOrNull()
        }
    }
}

object PackageNames {
    private val PATTERN = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    private const val MAX_LENGTH = 255

    fun isValid(name: String): Boolean = name.length <= MAX_LENGTH && PATTERN.matches(name)
}

fun ComponentRef.toComponentName(): ComponentName = ComponentName(packageName, className)

fun ComponentName.toComponentRef(): ComponentRef = ComponentRef(packageName, className)
