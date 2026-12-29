package dev.better.launcher.pages

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import dev.better.core.design.theme.BetterColors
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.vehicle.model.Opening
import dev.better.core.vehicle.model.Wheel

/** Что нарисовать на силуэте: только отклонения от нормы. */
@Immutable
data class CarPicture(
    val open: Set<Opening> = emptySet(),
    val openWindows: Set<Wheel> = emptySet(),
    val warnedWheels: Set<Wheel> = emptySet(),
)

/** Контуры из `design/car/silhouette.json`: начало в центре носа, y к корме, длина кузова 381. */
object CarOutline {
    const val AXLE_FRONT = 78f
    const val AXLE_REAR = 300f
    const val CABIN_TEXT = 214f

    const val DOOR_ANGLE = 52f
    const val DOOR_THICKNESS = 11f
    const val HINGE_X = 72f

    internal fun path(data: String): Path = PathParser().parsePathString(data).toPath()

    internal val body = path(
        "M0 2C28 2 48 5 58 16C68 27 73 48 74 78C74.5 100 72 118 72 140V250C72 270 75 285 75 305" +
            "C75 338 71 358 60 369C48 379 26 381 0 381C-26 381 -48 379 -60 369C-71 358 -75 338 -75 305" +
            "C-75 285 -72 270 -72 250V140C-72 118 -74.5 100 -74 78C-73 48 -68 27 -58 16C-48 5 -28 2 0 2Z",
    )
    internal val mirrors = path(
        "M-70 128C-78 124 -90 124 -93 130C-94 135 -88 138 -70 139ZM70 128C78 124 90 124 93 130C94 135 88 138 70 139Z",
    )
    internal val headlights = path("M-60 24C-54 17 -44 13 -34 12M60 24C54 17 44 13 34 12")
    internal val taillights = path("M-58 364C-40 373 40 373 58 364")
    internal val hood = path("M-52 30C-30 22 30 22 52 30L57 104C36 94 -36 94 -57 104Z")
    internal val hoodEdge = path("M-57 104C-36 94 36 94 57 104")
    internal val windshield = path("M-59 116C-36 104 36 104 59 116L49 156C30 149 -30 149 -49 156Z")
    internal val roof = path("M-46 164C-28 158 28 158 46 164L47 268C28 273 -28 273 -47 268Z")
    internal val rearGlass = path("M-48 280C-28 285 28 285 48 280L54 312C32 321 -32 321 -54 312Z")
    internal val frontWindow = path("M-65 130L-54 162V207H-65Z")
    internal val rearWindow = path("M-65 213H-54V262L-65 280Z")
    internal val seams = path(
        "M-73 122L-65 128M-72 210H-65M-73 284L-65 280M73 122L65 128M72 210H65M73 284L65 280",
    )
    internal val tailgateSeam = path("M-58 330C-32 339 32 339 58 330")
    internal val tailgateOpen = path("M-56 330C-30 338 30 338 56 330L60 392C40 408 -40 408 -60 392Z")
    internal val tailgateGlass = path("M-44 350C-24 356 24 356 44 350L46 372C24 379 -24 379 -46 372Z")

    internal class Door(val y: Float, val length: Float)

    internal val frontDoor = Door(124f, 84f)
    internal val rearDoor = Door(212f, 72f)
}

private class CarColors(
    val line: Color,
    val thin: Color,
    val bodyTop: Color,
    val bodyBottom: Color,
    val glass: Color,
    val tyre: Color,
    val headlight: Color,
    val taillight: Color,
)

private fun carColors(colors: BetterColors, family: ThemeFamily): CarColors {
    val hyper = family == ThemeFamily.HYPEROS
    return if (colors.isLight) {
        val line = Color(0xFF141820).copy(alpha = 0.62f)
        CarColors(
            line = line,
            thin = Color(0xFF141820).copy(alpha = 0.30f),
            bodyTop = Color.White,
            bodyBottom = Color(if (hyper) 0xFFC9D3E2 else 0xFFCFD1CB),
            glass = Color(if (hyper) 0xFF5C6B86 else 0xFF5B6068),
            tyre = Color(0xFF1C2028),
            headlight = line,
            taillight = Color(0xFFC2412E),
        )
    } else {
        CarColors(
            line = Color.White.copy(alpha = 0.60f),
            thin = Color.White.copy(alpha = 0.28f),
            bodyTop = Color(if (hyper) 0xFF46536E else 0xFF3A3E45),
            bodyBottom = Color(if (hyper) 0xFF1E2638 else 0xFF17191D),
            glass = Color(if (hyper) 0xFF0C111C else 0xFF0B0C0E),
            tyre = Color(if (hyper) 0xFF66728C else 0xFF6E737C),
            headlight = colors.ink,
            taillight = Color(0xFFFF6A5A),
        )
    }
}

