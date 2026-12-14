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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.getdatrip.AppAccent
import pl.getdatrip.R
import pl.getdatrip.GlobeIcon
import kotlin.math.sin
import kotlin.math.cos
import androidx.compose.ui.geometry.isSpecified

private const val CircleHandle = 0.5522848f

// The seven ribbons resolve into the outline, meridians and parallels of our globe.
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

private val entryLines = globeLines.indices.map { index ->
    val lane = (index - 3) * 0.29f
    floatArrayOf(
        -5.2f, 1.66f + lane, -3.50f, 1.96f + lane, -2.95f, 0.08f + lane, -0.78f, 0.43f + lane,
        1.42f, 0.79f + lane, 2.26f, -1.73f + lane, 5.2f, -1.38f + lane,
    )
}

@Composable
internal fun GlobeBackdrop(accent: AppAccent, modifier: Modifier = Modifier, overlay:Boolean=false) {
    val motion = LocalAppMotion.current
    val dark = GetDaTripDesign.darkTheme
    val colors = GetDaTripDesign.colors
    val amoled = colors.canvas == Color.Black
    val phase=rememberRibbonPhase()
    val wave=LocalRefreshWave.current
    val movement = remember { Animatable(1f) }
    LaunchedEffect(accent, motion.enabled, motion.speed) {
        if (motion.enabled) {
            movement.snapTo(0f)
            movement.animateTo(1f, tween(motion.duration(780).coerceIn(300, 1800)))
        } else {
            movement.snapTo(1f)
        }
    }

    Spacer(modifier.drawWithCache {
        val path = Path()
        val reach = size.minDimension.coerceAtLeast(1f)
        val center = Offset(size.width * 0.87f, size.height * 0.60f)
        val radius = reach * 0.33f
        val glow = Brush.radialGradient(
            listOf(accent.color.copy(alpha = if (dark) 0.19f else 0.26f), Color.Transparent),
            center = center,
            radius = reach * 0.95f,
        )
        val tones = listOf(
            accent.color,
            accent.container,
            lerp(accent.color, Color.White, 0.45f),
            lerp(accent.color, colors.canvas, 0.26f),
            accent.color,
        )

        val ink = lerp(accent.color, colors.text, if (dark) 0.15f else 0.30f)
        val step = reach * .069f
        val ribbon = Stroke(step*.72f,cap=StrokeCap.Round)
        val edge = Stroke(1.05.dp.toPx(),cap=StrokeCap.Round)
        onDrawBehind {
            val t=phase.floatValue
            val p=wave.progress.value
            val pulse=sin(p*3.141593f).coerceAtLeast(0f)
            val origin=wave.source.takeIf { it.isSpecified } ?: Offset(size.width*.88f,size.height*.8f)
            val drift = (1f - movement.value) * reach * .15f
            if (!amoled && !overlay) drawRect(glow,alpha=.86f+.12f*sin(t)+pulse*.02f)
            val height = minOf(size.height,reach*1.98f)
            val yBase=size.height*.51f+height*.18f
            tones.forEachIndexed { index, tone ->
                val theta=t+index*.36f
                val y=yBase+step*(index-1.6f)+drift
                val crest=pulse*reach*.17f
                val roll=p*6.283185f+index*.17f
                val a=reach*.125f*sin(theta)
                val b=reach*.13f*cos(theta)
                path.reset()
                path.moveTo(-step,y+.60f*a+crest*cos(roll+2.8f))
                path.cubicTo(size.width*.17f,y+height*.048f+b+crest*sin(roll+2.2f),
                    size.width*.32f,y-height*.16f+a+crest*sin(roll+1.6f),
                    size.width*.52f,y-height*.14f+.53f*b+crest*cos(roll+1.2f))
                path.cubicTo(size.width*.74f,y-height*.115f-a+crest*cos(roll+.7f),
                    size.width*.78f,y-height*.43f-b+crest*sin(roll+.3f),
                    size.width+step,y-height*.48f-.68f*a+crest*sin(roll))
                val opacity=(if (overlay) .085f else if (amoled) .095f else if(dark) .155f else .21f)
                drawPath(path,tone,alpha=opacity+(.16f*pulse),style=ribbon)
                if(index==0 || index==3) drawPath(path,ink,alpha=.09f+pulse*.26f,style=edge)
            }
            if (!overlay) {
                val pivot=Offset(center.x+sin(t)*reach*.03f,center.y+drift*.25f+cos(t)*reach*.042f)
                rotate(9f*sin(t)+pulse*18f,pivot) {
                    drawGlobe(path,pivot,radius*(1f+pulse*.08f),ink,if(dark) .19f else .14f)
                }
            }
            if(p<1f) {
                val distance=size.height.coerceAtLeast(size.width)*1.13f
                for(i in 0..1) {
                    val q=((p-.14f*i)/.86f).coerceIn(0f,1f)
                    val shine=(sin(q*3.141593f)*.37f).coerceIn(0f,1f)
                    drawCircle(accent.color,24.dp.toPx()+distance*q,origin,alpha=shine,style=Stroke((2+4*i).dp.toPx()))
                    if(i==0) drawCircle(accent.color,distance*q,origin,alpha=shine*.22f)
                }
            }
        }
    })
}

