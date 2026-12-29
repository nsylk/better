package dev.better.core.design.icon

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.LocalContentColor
import dev.better.core.design.theme.BetterTheme

/** Фигура на сетке 24 × 24: контур толщиной [strokeWidth] или заливка, если толщины нет. */
internal class IconShape(val strokeWidth: Float?, val pathData: String)

internal fun stroke(width: Float, d: String) = IconShape(width, d)

internal fun fill(d: String) = IconShape(null, d)

/** Набор иконок темы. Векторы собираются при первом обращении и дальше живут в памяти. */
class IconSet internal constructor(private val shapes: Map<BetterIcon, List<IconShape>>) {

    private val cache = HashMap<BetterIcon, ImageVector>()

    operator fun get(icon: BetterIcon): ImageVector = synchronized(cache) {
        cache.getOrPut(icon) { build(icon.fileName, shapes.getValue(icon)) }
    }

    private fun build(name: String, shapes: List<IconShape>): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        val black = SolidColor(Color.Black)
        shapes.forEach { shape ->
            val nodes = addPathNodes(shape.pathData)
            if (shape.strokeWidth == null) {
                builder.addPath(nodes, fill = black, pathFillType = PathFillType.EvenOdd)
            } else {
                builder.addPath(
                    nodes,
                    stroke = black,
                    strokeLineWidth = shape.strokeWidth,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }
        return builder.build()
    }

    companion object {
        /** Контур 1.8. */
        val Rivian = IconSet(RivianIcons)

        /** Заливка, контур 2.2. */
        val Hyper = IconSet(HyperIcons)
    }
}

/** Иконка текущей темы. [description] нужен, только если рядом нет подписи и она не часть кнопки. */
@Composable
fun Icon(
    icon: BetterIcon,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    description: String? = null,
) {
    Image(
        imageVector = BetterTheme.icons[icon],
        contentDescription = description,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}