/**
 * Машина сверху. Рисуется по центру ширины, нос у верхнего края.
 *
 * @param unit размер одной единицы контура в dp
 */
@Composable
fun CarSilhouette(picture: CarPicture, unit: Float, modifier: Modifier = Modifier) {
    val theme = BetterTheme.colors
    val family = BetterTheme.family
    val doors = Opening.entries.associateWith { opening ->
        animateFloatAsState(if (opening in picture.open) 1f else 0f, tween(DOOR_MS), label = opening.name)
    }
    Canvas(modifier) {
        val colors = carColors(theme, family)
        val factor = unit * density
        withTransform({
            translate(size.width / 2, 0f)
            scale(factor, factor, Offset.Zero)
        }) {
            drawCar(colors, theme, picture) { doors.getValue(it).value }
        }
    }
}

private const val DOOR_MS = 200

private fun DrawScope.drawCar(
    colors: CarColors,
    theme: BetterColors,
    picture: CarPicture,
    openness: (Opening) -> Float,
) = with(CarOutline) {
    wheelSlots.forEach { (wheel, corner) ->
        drawRoundRect(
            if (wheel in picture.warnedWheels) theme.warn else colors.tyre,
            corner,
            Size(16f, 56f),
            CornerRadius(6f),
        )
    }
    drawPath(mirrors, colors.bodyBottom)
    drawPath(mirrors, colors.line, style = Stroke(1.6f))
    drawPath(body, Brush.verticalGradient(listOf(colors.bodyTop, colors.bodyBottom), 2f, 381f))
    drawPath(body, colors.line, style = Stroke(2f))
    drawPath(headlights, colors.headlight, style = Stroke(3.4f, cap = StrokeCap.Round))
    drawPath(taillights, colors.taillight, style = Stroke(3.4f, cap = StrokeCap.Round))

    val hoodOpen = openness(Opening.HOOD)
    if (hoodOpen > 0f) {
        drawPath(hood, theme.warn, alpha = hoodOpen)
        drawPath(hoodEdge, colors.bodyBottom, alpha = hoodOpen, style = Stroke(5f))
    } else {
        drawPath(hood, colors.thin, style = Stroke(1.6f))
    }
    drawPath(windshield, colors.glass)
    drawPath(roof, colors.thin, style = Stroke(1.6f))
    drawPath(rearGlass, colors.glass)

    fun window(wheel: Wheel) = if (wheel in picture.openWindows) theme.warn else colors.glass
    drawPath(frontWindow, window(Wheel.FRONT_LEFT))
    drawPath(rearWindow, window(Wheel.REAR_LEFT))
    scale(-1f, 1f, Offset.Zero) {
        drawPath(frontWindow, window(Wheel.FRONT_RIGHT))
        drawPath(rearWindow, window(Wheel.REAR_RIGHT))
    }
    drawPath(seams, colors.line, style = Stroke(1.6f))

    door(frontDoor, openness(Opening.FRONT_LEFT), theme)
    door(rearDoor, openness(Opening.REAR_LEFT), theme)
    scale(-1f, 1f, Offset.Zero) {
        door(frontDoor, openness(Opening.FRONT_RIGHT), theme)
        door(rearDoor, openness(Opening.REAR_RIGHT), theme)
    }

    val trunk = openness(Opening.TRUNK)
    if (trunk > 0f) {
        drawPath(tailgateOpen, theme.warn, alpha = trunk)
        drawPath(tailgateOpen, theme.background, alpha = trunk, style = Stroke(3f))
        drawPath(tailgateGlass, colors.glass, alpha = 0.55f * trunk)
    } else {
        drawPath(tailgateSeam, colors.thin, style = Stroke(1.6f))
    }
}

private val wheelSlots = listOf(
    Wheel.FRONT_LEFT to Offset(-82f, 50f),
    Wheel.FRONT_RIGHT to Offset(66f, 50f),
    Wheel.REAR_LEFT to Offset(-82f, 272f),
    Wheel.REAR_RIGHT to Offset(66f, 272f),
)

/** Левая дверь: петля спереди, створка уходит наружу. Правая — её отражение. */
private fun DrawScope.door(door: CarOutline.Door, open: Float, theme: BetterColors) {
    if (open <= 0f) return
    val hinge = Offset(-CarOutline.HINGE_X, door.y)
    drawLine(theme.background, hinge, Offset(hinge.x, door.y + door.length), 6f)
    rotate(CarOutline.DOOR_ANGLE * open, hinge) {
        drawRoundRect(
            theme.warn,
            Offset(hinge.x - CarOutline.DOOR_THICKNESS, door.y),
            Size(CarOutline.DOOR_THICKNESS, door.length),
            CornerRadius(5f),
        )
    }
}
