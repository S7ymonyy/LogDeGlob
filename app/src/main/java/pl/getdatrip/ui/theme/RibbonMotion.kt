package pl.getdatrip.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import kotlin.math.PI

internal class RefreshWave {
    val progress = Animatable(1f)
    var source = Offset.Unspecified
    var tick by mutableIntStateOf(0)
    var placeAnchor = .43f
}

internal val LocalRefreshWave = staticCompositionLocalOf<RefreshWave> { error("No refresh animation host") }

@Composable internal fun rememberWave(): RefreshWave {
    val wave=remember { RefreshWave() }
    val motion=LocalAppMotion.current
    LaunchedEffect(wave.tick,motion.enabled) {
        if(wave.tick>0 && motion.enabled) {
            wave.progress.snapTo(0f)
            wave.progress.animateTo(1f,tween(motion.duration(1180).coerceIn(460,3600),easing=LinearEasing))
        } else wave.progress.snapTo(1f)
    }
    return wave
}

// One clock for every background layer. A new frame never restarts the
// composition. Disabling motion preserves the phase and stops frame requests.
@Composable
internal fun rememberRibbonPhase(playing: Boolean): FloatState {
    val phase = remember { mutableFloatStateOf(0f) }
    val owner = LocalLifecycleOwner.current
    val motion = LocalAppMotion.current
    LaunchedEffect(owner, playing, motion) {
        if (!playing || !motion.enabled) return@LaunchedEffect
        val pace = motion.speed / 100f / motion.systemDurationScale.coerceAtLeast(.25f)
        // Sample vsync directly. A delay after vsync produces uneven 2/3 frame gaps.
        val interval = if (motion.lightweight) 29_000_000L else 10_000_000L
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                val dt = now - last
                if (dt < interval) continue
                last = now
                val seconds = dt.coerceAtMost(85_000_000L) / 1_000_000_000f
                phase.floatValue = ((phase.floatValue + seconds * pace * .49f) % (2 * PI)).toFloat()
            }
        }
    }
    return phase
}
