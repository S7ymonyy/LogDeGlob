package pl.getdatrip.ui.theme

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import org.xmlpull.v1.XmlPullParser
import pl.getdatrip.GlobeIcon
import kotlin.math.sin

internal data class IconLayer(val path: Path,val fill:Color,val line:Color,val width:Float)

// Read the actual launcher artwork once. All six vectors use a 108 × 108 viewport.
@Composable internal fun launcherArt(icon:GlobeIcon):List<IconLayer> {
    val resources=LocalContext.current.resources
    return remember(resources,icon) { loadArt(resources,icon) }
}

private fun loadArt(resources:Resources,icon:GlobeIcon):List<IconLayer> {
    val attrs=intArrayOf(android.R.attr.pathData,android.R.attr.fillColor,android.R.attr.strokeColor,android.R.attr.strokeWidth)
    val result=ArrayList<IconLayer>()
    resources.getXml(icon.drawable).use { xml ->
        while(xml.next()!=XmlPullParser.END_DOCUMENT) {
            if(xml.eventType!=XmlPullParser.START_TAG || xml.name!="path") continue
            val a=resources.obtainAttributes(xml,attrs.sortedArray())
            try {
                val keys=attrs.sortedArray()
                val data=a.getString(keys.indexOf(attrs[0])) ?: continue
                val path=PathParser().parsePathString(data).toPath()
                result.add(IconLayer(path,Color(a.getColor(keys.indexOf(attrs[1]),0)),
                    Color(a.getColor(keys.indexOf(attrs[2]),0)),a.getFloat(keys.indexOf(attrs[3]),0f)))
            } finally { a.recycle() }
        }
    }
    return result
}

private fun ease(t:Float):Float = t.coerceIn(0f,1f).let { it*it*(3f-2f*it) }
private val iconCenter=Offset(54f,54f)

internal fun DrawScope.drawLauncher(icon:GlobeIcon,art:List<IconLayer>,center:Offset,r:Float,t:Float,fade:Float) {
    if(t<=0f || fade<=0f) return
    val settle=ease(t*1.45f)
    val s=r/54f*(.65f+.35f*settle+.034f*sin(settle*3.141593f))
    withTransform({
        translate(center.x-54f*s,center.y-54f*s+(1f-settle)*r*.18f)
        scale(s,s,pivot=Offset.Zero)
        rotate((1f-settle)*-11f,iconCenter)
    }) {
        art.forEachIndexed { i,layer ->
            val start=if(i==0) 0f else .10f+i*.082f
            val k=ease((t-start)/(.98f-start))
            if(k<=0f) return@forEachIndexed
            val v=1f-k
            val spring=sin(k*3.141593f)
            val alpha=fade*ease((t-start)*4f)
            var zoom=1f
            var spin=0f
            var x=0f
            var y=0f
            var pivot=iconCenter
            var left=0f
            var top=0f
            if (i!=0) when (icon) {
                GlobeIcon.Og -> if(i==1) {
                    // Pin drops and compresses at its landing point.
                    y=-34f*v+6f*spring
                    zoom=1f+.07f*spring
                    pivot=Offset(54f,86f)
                } else {
                    zoom=k+.32f*spring
                    spin=-105f*v
                    pivot=Offset(54f,47f)
                }
                GlobeIcon.Default -> if(i==1) { spin=-145f*v; zoom=.46f+.54f*k }
                    else { spin=180f*v; zoom=.9f+.1f*k }
                GlobeIcon.Ocean -> when (i) {
                    1 -> zoom=.68f+.32f*k
                    2,3 -> { x=(if (i==2) -18f else 17f)*v; y=12f*v-4f*spring; spin=v*10f }
                    else -> { pivot=Offset(74f,36f);zoom=k+.32f*spring;spin=-85f*v }
                }
                GlobeIcon.Forest -> when (i) {
                    1 -> { zoom=.4f+.6f*k; spin=-35f*v }
                    2 -> { top=82f*v; zoom=1f-.23f*v; pivot=Offset(54f,79f) }
                    else -> { pivot=Offset(65f,35f); zoom=k+.38f*spring; spin=95f*v }
                }
                GlobeIcon.Sunset -> when (i) {
                    1 -> zoom=.55f+.45f*k
                    2 -> y=23f*v
                    3,4 -> { y=10f*v; x=(if (i==3) 18f else -18f)*v }
                    else -> { pivot=Offset(75f,38f); zoom=k+.30f*spring; spin=-78f*v }
                }
                GlobeIcon.Night -> when (i) {
                    1 -> zoom=.66f+.34f*k
                    2 -> { left=87f*v; spin=55f*v }
                    else -> { spin=105f*v;zoom=k+.32f*spring }
                }
            }
            clipRect(left,top,108f,108f) {
                withTransform({
                    translate(x,y)
                    rotate(spin,pivot)
                    scale(zoom.coerceAtLeast(.001f),zoom.coerceAtLeast(.001f),pivot)
                }) {
                    if(layer.fill.alpha>0f) drawPath(layer.path,layer.fill,alpha=alpha)
                    if(layer.width>0f) drawPath(layer.path,layer.line,alpha=alpha,style=Stroke(layer.width,cap=StrokeCap.Round))
                }
            }
        }
    }
    if(t<.94f && icon!=GlobeIcon.Og) {
        val orbit=ease(t/.94f)
        drawArc(art.last().fill,startAngle=220f+orbit*230f,sweepAngle=145f*sin(orbit*3.141593f),
            useCenter=false,topLeft=Offset(center.x-1.11f*r,center.y-1.11f*r),
            size=androidx.compose.ui.geometry.Size(2.22f*r,2.22f*r),alpha=fade*.78f,
            style=Stroke(r*.024f,cap=StrokeCap.Round))
    }
}
