package dev.better.core.pip.helper

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Parcel

/** Задача верхнего уровня: на Android 12 это root task, на 10 и 11 — стек. */
internal data class RootTask(
    val id: Int,
    val displayId: Int,
    /** Пакеты нижнего и верхнего экрана задачи: поверх приложения бывает системный запрос разрешения. */
    val packages: Set<String>,
    val taskIds: List<Int>,
    /**
     * В задаче есть хотя бы один экран. После гибели лаунчера система разрушает содержимое его дисплеев,
     * и на какое-то время остаётся пустая задача: перенести её можно, но показывать в ней нечего.
     */
    val hasScreens: Boolean = true,
    /** Задачу видно: её не закрывает другая задача того же дисплея. */
    val isVisible: Boolean = true,
)

internal interface SystemTasks {
    fun list(): List<RootTask>
    fun moveToDisplay(task: RootTask, displayId: Int)
    fun remove(task: RootTask)

    /** [onChange] приходит из потоков Binder при любом изменении списка задач. */
    fun observe(onChange: () -> Unit)
}

/**
 * Скрытые вызовы `IActivityTaskManager`. Работает только в процессе под UID shell:
 * у него есть нужные разрешения и нет ограничений на скрытые API.
 */
@SuppressLint("PrivateApi", "BlockedPrivateApi")
internal class ReflectiveSystemTasks : SystemTasks {

    private val api = Class.forName("android.app.IActivityTaskManager")
    private val service: Any = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
        ?: error("Служба activity_task недоступна")

    private val int = Int::class.javaPrimitiveType

    /** Android 12 переименовал стеки в корневые задачи. */
    private val hasRootTasks = api.methods.any { it.name == "getAllRootTaskInfos" }
    private val listMethod = api.getMethod(if (hasRootTasks) "getAllRootTaskInfos" else "getAllStackInfos")
    private val moveMethod =
        api.getMethod(if (hasRootTasks) "moveRootTaskToDisplay" else "moveStackToDisplay", int, int)
    private val removeMethod = api.getMethod("removeTask", int)

    override fun list(): List<RootTask> =
        (listMethod.invoke(service) as List<*>).filterNotNull().map { if (hasRootTasks) rootTask(it) else stack(it) }

    private fun rootTask(info: Any) = RootTask(
        id = info.int("taskId"),
        displayId = info.int("displayId"),
        packages = setOfNotNull(
            (info.field("baseActivity") as? ComponentName)?.packageName,
            (info.field("topActivity") as? ComponentName)?.packageName,
            (info.field("baseIntent") as? Intent)?.component?.packageName,
        ),
        taskIds = listOf(info.int("taskId")),
        hasScreens = info.field("topActivity") != null,
        isVisible = isVisible(info),
    )

    private fun stack(info: Any) = RootTask(
        id = info.int("stackId"),
        displayId = info.int("displayId"),
        packages = buildSet {
            (info.field("topActivity") as? ComponentName)?.let { add(it.packageName) }
            (info.field("taskNames") as? Array<*>)?.forEach { name ->
                (name as? String)?.let(ComponentName::unflattenFromString)?.let { add(it.packageName) }
            }
        },
        taskIds = (info.field("taskIds") as? IntArray)?.toList().orEmpty(),
        hasScreens = info.field("topActivity") != null,
        isVisible = isVisible(info),
    )

    /** Поле вспомогательное: если прошивка его убрала, слоты обязаны работать и без него. */
    private fun isVisible(info: Any): Boolean = try {
        info.field("visible") as? Boolean ?: true
    } catch (_: NoSuchFieldException) {
        true
    }

    override fun moveToDisplay(task: RootTask, displayId: Int) {
        moveMethod.invoke(service, task.id, displayId)
    }

    override fun remove(task: RootTask) = task.taskIds.forEach { removeMethod.invoke(service, it) }

    override fun observe(onChange: () -> Unit) {
        val listenerApi = Class.forName(LISTENER)
        val binder = object : Binder() {
            // Содержимое события не нужно: после любого список задач читается заново.
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code == INTERFACE_TRANSACTION) {
                    reply?.writeString(LISTENER)
                    return true
                }
                data.enforceInterface(LISTENER)
                onChange()
                return true
            }
        }
        val listener = Class.forName("$LISTENER\$Stub").getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)
        // Ссылка на binder обязана жить, иначе система снимет слушателя.
        keepAlive = binder
        api.getMethod("registerTaskStackListener", listenerApi).invoke(service, listener)
    }

    private var keepAlive: Binder? = null

    private fun Any.field(name: String): Any? = javaClass.getField(name).get(this)
    private fun Any.int(name: String): Int = javaClass.getField(name).getInt(this)

    private companion object {
        const val LISTENER = "android.app.ITaskStackListener"
    }
}
