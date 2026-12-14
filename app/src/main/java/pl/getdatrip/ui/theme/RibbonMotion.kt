package pl.getdatrip.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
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

// The state is read in the drawing pass only. Sleeping between frames keeps the
// rest of the Compose tree idle, and leaving the foreground stops the clock.
@Composable internal fun rememberRibbonPhase():FloatState {
    val phase=remember { mutableFloatStateOf(0f) }
    val owner=LocalLifecycleOwner.current
    val motion=LocalAppMotion.current
    LaunchedEffect(owner,motion) {
        if (!motion.enabled) return@LaunchedEffect
        val pace=motion.speed/100f/motion.systemDurationScale.coerceAtLeast(.25f)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last=0L
            while(isActive) {
                val now=withFrameNanos { it }
                if (last!=0L) {
                    val dt=((now-last)/1_000_000_000f).coerceIn(0f,.19f)
                    phase.floatValue=((phase.floatValue+dt*pace*.58f)%(2*PI)).toFloat()
                }
                last=now
                delay(if(motion.lightweight) 60L else 25L)
            }
        }
    }
    return phase
}
