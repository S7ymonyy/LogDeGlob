package pl.getdatrip.ui

import android.content.res.AssetManager
import android.graphics.*
import pl.getdatrip.TripCamera
import java.nio.ByteBuffer
import kotlin.math.*

// Small-scale Natural Earth coastlines, country outlines and rivers. Only the
// visible parts are projected, once per camera, away from the UI thread.
// Coordinates are unsigned 16-bit Web Mercator world fractions.
internal fun offlineRouteMap(
    assets: AssetManager, camera: TripCamera, world: Double, width: Int, height: Int, dark: Boolean,
): Bitmap {
    val scale = min(1.0, 960.0 / width)
    val w = (width * scale).roundToInt().coerceAtLeast(1)
    val h = (height * scale).roundToInt().coerceAtLeast(1)
    val size = world * scale
    val centerX = (camera.lon + 180.0) / 360.0
    val centerY = (1.0 - asinh(tan(Math.toRadians(camera.lat))) / PI) / 2.0
    val left = w / 2.0 - size * centerX
    val top = h / 2.0 - size * centerY
    val unit = size / 65535.0
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
    val canvas = Canvas(result)
    val water = if (dark) 0xFF132D42.toInt() else 0xFFBCDDEB.toInt()
    val land = if (dark) 0xFF253C46.toInt() else 0xFFE7EFE6.toInt()
    val border = if (dark) 0xFF59777D.toInt() else 0xFF93B2A7.toInt()
    val rivers = if (dark) 0xFF397394.toInt() else 0xFF8DCADB.toInt()
    canvas.drawColor(water)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeWidth = (w / 430f).coerceAtLeast(1f)
    }
    val shape = Path()
    val data = ByteBuffer.wrap(assets.open("route-map.bin").use { it.readBytes() })
    fun read() = data.short.toInt() and 0xffff
    // Each group starts with a shape count. Bounding boxes precede coordinate
    // pairs so zoomed-in replays can skip whole continents cheaply.
    for (group in 0..1) {
        repeat(read()) {
            val x0 = left + read() * unit
            val y0 = top + read() * unit
            val x1 = left + read() * unit
            val y1 = top + read() * unit
            val count = read()
            val offset = data.position()
            if (y1 >= 0 && y0 <= h) {
                val first = ceil(-x1 / size).toInt()
                val last = floor((w - x0) / size).toInt()
                for (wrap in first..last) {
                    val origin = left + wrap * size
                    data.position(offset)
                    shape.rewind()
                    repeat(count) { i ->
                        val x = (origin + read() * unit).toFloat()
                        val y = (top + read() * unit).toFloat()
                        if (i == 0) shape.moveTo(x, y) else shape.lineTo(x, y)
                    }
                    if (group == 0) {
                        shape.close()
                        paint.style = Paint.Style.FILL
                        paint.color = land
                        canvas.drawPath(shape, paint)
                    }
                    paint.style = Paint.Style.STROKE
                    paint.color = if (group == 0) border else rivers
                    canvas.drawPath(shape, paint)
                }
            }
            data.position(offset + count * 4)
        }
    }
    paint.color = if (dark) 0x16FFFFFF else 0x142C5B69
    val step = w / 7f
    for (i in 0..7) {
        canvas.drawLine(0f, i * step, w.toFloat(), i * step, paint)
        canvas.drawLine(i * step, 0f, i * step, h.toFloat(), paint)
    }
    return result
}
