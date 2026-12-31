package dev.better.core.data.debug

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.better.core.data.BackendServices
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotSurfaceView
import dev.better.core.pip.SlotsConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Слоты без интерфейса лаунчера: две поверхности и строка состояния. Нужен, чтобы проверять
 * движок отдельно от экрана, на эмуляторе и на машине. В релизную сборку не входит.
 */
class SlotDebugActivity : Activity() {

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val backend by lazy { checkNotNull(BackendServices.active) }
    private lateinit var row: LinearLayout
    private lateinit var status: TextView
    private val views = mutableMapOf<SlotId, View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Каркаса здесь нет, ждать нечего: без этого службы собрались бы только через 30 с.
        backend.onFirstFrame()
        val density = resources.displayMetrics.density
        status = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 12f
        }
        row = LinearLayout(this).apply { setPadding((72 * density).toInt(), 0, 0, 0) }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.BLACK)
                addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (32 * density).toInt()))
                addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            },
        )
        SlotId.entries.forEach { slot ->
            val surface = SlotSurfaceView(this).apply { bind(backend.slots, slot) }
            views[slot] = FrameLayout(this).apply { addView(surface) }
        }
        combine(backend.slots.config, backend.slots.expanded) { config, expanded -> config to expanded }
            .onEach { (config, expanded) -> arrange(config, expanded) }
            .launchIn(scope)
        // Подписка на машину нужна и здесь: без неё показания не читаются.
        combine(backend.shell.state, backend.slots.states, backend.vehicle.state) { shell, slots, car ->
            "$shell   $slots\n${car.battery}  ${car.drive}"
        }
            .onEach { status.text = it }
            .launchIn(scope)
    }

    /** Меняет ширину и порядок, не пересоздавая поверхности: так же должен делать настоящий экран. */
    private fun arrange(config: SlotsConfig, expanded: SlotId?) {
        val gap = (12 * resources.displayMetrics.density).toInt()
        if (row.childCount == 0 || row.indexOfChild(views[config.layout.first]) != 0) {
            row.removeAllViews()
            config.layout.order.forEach { row.addView(views[it]) }
        }
        config.layout.order.forEach { slot ->
            val weight = when (expanded) {
                null -> config.layout.weightOf(slot).toFloat()
                slot -> 1f
                else -> 0f
            }
            views.getValue(slot).apply {
                visibility = if (weight > 0f) View.VISIBLE else View.GONE
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply {
                    marginEnd = gap
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        backend.slots.onHostVisibilityChanged(true)
    }

    override fun onStop() {
        backend.slots.onHostVisibilityChanged(false)
        super.onStop()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
