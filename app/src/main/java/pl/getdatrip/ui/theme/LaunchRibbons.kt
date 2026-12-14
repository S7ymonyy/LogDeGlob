package pl.getdatrip.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathNode
import pl.getdatrip.AppAccent
import kotlin.math.sin

// The two edges of a ribbon are parallel cubics in the launcher XML. Bind the
// moving edge to its actual control points so that the last frame fits exactly.
internal class RibbonEdge private constructor(
    private val start: PathNode.MoveTo,
    private val curve: PathNode.CurveTo,
    private val thickness: Float,
) {
    companion object {
        fun read(nodes: List<PathNode>): RibbonEdge? {
            val start = nodes.getOrNull(0) as? PathNode.MoveTo ?: return null
            val curve = nodes.getOrNull(1) as? PathNode.CurveTo ?: return null
            val bottom = nodes.getOrNull(2) as? PathNode.LineTo ?: return null
            return RibbonEdge(start, curve, bottom.y - curve.y3)
        }
    }

    // Subdivide the curve at the moving tip. This draws a rounded leading
    // edge even when a frame is skipped, without measuring any paths.
    fun trace(path: Path, reach: Float, i: Int, time: Float, fold: Float, advance: Float): Offset {
        // Stagger the leading edges, not the curves. A common moving spine
        // keeps the ribbons parallel while they sweep in and fold into the tile.
        val phase = time * 8.6f
        val base = 54f + (i - 1) * 14f
        val depth = 11f - i * 2.45f
        val width = depth + (thickness - depth) * fold
        val a = lerp(Offset(54f - reach, base + 48f + 12f * sin(phase)), Offset(start.x, start.y), fold)
        val b = lerp(Offset(54f - .33f * reach, base - 34f + 29f * sin(phase - 1.5f)), Offset(curve.x1, curve.y1), fold)
        val c = lerp(Offset(54f + .33f * reach, base + 39f + 30f * sin(phase - 3.2f)), Offset(curve.x2, curve.y2), fold)
        val d = lerp(Offset(54f + reach, base - 54f + 14f * sin(phase - 4.8f)), Offset(curve.x3, curve.y3), fold)

        val ab = lerp(a, b, advance)
        val bc = lerp(b, c, advance)
        val cd = lerp(c, d, advance)
        val abc = lerp(ab, bc, advance)
        val tip = lerp(abc, lerp(bc, cd, advance), advance)
        val cap = (1f - fold) * width * .65f
        val dy = cap * ((tip.y - abc.y) / (tip.x - abc.x).coerceAtLeast(.01f)).coerceIn(-1f, 1f)
        path.reset()
        path.moveTo(a.x, a.y)
        path.cubicTo(ab.x, ab.y, abc.x, abc.y, tip.x, tip.y)
        path.cubicTo(tip.x + cap, tip.y + dy, tip.x + cap, tip.y + width + dy, tip.x, tip.y + width)
        path.cubicTo(abc.x, abc.y + width, ab.x, ab.y + width, a.x, a.y + width)
        path.cubicTo(a.x - cap, a.y + width, a.x - cap, a.y, a.x, a.y)
        path.close()

        // The glint follows the upper ribbon, then lifts out to become the
        // selected icon's star (or the golden dot on the wireframe globe).
        val u = minOf(advance, .80f * smooth(.005f, .30f, time))
        val v = 1f - u
        return a * (v * v * v) + b * (3f * u * v * v) + c * (3f * u * u * v) +
            d * (u * u * u) + Offset(0f, width * .36f)
    }
}

internal class LaunchRibbons(
    private val bands: List<IconLayer>,
    accent: AppAccent,
    dark: Boolean,
    private val reach: Float,
) {
    private val path = Path()
    private val tints = bands.mapIndexed { i, band ->
        val tint = lerp(accent.color, band.fill, .38f)
        val shade = lerp(accent.container, band.fill, .52f)
        val light = lerp(tint, Color.White, if (dark) .77f else .40f)
        Brush.linearGradient(
            0f to shade, .30f to tint, .56f to light, .74f to tint, 1f to shade,
            start = Offset(54f - reach + i * 18f, 100f),
            end = Offset(54f + reach - i * 22f, 6f),
        )
    }

    fun draw(scope: DrawScope, time: Float): Offset = with(scope) {
        var glint = Offset(54f, 49f)
        for (i in bands.indices) {
            val band = bands[i]
            val local = time - i * .028f
            if (local <= 0f) continue
            val fold = smooth(.275f, .60f, time)
            val edge = band.ribbon
            if (fold >= 1f || edge == null) {
                band.paint(scope, smooth(.28f, .55f, local))
                continue
            }
            val spot = edge.trace(path, reach, i, time, fold, smooth(0f, .295f, local))
            if (i == 0) glint = spot
            // Only cross-fade the paint. The moving path itself is continuous.
            val tint = smooth(.20f, 1f, fold)
            if (tint > 0f) drawPath(path, band.fill, alpha = tint)
            drawPath(path, tints[i], alpha = (1f - tint) * smooth(0f, .065f, local))
        }
        glint
    }
}
