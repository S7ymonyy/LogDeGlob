package pl.getdatrip.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.getdatrip.AppAccent
import pl.getdatrip.R
import pl.getdatrip.GlobeIcon

private const val CircleHandle = 0.5522848f

private val globeLines = listOf(
    meridian(-1f),
    meridian(-0.49f),
    parallel(-1f),
    floatArrayOf(-1f, 0f, -0.68f, 0f, -0.33f, 0f, 0f, 0f, 0.33f, 0f, 0.68f, 0f, 1f, 0f),
    parallel(1f),
    meridian(0.49f),
    meridian(1f),
)

private fun meridian(width: Float) = floatArrayOf(
    0f, -1f, width * CircleHandle, -1f, width, -CircleHandle, width, 0f,
    width, CircleHandle, width * CircleHandle, 1f, 0f, 1f,
)

private fun parallel(side: Float) = floatArrayOf(
    -0.842f, 0.54f * side, -0.57f, 0.38f * side, -0.29f, 0.35f * side, 0f, 0.35f * side,
    0.29f, 0.35f * side, 0.57f, 0.38f * side, 0.842f, 0.54f * side,
)


@Composable
internal fun GlobeIntro(accent: AppAccent, icon: GlobeIcon, orbit: Boolean, onFinished: () -> Unit) {
    val layers = launcherArt(icon)
    val motion = LocalAppMotion.current
    val colors = GetDaTripDesign.colors
    val dark = GetDaTripDesign.darkTheme
    val progress = remember { Animatable(0f) }
    LaunchedEffect(motion.speed, motion.enabled) {
        if (motion.enabled) {
            val duration = motion.duration(if (motion.lightweight) 1900 else 2400).coerceIn(900, 4800)
            progress.animateTo(1f, tween(durationMillis = duration, easing = LinearEasing))
        }
        onFinished()
    }

    // Fade the completed artwork as one surface so the three stripes never
    // show through an opaque pin or continent while the list comes into view.
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}.graphicsLayer {
        alpha = 1f - smooth(.84f, 1f, progress.value)
    }) {
        val radius = minOf(maxWidth * .228f, maxHeight * .214f, 109.dp)
        val centerY = maxHeight * .42f
        val titleY = centerY + radius + minOf(22.dp, maxHeight * .04f)
        Spacer(Modifier.matchParentSize().drawWithCache {
            val scene = LauncherScene(
                layers, accent, colors.canvas, dark, orbit, motion.lightweight,
                Offset(size.width / 2f, centerY.toPx()), radius.toPx().coerceAtLeast(1f),
            )
            onDrawBehind { scene.draw(this, progress.value) }
        })
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp),
            color = colors.text,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = titleY).graphicsLayer {
                val visible = smooth(.52f, .74f, progress.value)
                translationY = 12.dp.toPx() * (1f - visible)
                scaleX = .955f + .045f * visible
                scaleY = scaleX
                alpha = visible
            },
        )
    }
}

internal fun DrawScope.drawGlobe(path: Path, center: Offset, radius: Float, color: Color, opacity: Float, satellite: Boolean = true) {
    val stroke = Stroke(radius * .032f, cap = StrokeCap.Round)
    for (line in globeLines) {
        fun x(i: Int) = center.x + line[i] * radius
        fun y(i: Int) = center.y + line[i] * radius
        path.reset()
        path.moveTo(x(0), y(1))
        path.cubicTo(x(2), y(3), x(4), y(5), x(6), y(7))
        path.cubicTo(x(8), y(9), x(10), y(11), x(12), y(13))
        drawPath(path, color, alpha = opacity, style = stroke)
    }
    if (satellite) drawCircle(color, radius * .12f, Offset(center.x + radius * .91f, center.y - radius * .97f), alpha = opacity)
}

internal fun smooth(start: Float, end: Float, value: Float): Float {
    val portion = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return portion * portion * (3f - 2f * portion)
}
