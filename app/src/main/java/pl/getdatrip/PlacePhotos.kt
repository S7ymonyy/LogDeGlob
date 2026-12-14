package pl.getdatrip

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val MAX_PLACE_PHOTOS = 12

data class PlacePhoto(
    val id: String,
    val file: File,
    val thumbnail: File,
    val width: Int,
    val height: Int,
)

data class PhotoImportResult(val added: Int, val failed: Int)

suspend fun PlacePhoto.loadBitmap(thumbnail: Boolean = true): Bitmap? = withContext(Dispatchers.IO) {
    val image = if (thumbnail) this@loadBitmap.thumbnail else file
    try {
        BitmapFactory.decodeFile(image.absolutePath)
    } catch (_: RuntimeException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}

internal class PlacePhotoStore(context: Context) {
    private val appContext = context.applicationContext
    private val root by lazy { File(appContext.noBackupFilesDir, "place_photos_v1") }
    private val lock = Mutex()
    private var galleries by mutableStateOf<Map<String, List<PlacePhoto>>>(emptyMap())

    fun photosFor(placeIds: Set<String>): List<PlacePhoto> = placeIds.asSequence()
        .flatMap { galleries[galleryKey(it)].orEmpty().asSequence() }
        .sortedByDescending(PlacePhoto::id)
        .toList()

    suspend fun load(placeIds: Set<String>) = withContext(Dispatchers.IO) {
        lock.withLock { loadIfNeeded(placeIds) }
    }

    suspend fun add(placeId: String, placeIds: Set<String>, uris: List<Uri>): PhotoImportResult =
        withContext(Dispatchers.IO) {
            lock.withLock {
                loadIfNeeded(placeIds)
                val remaining = (MAX_PLACE_PHOTOS - photosFor(placeIds).size).coerceAtLeast(0)
                val key = galleryKey(placeId)
                val additions = mutableListOf<PlacePhoto>()
                try {
                    for (uri in uris.asSequence().distinct().take(MAX_PLACE_PHOTOS)) {
                        if (additions.size == remaining) break
                        currentCoroutineContext().ensureActive()
                        val photo = try {
                            importPhoto(File(root, key), uri)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            null
                        } catch (_: OutOfMemoryError) {
                            null
                        }
                        if (photo != null) additions.add(photo)
                    }
                } finally {
                    if (additions.isNotEmpty()) galleries = galleries + (key to (galleries[key].orEmpty() + additions))
                }
                PhotoImportResult(additions.size, uris.size - additions.size)
            }
        }

    suspend fun remove(placeIds: Set<String>, photoId: String): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            loadIfNeeded(placeIds)
            val key = placeIds.asSequence().map(::galleryKey).firstOrNull { gallery ->
                galleries[gallery].orEmpty().any { it.id == photoId }
            } ?: return@withLock false
            val photos = galleries.getValue(key)
            val directory = photos.first { it.id == photoId }.file.parentFile ?: return@withLock false
            val discarded = File(directory.parentFile, ".${directory.name}.discarded")
            if (!directory.renameTo(discarded)) return@withLock false

            galleries = galleries + (key to photos.filterNot { it.id == photoId })
            discarded.deleteRecursively()
            true
        }
    }

    private fun loadIfNeeded(placeIds: Set<String>) {
        val needed = placeIds.asSequence().map(::galleryKey).filterNot { it in galleries }
            .associateWith { key ->
                File(root, key).listFiles().orEmpty().mapNotNull { record ->
                    if (record.name.startsWith('.')) {
                        record.deleteRecursively()
                        null
                    } else {
                        readPhoto(record)
                    }
                }
            }
        if (needed.isNotEmpty()) galleries = galleries + needed
    }

    private suspend fun importPhoto(directory: File, uri: Uri): PlacePhoto? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        if (!directory.isDirectory && !directory.mkdirs()) return null

        val timestamp = System.currentTimeMillis().coerceAtLeast(0).toString().padStart(13, '0')
        val id = "$timestamp-${UUID.randomUUID()}"
        val pending = File(directory, ".$id.pending")
        if (!pending.mkdir()) return null
        try {
            val source = File(pending, "source")
            copyImage(uri, source)
            val bitmap = decodeImport(source) ?: return null
            try {
                writeJpeg(bitmap, File(pending, FULL_PHOTO_NAME), quality = 87)
                val size = fit(bitmap.width, bitmap.height, THUMBNAIL_EDGE)
                val thumbnail = Bitmap.createScaledBitmap(bitmap, size.first, size.second, true)
                try {
                    writeJpeg(thumbnail, File(pending, THUMBNAIL_NAME), quality = 76)
                } finally {
                    if (thumbnail !== bitmap) thumbnail.recycle()
                }
                currentCoroutineContext().ensureActive()
                if (!source.delete()) return null
                val prepared = File(directory, id)
                if (!pending.renameTo(prepared)) return null
                return PlacePhoto(id, File(prepared, FULL_PHOTO_NAME), File(prepared, THUMBNAIL_NAME), bitmap.width, bitmap.height)
            } finally {
                bitmap.recycle()
            }
        } finally {
            pending.deleteRecursively()
        }
    }

    // Sharing is a separate, explicit picker action. Never forward the source
    // file, its name, EXIF (including GPS) or a gallery identifier.
    suspend fun prepareGroupPhoto(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val source = File.createTempFile("share-", ".tmp", appContext.cacheDir)
        val decoded = try {
            copyImage(uri, source)
            decodeImport(source) ?: throw IOException("Unsupported photo")
        } finally {
            source.delete()
        }
        try {
            val output = ByteArrayOutputStream()
            for (edge in intArrayOf(ALBUM_EDGE, 640, 400)) {
                val size = fit(decoded.width, decoded.height, edge)
                val small = Bitmap.createScaledBitmap(decoded, size.first, size.second, true)
                try {
                    for (quality in intArrayOf(85, 68, 51)) {
                        currentCoroutineContext().ensureActive()
                        output.reset()
                        if (small.compress(Bitmap.CompressFormat.JPEG, quality, output) &&
                            output.size() in 1..ALBUM_MAX_BYTES) return@withContext output.toByteArray()
                    }
                } finally {
                    if (small !== decoded) small.recycle()
                }
            }
            throw IOException("Photo cannot be compressed")
        } finally {
            decoded.recycle()
        }
    }

    private suspend fun copyImage(uri: Uri, target: File) {
        val source = appContext.contentResolver.openInputStream(uri) ?: throw IOException("Photo cannot be opened")
        source.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var bytes = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    bytes += read
                    if (bytes > MAX_INPUT_BYTES) throw IOException("Photo is too large")
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    suspend fun installBackup(images: List<Pair<Int, File>>, ids: List<String>): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            var count = 0
            images.forEach { (index, file) ->
                currentCoroutineContext().ensureActive()
                val parent = File(root, galleryKey(ids[index]))
                val target = File(parent, file.nameWithoutExtension)
                if (target.exists()) return@forEach
                val temp = File(parent, "." + target.name + ".pending")
                check(temp.mkdirs())
                try {
                    val bitmap = decodeImport(file) ?: error("Invalid photo")
                    try {
                        val size = fit(bitmap.width, bitmap.height, THUMBNAIL_EDGE)
                        val preview = Bitmap.createScaledBitmap(bitmap,size.first,size.second,true)
                        try { writeJpeg(preview, File(temp, THUMBNAIL_NAME), quality=76) }
                        finally { if (preview !== bitmap) preview.recycle() }
                    } finally { bitmap.recycle() }
                    file.copyTo(File(temp,FULL_PHOTO_NAME))
                    check(temp.renameTo(target))
                    galleries = galleries - parent.name
                    count++
                } finally { temp.deleteRecursively() }
            }
            count
        }
    }

    private fun readPhoto(directory: File): PlacePhoto? {
        if (!directory.isDirectory || !directory.name.isPhotoId()) return null
        val full = File(directory, FULL_PHOTO_NAME)
        val preview = File(directory, THUMBNAIL_NAME)
        if (!full.isFile) return null
        val bounds = imageBounds(full) ?: return null
        return PlacePhoto(directory.name, full, preview.takeIf(File::isFile) ?: full, bounds.first, bounds.second)
    }
}

