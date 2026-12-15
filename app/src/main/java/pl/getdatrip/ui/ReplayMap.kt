package pl.getdatrip.ui

import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.view.MotionEvent
import kotlinx.coroutines.*
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import pl.getdatrip.TripStop
import pl.getdatrip.tripCamera

// Fixed camera and a separate foreground let the map reuse its tiles while the
// line animates. Export snapshots the same base map without the live overlay.
internal class ReplayMap(context: Context, private val stops: List<TripStop>, private val dark: Boolean,
    private val closeUp: Boolean = false,
    private val ready: (ReplayMap) -> Unit) :
    MapView(configureMap(context), createTileProvider(context, satellite = false)) {
    private var loading: Job? = null
    private var base: Bitmap? = null
    private val bounds = Rect()
    private val sampling = Paint(Paint.FILTER_BITMAP_FLAG)

    init {
        setDestroyMode(false)
        setTilesScaledToDpi(true)
        setVerticalMapRepetitionEnabled(false)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        mapOverlay.setLoadingLineColor(Color.TRANSPARENT)
        mapOverlay.setLoadingDrawable(ColorDrawable(Color.TRANSPARENT))
        if (dark) mapOverlay.setColorFilter(darkTileFilter)
    }

    override fun dispatchTouchEvent(ev: MotionEvent) = false

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (!changed || width <= 0 || height <= 0) return
        val camera = tripCamera(stops, width, height, TileSystem.getTileSize(), if (closeUp) 17.0 else 12.0)
        controller.setZoom(camera.zoom)
        controller.setCenter(GeoPoint(camera.lat, camera.lon))
        val w = width
        val h = height
        val world = projection.worldMapSize
        val assets = context.assets
        loading?.cancel()
        loading = CoroutineScope(Dispatchers.Main.immediate).launch {
            base = try {
                withContext(Dispatchers.Default) { offlineRouteMap(assets, camera, world, w, h, dark) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
            catch (_: OutOfMemoryError) { null }
            invalidate()
            if (isAttachedToWindow) ready(this@ReplayMap)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        bounds.set(0, 0, width, height)
        base?.let { canvas.drawBitmap(it, null, bounds, sampling) }
        super.dispatchDraw(canvas)
    }

    fun release() {
        loading?.cancel()
        base = null
        onPause()
        onDetach()
    }

    fun route(color: Int): RouteDrawing {
        val proj = projection
        val points = stops.map { stop ->
            val p = proj.toPixels(GeoPoint(stop.place.latitude.coerceIn(-85.051128, 85.051128), stop.place.longitude), null)
            PointF(p.x.toFloat(), p.y.toFloat())
        }
        return RouteDrawing(points, stops.map { it.place.name }, color, width, height)
    }

    fun snapshot(color: Int): JourneyMap {
        check(width > 0 && height > 0)
        val overlay = route(color)
        val w = minOf(width, 960)
        val h = maxOf(1, (height.toLong() * w / width).toInt())
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(w.toFloat() / width, h.toFloat() / height)
        draw(canvas)
        return JourneyMap(bmp, overlay)
    }
}

internal data class JourneyMap(val image: Bitmap, val route: RouteDrawing)

internal class RouteDrawing(
    private val stops: List<PointF>, private val labels: List<String>,
    private val color: Int, val width: Int, val height: Int,
) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val trail = Path()
    private val ink = Color.rgb(24, 25, 45)
    private val u = width / 360f

    fun preview(canvas: Canvas, track: Boolean) {
        if (track) {
            trail.reset()
            trail.moveTo(stops.first().x, stops.first().y)
            for (p in stops) trail.lineTo(p.x, p.y)
            pen.style = Paint.Style.STROKE
            pen.color = ink
            pen.strokeWidth = 6f * u
            canvas.drawPath(trail, pen)
            pen.strokeWidth = 3.2f * u
            pen.color = color
            canvas.drawPath(trail, pen)
            pen.style = Paint.Style.FILL
        }
        pen.textSize = 11f * u
        pen.textAlign = Paint.Align.CENTER
        for ((i, point) in stops.withIndex()) {
            if (track && i != 0 && i != stops.lastIndex) continue
            pen.color = if (!track) color else if (i == 0) 0xFF76FFBB.toInt() else 0xFFFF936E.toInt()
            canvas.drawCircle(point.x, point.y, (if (track) 8 else 13) * u, pen)
            pen.color = ink
            canvas.drawCircle(point.x, point.y, (if (track) 4 else 10) * u, pen)
            pen.color = Color.WHITE
            if (!track) canvas.drawText((i+1).toString(), point.x, point.y + 4f*u, pen)
        }
        pen.textAlign = Paint.Align.LEFT
        credit(canvas)
    }

    fun draw(canvas: Canvas, position: Float) {
        val index = position.toInt().coerceIn(stops.indices)
        val a = stops[index]
        val b = stops.getOrNull(index + 1) ?: a
        val f = position - index
        val x = a.x + (b.x - a.x) * f
        val y = a.y + (b.y - a.y) * f
        trail.reset()
        trail.moveTo(stops.first().x, stops.first().y)
        for (i in 1..index) trail.lineTo(stops[i].x, stops[i].y)
        trail.lineTo(x, y)
        pen.style = Paint.Style.STROKE
        pen.color = ink
        pen.strokeWidth = 6f * u
        canvas.drawPath(trail, pen)
        pen.color = color
        pen.strokeWidth = 3.5f * u
        canvas.drawPath(trail, pen)
        pen.style = Paint.Style.FILL
        for (i in stops.indices) {
            val p = stops[i]
            pen.color = ink
            canvas.drawCircle(p.x, p.y, 4.7f * u, pen)
            pen.color = if (i <= index) color else Color.WHITE
            canvas.drawCircle(p.x, p.y, 3f * u, pen)
        }
        pen.color = ink
        canvas.drawCircle(x, y, 10f * u, pen)
        pen.color = color
        canvas.drawCircle(x, y, 8f * u, pen)
        pen.color = Color.WHITE
        canvas.drawCircle(x, y, 3.5f * u, pen)
        // Label the current stop even while waiting for online street tiles.
        pen.textSize = 12f * u
        val label = labels[index]
        val count = pen.breakText(label, true, width * .38f, null)
        val visible = if (count < label.length) label.take(count) + "…" else label
        val w = pen.measureText(visible) + 16f * u
        val lx = if (x + w + 20f * u <= width) x + 13f * u else x - w - 13f * u
        val ly = y.coerceIn(18f * u, height - 31f * u)
        pen.color = 0xEB1B1C28.toInt()
        canvas.drawRoundRect(lx, ly - 11f * u, lx + w, ly + 11f * u, 8f * u, 8f * u, pen)
        pen.color = Color.WHITE
        canvas.drawText(visible, lx + 8f * u, ly + 4f * u, pen)
        credit(canvas)
    }

    private fun credit(canvas: Canvas) {
        pen.textSize = 10f * u
        val credit = "© OpenStreetMap contributors"
        val left = width - pen.measureText(credit) - 22f * u
        pen.color = 0xD91B1C28.toInt()
        canvas.drawRect(left, height - 15f * u, width.toFloat(), height.toFloat(), pen)
        pen.color = Color.WHITE
        canvas.drawText(credit, left + 4f * u, height - 4f * u, pen)
    }
}
