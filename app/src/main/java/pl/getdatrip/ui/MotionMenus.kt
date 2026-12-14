package pl.getdatrip.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import android.os.Build
import android.view.WindowManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import pl.getdatrip.ui.theme.*
import kotlin.math.sin

@Composable internal fun Modifier.popOnChange(value:Any): Modifier {
    val motion=LocalAppMotion.current
    if(!motion.enabled) return this
    val pulse=remember { Animatable(1f) }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if(ready) {
            pulse.snapTo(0f)
            pulse.animateTo(1f,tween(motion.duration(330),easing=LinearEasing))
        }
        ready=true
    }
    return graphicsLayer {
        val x=pulse.value
        val b=sin(x*3.141593f)
        scaleX=1f+.06f*b
        scaleY=scaleX
        translationY=-3.dp.toPx()*b
    }
}

// Observe touch without consuming it. Long presses and list scrolling still belong to the controls.
@Composable internal fun Modifier.softPress():Modifier {
    val motion=LocalAppMotion.current
    if(!motion.enabled) return this
    var down by remember { mutableStateOf(false) }
    val size=animateFloatAsState(if(down) .968f else 1f,tween(motion.duration(if(down) 90 else 185)),label="Press")
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            down=true
            try { waitForUpOrCancellation(pass=PointerEventPass.Initial) } finally { down=false }
        }
    }.graphicsLayer { scaleX=size.value;scaleY=scaleX }
}

@Composable internal fun Modifier.opening(delayMillis:Int=0):Modifier {
    val motion=LocalAppMotion.current
    if(!motion.enabled) return this
    val p=remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        p.animateTo(1f,tween(motion.duration(280),delayMillis=motion.duration(delayMillis),easing=FastOutSlowInEasing))
    }
    return graphicsLayer {
        val remain=1f-p.value
        alpha=1f-remain*.84f
        scaleX=1f-remain*.065f
        scaleY=scaleX
        translationY=remain*15.dp.toPx()
    }
}

// Contain the moving highlight inside the glass surface. It ends after a single sweep.
@Composable internal fun Modifier.menuSurface(shape:Shape=RoundedCornerShape(28.dp)):Modifier {
    val glass=GetDaTripDesign.liquidGlass
    val motion=LocalAppMotion.current
    val window=(LocalView.current.parent as? DialogWindowProvider)?.window
    val glassLevel=GetDaTripDesign.glassTransparency
    DisposableEffect(window,glass,glassLevel,motion.lightweight) {
        val supported=glass && window!=null && Build.VERSION.SDK_INT>=31 && !motion.lightweight
        if(supported && Build.VERSION.SDK_INT>=31 && window!=null) {
            val radius=(42f*(1f-kotlin.math.abs(2f*glassLevel-1f))).toInt()
            if(radius>0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes=window.attributes.apply { blurBehindRadius=radius }
            }
        }
        onDispose {
            if(supported) window?.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }
    val base=opening().tripSurface(shape,elevated=true)
    if(!glass || !motion.enabled || motion.lightweight) return base
    val sweep=remember { Animatable(0f) }
    val amount=GetDaTripDesign.glassTransparency
    LaunchedEffect(Unit) { sweep.animateTo(1f,tween(motion.duration(780))) }
    return base.drawWithCache {
        val w=size.width.coerceAtLeast(1f)
        val light=Brush.linearGradient(listOf(Color.Transparent,Color.White.copy(.145f*(1f-amount)),Color.Transparent),
            Offset.Zero,Offset(w*.40f,w*.12f))
        onDrawBehind {
            if(sweep.value<1f) {
                val x=(sweep.value*2.15f-.9f)*w
                drawContext.canvas.save()
                drawContext.canvas.translate(x,0f)
                drawRect(light,Offset(-w,0f),androidx.compose.ui.geometry.Size(w*3f,size.height))
                drawContext.canvas.restore()
            }
        }
    }
}

@Composable internal fun TripDialog(
    onDismissRequest:()->Unit,
    title: @Composable ()->Unit,
    text: (@Composable ()->Unit)?=null,
    dismissButton: (@Composable ()->Unit)?=null,
    confirmButton: @Composable ()->Unit,
) {
    val colors=GetDaTripDesign.colors
    Dialog(onDismissRequest=onDismissRequest) {
        CompositionLocalProvider(LocalContentColor provides colors.text) {
            Column(Modifier.fillMaxWidth().menuSurface().padding(horizontal=20.dp,vertical=18.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)) {
                ProvideTextStyle(MaterialTheme.typography.titleLarge) { title() }
                if(text!=null) {
                    Box(Modifier.fillMaxWidth().weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                    }
                }
                FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}
