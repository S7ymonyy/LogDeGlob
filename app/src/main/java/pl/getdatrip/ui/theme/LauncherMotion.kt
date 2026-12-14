package pl.getdatrip.ui.theme

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import org.xmlpull.v1.XmlPullParser
import pl.getdatrip.AppAccent
import pl.getdatrip.GlobeIcon
import kotlin.math.PI
import kotlin.math.sin

internal class IconLayer(
    val name: String,
    val path: Path,
    val fill: Color,
    private val line: Color,
    width: Float,
    val ribbon: RibbonEdge?,
) {
    val pivot = path.getBounds().center
    private val stroke = if (width > 0f) Stroke(width) else null

    fun paint(scope: DrawScope, alpha: Float = 1f) {
        if (alpha <= 0f) return
        if (fill.alpha > 0f) scope.drawPath(path, fill, alpha = alpha)
        if (stroke != null) scope.drawPath(path, line, alpha = alpha, style = stroke)
    }
}

@Composable
internal fun launcherArt(icon: GlobeIcon): List<IconLayer> {
    val resources = LocalContext.current.resources
    return remember(resources, icon) { loadArt(resources, icon) }
}

// Each layer has a semantic name so inserting an extra detail in a vector
// never changes which paths move together. All six use a 108 × 108 viewport.
private fun loadArt(resources: Resources, icon: GlobeIcon): List<IconLayer> {
    val keys = intArrayOf(
        android.R.attr.name, android.R.attr.pathData, android.R.attr.fillColor,
        android.R.attr.strokeColor, android.R.attr.strokeWidth,
    ).sortedArray()
    val result = ArrayList<IconLayer>()
    resources.getXml(icon.drawable).use { xml ->
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG || xml.name != "path") continue
            val attrs = resources.obtainAttributes(xml, keys)
            try {
                val name = attrs.getString(keys.indexOf(android.R.attr.name)).orEmpty()
                val data = attrs.getString(keys.indexOf(android.R.attr.pathData)) ?: continue
                val parser = PathParser().parsePathString(data)
                result.add(IconLayer(
                    name, parser.toPath(),
                    Color(attrs.getColor(keys.indexOf(android.R.attr.fillColor), 0)),
                    Color(attrs.getColor(keys.indexOf(android.R.attr.strokeColor), 0)),
                    attrs.getFloat(keys.indexOf(android.R.attr.strokeWidth), 0f),
                    if (name.startsWith("ribbon")) RibbonEdge.read(parser.toNodes()) else null,
                ))
            } finally {
                attrs.recycle()
            }
        }
    }
    return result
}

private val iconCenter = Offset(54f, 54f)
private fun arch(value: Float) = sin(value * PI.toFloat()).coerceAtLeast(0f)

