package pl.getdatrip.ui

import android.content.Context
import android.graphics.*
import android.media.*
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import kotlinx.coroutines.*
import pl.getdatrip.*
import java.io.File
import kotlin.math.*

private const val WIDTH = 480
private const val HEIGHT = 720
private const val FPS = 20

// One map, one frame and at most one photograph are held during export.
// Keep the full polyline even when a long trip needs a faster highlight reel.
internal suspend fun exportTrip(
    context: Context, map: JourneyMap, stops: List<TripStop>, state: AppState,
    withPhotos: Boolean, accent: Int, progress: (Float) -> Unit,
): File = withContext(Dispatchers.Default) {
    val folder = File(context.cacheDir, "wrapped").apply { mkdirs() }
    val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
    folder.listFiles()?.filter { it.extension == "mp4" && it.lastModified() < cutoff }?.forEach { it.delete() }
    val file = File.createTempFile("LogDeGlobe-", ".mp4", folder)
    var complete = false
    val movie = TripFrames(map, stops, accent)
    try {
        val frames = (stops.size.toLong() * 42).coerceIn(60, 600).toInt()
        var lastIndex = -1
        val encoder = AvcEncoder()
        encoder.encode(file, frames) { frame ->
            val clock = frame * stops.size.toFloat() / (frames - 1)
            val index = clock.toInt().coerceIn(stops.indices)
            if (index != lastIndex) {
                val place = stops[index].place
                movie.photo?.recycle()
                movie.photo = null
                if (withPhotos) {
                    state.loadPlacePhotos(place)
                    movie.photo = state.photosFor(place).firstOrNull()?.loadBitmap()
                }
                lastIndex = index
            }
            if (frame % 5 == 0) progress(frame.toFloat() / frames)
            movie.render(index, clock)
        }
        check(file.length() > 0)
        complete = true
        progress(1f)
        file
    } finally {
        movie.release()
        if (!complete) file.delete()
    }
}

private class TripFrames(private val map: JourneyMap, private val stops: List<TripStop>, private val accent: Int) {
    private val frame = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(frame)
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val mapArea = RectF(20f, 76f, 460f, 76f + 440f * map.route.height / map.route.width)
    private val photoArea = RectF(20f, mapArea.bottom + 14f, 460f, 595f)
    private val mapClip = Path().apply { addRoundRect(mapArea, 23f, 23f, Path.Direction.CW) }
    private val photoClip = Path().apply { addRoundRect(photoArea, 23f, 23f, Path.Direction.CW) }
    var photo: Bitmap? = null

    fun render(index: Int, clock: Float): Bitmap {
        canvas.drawColor(0xFF17191F.toInt())
        paint.color = accent
        paint.textSize = 31f
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText("LogDeGlobe", 23f, 49f, paint)
        paint.textSize = 20f
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("${index + 1} / ${stops.size}", 454f, 47f, paint)
        paint.textAlign = Paint.Align.LEFT
        canvas.save()
        canvas.clipPath(mapClip)
        canvas.drawBitmap(map.image, null, mapArea, paint)
        canvas.translate(mapArea.left, mapArea.top)
        canvas.scale(mapArea.width() / map.route.width, mapArea.height() / map.route.height)
        map.route.draw(canvas, routePosition(clock, stops.size))
        canvas.restore()

        val stop = stops[index]
        val image = photo
        if (image != null) {
            canvas.save()
            canvas.clipPath(photoClip)
            val scale = max(photoArea.width() / image.width, photoArea.height() / image.height) *
                (1f + .06f * (clock - index).coerceIn(0f, 1f))
            canvas.translate(photoArea.centerX(), photoArea.centerY())
            canvas.scale(scale, scale)
            canvas.drawBitmap(image, -image.width * .5f, -image.height * .5f, paint)
            canvas.restore()
        }
        val baseline = if (image == null) 527f else 643f
        paint.textSize = if (image == null) 46f else 36f
        paint.color = Color.WHITE
        val text = TextUtils.ellipsize(stop.place.name, paint, 432f, TextUtils.TruncateAt.END)
        canvas.drawText(text.toString(), 22f, baseline, paint)
        paint.textSize = 21f
        paint.color = accent
        val country = stop.place.countryCode.takeIf { it.isNotBlank() }?.let { "   ·   $it" }.orEmpty()
        canvas.drawText(dateLabel(stop.day) + country, 24f, baseline + 34f, paint)
        canvas.drawRoundRect(20f, 700f, 20f + 440f * clock / stops.size, 706f, 3f, 3f, paint)
        return frame
    }

