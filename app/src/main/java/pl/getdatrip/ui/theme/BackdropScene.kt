package pl.getdatrip.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import pl.getdatrip.AppAccent
import pl.getdatrip.Backdrop
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun GlobeBackdrop(
    accent: AppAccent, style: Backdrop, phase: FloatState, playing: Boolean, modifier: Modifier,
) {
    val colors = GetDaTripDesign.colors
    val dark = GetDaTripDesign.darkTheme
    val wave = LocalRefreshWave.current
    Spacer(modifier.drawWithCache {
        val scene = BackdropScene(accent, style, colors.canvas, dark, size.width, size.height, density)
        onDrawBehind {
            // The refresh animation still runs on the list and its button when
            // the wallpaper is paused. Do not subscribe to those frames here.
            scene.draw(this, phase.floatValue, if (playing) wave.progress.value else 1f, wave.source)
        }
    })
}

// A uniform cubic B-spline in screen space. Both derivatives are shared by
// neighbouring segments. All five bands reuse the same curve, even on refresh.
internal class RibbonCurve(private val width: Float, private val height: Float) {
    private val reach = minOf(width, height)
    private val step = width / 8f
    private val y = FloatArray(13)
    val path = Path()

    fun update(t: Float, refresh: Float, pulse: Float) {
        val roll = refresh * 2f * PI.toFloat()
        for (i in y.indices) {
            // An extra interval at each side keeps the stroke caps offscreen.
            val u = (i - 2) / 8f
            val wave = .148f * sin(5.5f * u - t + .18f)
            val swell = .046f * cos(2.4f * u + 2f * t)
            val ripple = if (pulse > 0f) .075f * pulse * sin(5.6f * u + roll) else 0f
            y[i] = height * .535f + reach * (.38f * (.5f - u) + wave + swell + ripple)
        }
        path.rewind()
        path.moveTo(-step, (y[0] + 4f * y[1] + y[2]) / 6f)
        for (i in 1..10) {
            val x = (i - 2) * step
            val a = y[i]
            val b = y[i + 1]
            path.cubicTo(
                x + step / 3f, (2f * a + b) / 3f,
                x + step * 2f / 3f, (a + 2f * b) / 3f,
                x + step, (a + 4f * b + y[i + 2]) / 6f,
            )
        }
    }
}

internal class BackdropScene(
    private val accent: AppAccent, private val style: Backdrop, canvas: Color, private val dark: Boolean,
    private val width: Float, private val height: Float, private val density: Float,
) {
    private val reach = minOf(width, height).coerceAtLeast(1f)
    private val plain = style == Backdrop.Stripes
    private val amoled = canvas == Color.Black
    private val curve = RibbonCurve(width, height)
    private val globe = Path()
    private val globeCenter = Offset(width * .78f, height * .56f)
    private val ink = lerp(accent.color, if (dark) Color.White else accent.ink, if (dark) .19f else .44f)
    private val spacing = reach * .067f
    private val bands = floatArrayOf(.38f, .49f, .42f, .32f, .18f).map { Stroke(it * spacing, cap = StrokeCap.Round) }
    private val strokes = arrayOf(Stroke(2f * density), Stroke(4f * density))
    private val distance = maxOf(width, height) * 1.13f
    private val opacity = when {
        style == Backdrop.Photo -> .075f
        !plain -> .115f
        amoled -> .115f
        dark -> .205f
        else -> .173f
    }
    private val tones = listOf(
        ink, accent.color, lerp(accent.color, accent.container, .48f),
        lerp(ink, accent.container, .19f), ink,
    ).mapIndexed { i, tone ->
        Brush.linearGradient(
            0f to tone.copy(alpha = .46f), .38f to tone,
            .70f to lerp(tone, ink, .65f), 1f to tone.copy(alpha = .58f),
            start = Offset(0f, height * .74f - i * spacing),
            end = Offset(width, height * .29f + i * spacing),
        )
    }

    private val aurora = style == Backdrop.Aurora
    private val gradient = aurora || style == Backdrop.Sunset
    private val light = if (aurora) Color(0xFF2DBDC4) else Color(0xFFF46C53)
    private val tone = if (aurora) Color(0xFF684CCA) else Color(0xFFFFB648)
    private val base = if (gradient) Brush.verticalGradient(
        listOf(tone.copy(.21f), accent.color.copy(.11f), light.copy(.23f)), endY = height.coerceAtLeast(1f),
    ) else null
    private val glowRadius = reach * .91f
    private val lightBrush = if (gradient || (plain && !amoled)) {
        val tint = if (gradient) light else accent.color
        Brush.radialGradient(
            listOf(tint.copy(alpha = if (gradient) .31f else .17f), tint.copy(alpha = 0f)),
            center = Offset.Zero, radius = glowRadius,
        )
    } else null
    private val secondBrush = if (gradient) Brush.radialGradient(
        listOf(tone.copy(.26f), tone.copy(0f)), center = Offset.Zero, radius = glowRadius,
    ) else null

    fun draw(scope: DrawScope, t: Float, refresh: Float, origin: Offset) = with(scope) {
        val pulse = if (refresh in 0f..1f) sin(refresh * PI.toFloat()).coerceAtLeast(0f) else 0f
        val pivot = Offset(globeCenter.x + sin(t) * reach * .046f, globeCenter.y + cos(t) * reach * .06f)
        base?.let { drawRect(it) }
        lightBrush?.let {
            val pos = if (gradient) Offset(width * (.5f + .37f * sin(t)), height * (.33f + .15f * cos(t))) else pivot
            translate(pos.x, pos.y) { drawCircle(it, glowRadius, Offset.Zero) }
        }
        secondBrush?.let {
            translate(width * (.48f - .36f * sin(t)), height * (.71f + .12f * sin(2f * t))) {
                drawCircle(it, glowRadius, Offset.Zero)
            }
        }
        curve.update(t, refresh, pulse)
        for (i in bands.indices) {
            translate(top = (i - 2) * spacing) {
                drawPath(curve.path, tones[i], alpha = opacity + pulse * .14f, style = bands[i])
            }
        }
        if (plain) {
            rotate(7f * sin(t) + pulse * 12f, pivot) {
                drawGlobe(globe, pivot, reach * (.302f + pulse * .022f), ink,
                    if (amoled) .10f else if (dark) .156f else .12f)
            }
        }
        if (refresh < 1f) {
            val from = if (origin.isSpecified) origin else Offset(width * .88f, height * .80f)
            for (i in strokes.indices) {
                val q = ((refresh - .14f * i) / .86f).coerceIn(0f, 1f)
                val shine = (sin(q * PI.toFloat()) * .34f).coerceAtLeast(0f)
                drawCircle(accent.color, 24f * density + distance * q, from, alpha = shine, style = strokes[i])
                if (i == 0) drawCircle(accent.color, distance * q, from, alpha = shine * .18f)
            }
        }
    }
}
