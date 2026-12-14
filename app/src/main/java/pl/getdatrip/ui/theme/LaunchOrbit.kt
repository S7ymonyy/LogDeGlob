package pl.getdatrip.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The arc and the travelling light use exactly the same projected ellipse.
// Drawing the halves on opposite sides of the symbol gives it depth.
internal class LaunchOrbit(private val ink: Color, private val light: Color, private val lite: Boolean) {
    private val orbitCenter = Offset(54f, 54f)
    private val tilt = -25f
    private val tiltCos = cos(tilt * PI / 180).toFloat()
    private val tiltSin = sin(tilt * PI / 180).toFloat()
    private val rim = Stroke(1.05f, cap = StrokeCap.Round)
    private val tracks = List(if (lite) 4 else 8) { i -> Stroke(2.65f - i * (if (lite) .52f else .26f), cap = StrokeCap.Round) }
    private val comet = lerp(ink, light, .76f)
    private val path = Path()
    private var rx = 0f
    private var ry = 0f
    private var angle = 0f
    private var alpha = 0f
    private var front = false
    val inFront get() = front

    fun advance(t: Float): Offset {
        val orbit = smooth(-.105f, .52f, t)
        val tighten = smooth(.065f, .56f, t)
        rx = 96f - 35f * tighten
        ry = 37f - 13f * tighten
        // Ease the tip to a stop on the high side, then hand it to the star.
        angle = -542f * (1f - orbit)
        alpha = smooth(0f, .115f, t) * (1f - smooth(.41f, .615f, t))
        val radians = angle * (PI / 180.0).toFloat()
        val x = rx * cos(radians)
        val y = ry * sin(radians)
        front = y >= 0f || t >= .52f
        return orbitCenter + Offset(x * tiltCos - y * tiltSin, x * tiltSin + y * tiltCos)
    }

    fun paint(scope: DrawScope, t: Float, near: Boolean) = with(scope) {
        if (alpha <= 0f) return@with
        val topLeft = Offset(54f - rx, 54f - ry)
        val box = Size(2f * rx, 2f * ry)
        rotate(tilt, orbitCenter) {
            drawArc(ink, if (near) 0f else 180f, 180f, false, topLeft, box,
                alpha = alpha * (if (near) .81f else .41f), style = rim)
            // Split the tapered tail where it crosses the horizon.
            val segment = 112f / tracks.size
            for (i in tracks.indices) {
                val end = angle - i * segment
                val start = end - segment
                val strength = (1f - i.toFloat() / tracks.size) * alpha
                val half = kotlin.math.floor(start / 180f).toInt()
                val cut = minOf(end, (half + 1) * 180f)
                val first = (half % 2 == 0) == near
                val from = if (first) start else cut
                val to = if (first) cut else end
                if (to > from) drawArc(comet, from, to - from, false, topLeft, box,
                    alpha = strength, style = tracks[i])
            }
        }
        if (!near && t < .425f) {
            val p = smooth(0f, .32f, t)
            val radius = 8f + 25f * p
            val weight = alpha * (1f - smooth(.24f, .425f, t))
            drawCircle(ink, radius, orbitCenter, alpha = .12f * weight)
            rotate(-52f + 51f * p, orbitCenter) {
                drawGlobe(path, orbitCenter, radius, ink, weight, satellite = false)
            }
        }
    }
}