private const val ALBUM_MAX_BYTES = 160 * 1024
private const val ALBUM_EDGE = 960

internal suspend fun albumBitmap(bytes: ByteArray, thumbnail: Boolean): Bitmap? = withContext(Dispatchers.IO) {
    if (bytes.size !in 1..ALBUM_MAX_BYTES) return@withContext null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..ALBUM_EDGE || bounds.outHeight !in 1..ALBUM_EDGE ||
        bounds.outMimeType != "image/jpeg") return@withContext null
    val options = BitmapFactory.Options().apply {
        inSampleSize = if (thumbnail && maxOf(bounds.outWidth, bounds.outHeight) > 480) 2 else 1
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

private const val MAX_INPUT_BYTES = 12 * 1024 * 1024
private const val MAX_SOURCE_PIXELS = 100_000_000L
private const val PHOTO_EDGE = 1600
private const val THUMBNAIL_EDGE = 320
private const val FULL_PHOTO_NAME = "photo.jpg"
private const val THUMBNAIL_NAME = "preview.jpg"

private fun galleryKey(placeId: String): String = MessageDigest.getInstance("SHA-256")
    .digest(placeId.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

private fun String.isPhotoId(): Boolean {
    val timestamp = substringBefore('-')
    val uuid = substringAfter('-', "")
    return timestamp.toLongOrNull() != null && runCatching { UUID.fromString(uuid).toString() == uuid }.getOrDefault(false)
}

internal fun imageBounds(file: File): Pair<Int, Int>? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    if (options.outWidth.toLong() * options.outHeight > MAX_SOURCE_PIXELS) return null
    return options.outWidth to options.outHeight
}

internal fun decodeImport(source: File): Bitmap? {
    val (width, height) = imageBounds(source) ?: return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return ModernPhotoDecoder.decode(source)

    val orientation = try {
        ExifInterface(source.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }
    var sample = 1
    while (maxOf(width, height) / sample > PHOTO_EDGE * 3 / 2) sample *= 2
    val bitmap = BitmapFactory.decodeFile(source.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return null
    val transform = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> transform.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> transform.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> transform.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            transform.setRotate(90f)
            transform.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> transform.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            transform.setRotate(270f)
            transform.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> transform.setRotate(270f)
    }
    val scale = (PHOTO_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1f)
    transform.postScale(scale, scale)
    if (transform.isIdentity) return bitmap

    var oriented: Bitmap? = null
    try {
        oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
        return oriented
    } finally {
        if (oriented !== bitmap) bitmap.recycle()
    }
}

@RequiresApi(Build.VERSION_CODES.P)
private object ModernPhotoDecoder {
    fun decode(file: File): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val target = fit(info.size.width, info.size.height, PHOTO_EDGE)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSize(target.first, target.second)
    }
}

private fun fit(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
    val scale = (maxEdge.toDouble() / maxOf(width, height)).coerceAtMost(1.0)
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

internal fun writeJpeg(bitmap: Bitmap, file: File, quality: Int) {
    FileOutputStream(file).use { output ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) throw IOException("Photo could not be saved")
        output.fd.sync()
    }
}