@Composable
internal fun GlobeIntro(accent: AppAccent, icon:GlobeIcon, orbit: Boolean, onFinished: () -> Unit) {
    val layers=launcherArt(icon)
    val motion = LocalAppMotion.current
    val colors = GetDaTripDesign.colors
    val dark = GetDaTripDesign.darkTheme
    val amoled = colors.canvas == Color.Black
    val progress = remember { Animatable(0f) }
    LaunchedEffect(motion.speed, motion.enabled) {
        val duration = motion.duration(if (motion.lightweight) 1900 else 2400).coerceIn(900, 4800)
        progress.animateTo(1f, tween(durationMillis = duration, easing = LinearEasing))
        onFinished()
    }

    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val globeRadius = minOf(minOf(maxWidth, maxHeight) * 0.216f, 103.dp)
        val centerY = maxHeight * 0.43f
        val titleY = centerY + globeRadius + 24.dp
        Spacer(Modifier.matchParentSize().drawWithCache {
            val center = Offset(size.width / 2f, centerY.toPx())
            val radius = globeRadius.toPx().coerceAtLeast(1f)
            val path = Path()
            val sky = lerp(colors.canvas, accent.color, if (dark) 0.19f else 0.24f)
            val wash = Brush.radialGradient(
                0f to sky,
                0.54f to lerp(colors.canvas, accent.color, if (dark) 0.07f else 0.11f),
                1f to colors.canvas,
                center = center,
                radius = size.minDimension.coerceAtLeast(1f) * 0.82f,
            )
            val ribbonTints = listOf(
                accent.color,
                lerp(accent.color, accent.container, 0.45f),
                lerp(accent.color, Color.White, 0.56f),
                lerp(accent.color, accent.container, 0.26f),
                lerp(accent.color, Color.White, 0.35f),
                lerp(accent.color, accent.container, 0.50f),
                lerp(accent.color, Color.White, 0.17f),
            )
            val brushes = ribbonTints.map { color ->
                Brush.linearGradient(
                    0f to lerp(color, accent.container, 0.57f),
                    0.46f to color,
                    0.72f to lerp(color, Color.White, if (dark) 0.38f else 0.30f),
                    1f to lerp(color, accent.container, 0.23f),
                    start = Offset(center.x - 2f * radius, center.y + radius),
                    end = Offset(center.x + 2f * radius, center.y - radius),
                )
            }
            val globeInk = lerp(accent.color, if (dark) Color.White else accent.container, if (dark) 0.24f else 0.47f)

            onDrawBehind {
                val time = progress.value
                val fade = 1f - smooth(0.83f, 1f, time)
                if (amoled) drawRect(Color.Black, alpha = fade) else drawRect(wash, alpha = fade)
                val reveal = smooth(0f, 0.15f, time) * fade * (1f-smooth(.39f,.64f,time))
                val drift = (1f - smooth(0.06f, 0.50f, time)) * radius * 0.46f
                val finishTone = smooth(0.66f, 0.83f, time)
                if (orbit) {
                    val settle = smooth(0.05f,0.57f,time)
                    rotate((1f-settle)*-260f,center) {
                        drawGlobe(path,center,radius*(0.2f+0.8f*settle),globeInk,reveal)
                        drawCircle(globeInk,radius*(1.55f-.34f*settle),center,alpha=reveal*(1f-settle),style=Stroke(radius*.032f))
                        drawCircle(ribbonTints[3],radius*.095f,Offset(center.x+radius*1.35f,center.y),alpha=reveal*(1f-settle))
                    }
                } else globeLines.forEachIndexed { index, line ->
                    val delay = index * 0.027f
                    val settle = smooth(0.11f + delay, 0.45f + delay, time)
                    val thickness = radius * mix(0.148f, if (index in 1..5) 0.044f else 0.055f, settle)
                    path.followRibbon(entryLines[index], line, center.copy(x = center.x - drift * (1f - settle)), radius, settle)
                    val stroke = Stroke(width = thickness, cap = StrokeCap.Round)
                    drawPath(path, brushes[index], alpha = reveal * (1f - finishTone), style = stroke)
                    if (finishTone > 0f) drawPath(
                        path, lerp(globeInk, ribbonTints[index], 0.30f),
                        alpha = reveal * finishTone, style = stroke,
                    )
                }
                drawLauncher(icon,layers,center,radius*1.055f,((time-.28f)/.46f).coerceIn(0f,1f),fade)
            }
        })
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1.1).sp),
            color = colors.text,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = titleY).graphicsLayer {
                val time = progress.value
                val visible = smooth(0.54f, 0.73f, time)
                translationY = 8.dp.toPx() * (1f - visible)
                alpha = visible * (1f - smooth(0.83f, 1f, time))
            },
        )
    }
}

private fun DrawScope.drawGlobe(path: Path, center: Offset, radius: Float, color: Color, opacity: Float) {
    globeLines.forEach { line ->
        path.followRibbon(line, line, center, radius, 1f)
        drawPath(path, color, alpha = opacity, style = Stroke(radius * 0.032f, cap = StrokeCap.Round))
    }
    drawCircle(color, radius * 0.12f, Offset(center.x + radius * 0.91f, center.y - radius * 0.97f), alpha = opacity)
}

private fun Path.followRibbon(entry: FloatArray, globe: FloatArray, center: Offset, scale: Float, amount: Float) {
    fun x(index: Int) = center.x + mix(entry[index], globe[index], amount) * scale
    fun y(index: Int) = center.y + mix(entry[index], globe[index], amount) * scale
    reset()
    moveTo(x(0), y(1))
    cubicTo(x(2), y(3), x(4), y(5), x(6), y(7))
    cubicTo(x(8), y(9), x(10), y(11), x(12), y(13))
}

private fun mix(start: Float, end: Float, amount: Float) = start + (end - start) * amount

private fun smooth(start: Float, end: Float, value: Float): Float {
    val portion = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return portion * portion * (3f - 2f * portion)
}