// All of the artwork below is drawn in the launcher's own coordinate space.
// Only the time changes per frame. The shop and the cold start use this scene.
internal class LauncherScene(
    layers: List<IconLayer>,
    accent: AppAccent,
    canvas: Color,
    dark: Boolean,
    private val orbit: Boolean,
    private val lightweight: Boolean,
    private val origin: Offset,
    radius: Float,
) {
    private val unit = radius / 54f
    private val tile = layers.first { it.name == "tile" }
    private val bands = layers.filter { it.name.startsWith("ribbon") }
    private val body = layers.first { it.name == "globe" || it.name == "pin" }
    private val spark = layers.first { it.name == "spark" }
    private val details = layers.filter { it !== tile && it !== body && it !== spark && it !in bands }
    private val ribbons = if (orbit) null else LaunchRibbons(bands, accent, dark, origin.x / unit + 18f)
    private val orbitInk = lerp(accent.color, if (dark) Color.White else accent.container, if (dark) .24f else .47f)
    private val track = if (orbit) LaunchOrbit(orbitInk, spark.fill, lightweight) else null
    private val sky = lerp(accent.color, bands[1].fill, .35f)
    private val wash = if (canvas == Color.Black) null else Brush.radialGradient(
        0f to lerp(canvas, sky, if (dark) .24f else .31f),
        .56f to lerp(canvas, sky, if (dark) .075f else .10f),
        1f to canvas, center = origin, radius = radius * 3.65f,
    )

    fun draw(scope: DrawScope, time: Float) = with(scope) {
        if (wash != null) drawRect(wash) else drawRect(Color.Black)
        withTransform({
            translate(origin.x - 54f * unit, origin.y - 54f * unit)
            scale(unit, unit, Offset.Zero)
        }) {
            val satellite = track?.advance(time)
            track?.paint(scope, time, near = false)
            if (satellite != null && !track.inFront) drawSpark(satellite, time)
            val seat = smooth(.22f, .55f, time)
            if (seat > 0f) {
                val zoom = .52f + .48f * seat + .064f * arch(seat)
                val opacity = smooth(.22f, .42f, time)
                scale(zoom, iconCenter) {
                    tile.paint(scope, opacity)
                    if (orbit) for (band in bands) band.paint(scope, opacity)
                }
            }
            val spot = ribbons?.draw(scope, time) ?: checkNotNull(satellite)
            if (time > .315f) drawSymbol(time)
            track?.paint(scope, time, near = true)
            if (track == null || track.inFront) drawSpark(spot, time)
        }
    }

    private fun DrawScope.drawSymbol(time: Float) {
        val appear = smooth(.315f, .59f, time)
        val alpha = smooth(.315f, .445f, time)
        if (body.name == "pin") {
            val bounce = arch(appear)
            translate(top = -35f * (1f - appear) + 7f * bounce) {
                scale(1f + .06f * bounce, 1f - .07f * bounce, Offset(54f, 86f)) {
                    body.paint(this, alpha)
                    for (detail in details) detail.paint(this, alpha)
                }
            }
        } else {
            scale(.48f + .52f * appear + .058f * arch(appear), iconCenter) {
                body.paint(this, alpha)
                if (time >= .70f) {
                    for (detail in details) detail.paint(this)
                } else {
                    // Waves, continents and the rising sun stay inside the globe.
                    clipPath(body.path) {
                        for (detail in details) drawDetail(detail, time)
                    }
                }
            }
        }
    }

    private fun DrawScope.drawDetail(layer: IconLayer, time: Float) {
        val delayed = layer.name == "foam" || layer.name == "tide" || layer.name == "satellite"
        val p = smooth(if (delayed) .45f else .37f, if (delayed) .70f else .64f, time)
        if (p <= 0f) return
        val remaining = 1f - p
        val alpha = (p * 3f).coerceAtMost(1f)
        when (layer.name) {
            "grid" -> rotate(-88f * remaining, iconCenter) { layer.paint(this, alpha) }
            "land" -> scale(1f - .52f * remaining, Offset(54f, 77f)) { layer.paint(this, alpha) }
            "sun" -> translate(top = 22f * remaining) { layer.paint(this, alpha) }
            "satellite" -> scale(p + .30f * arch(p), layer.pivot) { layer.paint(this, alpha) }
            "wave", "foam", "hills", "tide" -> {
                val side = if (delayed) 1f else -1f
                translate(side * 20f * remaining, 13f * remaining - 3f * arch(p)) { layer.paint(this, alpha) }
            }
            else -> layer.paint(this, alpha)
        }
    }

    private fun DrawScope.drawSpark(spot: Offset, time: Float) {
        val alpha = if (orbit) smooth(0f, .07f, time) else smooth(.025f, .095f, time)
        if (alpha <= 0f) return
        val flight = if (orbit) smooth(.50f, .705f, time) else smooth(.295f, .60f, time)
        val target = spark.pivot
        val position = lerp(spot, target, flight) - Offset(0f, (if (orbit) 13f else 20f) * arch(flight))
        val pop = smooth(if (orbit) .55f else .455f, .755f, time)
        val scale = .32f + .68f * pop + .42f * arch(pop)
        if (pop < 1f) {
            val tail = alpha * (1f - pop)
            if (!lightweight) {
                drawCircle(spark.fill, 12f + 7f * pop, position, alpha = .095f * tail)
                drawCircle(spark.fill, 7f + 6f * pop, position, alpha = .19f * tail)
            }
            drawCircle(spark.fill, 3.2f, position, alpha = tail)
        }
        withTransform({
            translate(position.x - target.x, position.y - target.y)
            rotate(-155f * (1f - pop), target)
            scale(scale, scale, target)
        }) { spark.paint(this, alpha) }
    }
}