    fun release() {
        frame.recycle()
        photo?.recycle()
    }
}

// API 23+: flexible YUV input exposes the real device's row and pixel strides.
// Feeding individual frames gives the same timing on slow phones and fast ones.
private class AvcEncoder {
    private val pixels = IntArray(WIDTH * HEIGHT)
    private val luma = ByteArray(WIDTH)
    private val uRow = ByteArray(WIDTH / 2)
    private val vRow = ByteArray(WIDTH / 2)

    suspend fun encode(file: File, frameCount: Int, frame: suspend (Int) -> Bitmap) {
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val mux = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                val info = MediaCodec.BufferInfo()
                var track = -1
                var sent = 0
                var written = 0
                var lastActivity = SystemClock.elapsedRealtime()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (sent <= frameCount) {
                        val input = codec.dequeueInputBuffer(8_000L)
                        if (input >= 0) {
                            val end = sent == frameCount
                            if (!end) {
                                val bitmap = frame(sent)
                                val image = checkNotNull(codec.getInputImage(input))
                                fill(image, bitmap)
                            }
                            codec.queueInputBuffer(input, 0, if (end) 0 else WIDTH * HEIGHT * 3 / 2,
                                sent * 1_000_000L / FPS, if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                            sent++
                            lastActivity = SystemClock.elapsedRealtime()
                        }
                    }
                    val out = codec.dequeueOutputBuffer(info, 8_000L)
                    if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track = mux.addTrack(codec.outputFormat)
                        mux.start()
                    } else if (out >= 0) {
                        if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            check(track >= 0)
                            mux.writeSampleData(track, checkNotNull(codec.getOutputBuffer(out)), info)
                            written++
                        }
                        codec.releaseOutputBuffer(out, false)
                        lastActivity = SystemClock.elapsedRealtime()
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                    check(SystemClock.elapsedRealtime() - lastActivity < 30_000L)
                }
                check(written > 0)
                mux.stop()
            } finally { mux.release() }
        } finally { codec.release() }
    }

    private fun fill(image: android.media.Image, frame: Bitmap) {
        val planes = image.planes
        frame.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                val rgb = pixels[y * WIDTH + x]
                val r = (rgb ushr 16) and 255
                val g = (rgb ushr 8) and 255
                val b = rgb and 255
                luma[x] = (((66*r + 129*g + 25*b + 128) shr 8) + 16).toByte()
                if ((y or x) and 1 == 0) {
                    uRow[x / 2] = (((-38*r - 74*g + 112*b + 128) shr 8) + 128).toByte()
                    vRow[x / 2] = (((112*r - 94*g - 18*b + 128) shr 8) + 128).toByte()
                }
            }
            writeRow(planes[0], y, luma)
            if (y % 2 == 0) {
                writeRow(planes[1], y / 2, uRow)
                writeRow(planes[2], y / 2, vRow)
            }
        }
    }

    private fun writeRow(plane: android.media.Image.Plane, row: Int, data: ByteArray) {
        val buffer = plane.buffer
        val offset = row * plane.rowStride
        val step = plane.pixelStride
        if (step == 1) {
            buffer.position(offset)
            buffer.put(data)
        } else {
            for (i in data.indices) buffer.put(offset + step * i, data[i])
        }
    }
}
