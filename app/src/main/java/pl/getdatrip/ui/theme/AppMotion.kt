package pl.getdatrip.ui.theme

import android.app.ActivityManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt

@Immutable
internal data class AppMotion(
    val speed: Int = 100,
    val systemDurationScale: Float = 1f,
    val lightweight: Boolean = false,
) {
    val enabled: Boolean get() = speed > 0 && systemDurationScale > 0f

    // Compose and Android ValueAnimator apply the Android animator scale to their own clocks.
    fun duration(baseMillis: Int): Int = if (enabled) (baseMillis * 100f / speed).roundToInt() else 0
}

internal val LocalAppMotion = compositionLocalOf { AppMotion() }

@Composable
internal fun rememberAppMotion(speed: Int): AppMotion {
    val context = LocalContext.current.applicationContext
    val resolver = context.contentResolver
    val scaleKey = Settings.Global.ANIMATOR_DURATION_SCALE
    fun readScale(): Float = Settings.Global.getFloat(resolver, scaleKey, 1f)
        .takeIf { it.isFinite() && it >= 0f } ?: 1f

    var scale by remember(resolver) { mutableFloatStateOf(readScale()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scale = readScale()
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(scaleKey), false, observer)
        scale = readScale()
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    val lightweight = remember(context) {
        Build.VERSION.SDK_INT < 31 || context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    }
    return AppMotion(speed.coerceIn(0, 200), scale, lightweight)
}
