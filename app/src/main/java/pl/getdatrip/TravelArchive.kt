package pl.getdatrip

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.*
import java.util.UUID
import java.util.zip.*
import kotlinx.coroutines.*
import org.json.*
import pl.getdatrip.data.Place
import pl.getdatrip.data.DEVICE_PLACE_ID

private const val TOTAL_LIMIT = 1024L * 1024 * 1024
private const val INFO_LIMIT = 8 * 1024 * 1024
private const val IMAGE_LIMIT = 12 * 1024 * 1024
private const val MAX_PLACES = 10000
private const val MAX_IMAGES = 20000
private val pathPattern = Regex("images/([0-9]{1,5})/([0-9]{13}-[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}[.]jpg)")

private suspend fun copyLimited(input: InputStream, output: OutputStream, limit: Long): Long {
    val buffer=ByteArray(32768)
    var total=0L
    while(true) {
        currentCoroutineContext().ensureActive()
        val n=input.read(buffer)
        if(n<0) return total
        total+=n
        require(total<=limit)
        output.write(buffer,0,n)
    }
}

internal suspend fun AppState.exportTravel(context: Context, target: Uri): Int {
    val places=savedPlaces
    val wishes=wishlist
    require(places.size<=MAX_PLACES && wishes.size<=MAX_PLACES)
    val galleries=places.map { photoPlaceIds(it.id) }
    return withContext(Dispatchers.IO) {
        var count=0
        var total=0L
        val info=JSONObject().put("format","LogDeGlobe-1").put("places",JSONArray(places.map { it.toJson() }))
            .put("wishes",JSONArray(wishes.map { it.toJson() })).toString().toByteArray()
        require(info.size<=INFO_LIMIT)
        require(target.scheme=="content")
        ZipOutputStream(requireNotNull(context.contentResolver.openOutputStream(target,"wt")).buffered()).use { out ->
            out.putNextEntry(ZipEntry("journal.json"))
            out.write(info)
            out.closeEntry()
            out.setLevel(0)
            galleries.forEachIndexed { index,keys ->
                placePhotos.load(keys)
                placePhotos.photosFor(keys).distinctBy { it.id }.forEach { photo ->
                    val path="images/$index/${photo.id}.jpg"
                    require(++count<=MAX_IMAGES && pathPattern.matches(path))
                    out.putNextEntry(ZipEntry(path))
                    total+=photo.file.inputStream().use { copyLimited(it,out,minOf(IMAGE_LIMIT.toLong(),TOTAL_LIMIT-total)) }
                    out.closeEntry()
                }
            }
            out.putNextEntry(ZipEntry("complete"))
            out.write(count.toString().toByteArray())
            out.closeEntry()
        }
        count
    }
}

internal suspend fun AppState.importTravel(context: Context, source: Uri): Int = withContext(Dispatchers.IO) {
    require(source.scheme=="content")
    val dir=File(context.cacheDir,"restore-"+UUID.randomUUID())
    check(dir.mkdir())
    try {
        val images=mutableListOf<Pair<Int,File>>()
        var total=0L
        val (places,wishes)=ZipInputStream(requireNotNull(context.contentResolver.openInputStream(source)).buffered()).use { input ->
            require(input.nextEntry?.name=="journal.json")
            val text=ByteArrayOutputStream()
            copyLimited(input,text,INFO_LIMIT.toLong())
            val manifest=JSONObject(text.toString("UTF-8"))
            require(manifest.getString("format")=="LogDeGlobe-1")
            fun decode(key: String): List<Place> {
                val rows=manifest.getJSONArray(key)
                require(rows.length()<=MAX_PLACES)
                return (0 until rows.length()).map { i ->
                    val place=requireNotNull(rows.getJSONObject(i).toPlace())
                    require(place.id!=DEVICE_PLACE_ID && place.id.length<=256 && place.name.length<=200 &&
                        place.region.length<=512 && place.countryName.length<=200 && place.countryCode.length<=3 &&
                        place.localityId.length<=128 && place.localityAliases.size<=64 &&
                        place.localityAliases.all { it.length<=200 } && place.subdivisionCode.length<=40)
                    place
                }.also { list -> require(list.distinctBy { it.id }.size==list.size) }
            }
            val saved=decode("places")
            val planned=decode("wishes")
            while (true) {
                val entry=requireNotNull(input.nextEntry)
                if (entry.name=="complete") {
                    val count=ByteArrayOutputStream()
                    copyLimited(input,count,10)
                    require(count.toString("UTF-8").toInt()==images.size && input.nextEntry==null)
                    break
                }
                val match=requireNotNull(pathPattern.matchEntire(entry.name))
                val index=match.groupValues[1].toInt()
                require(index in saved.indices && images.size<MAX_IMAGES)
                val image=File(dir,match.groupValues[2])
                require(image.createNewFile())
                total+=image.outputStream().use { copyLimited(input,it,minOf(IMAGE_LIMIT.toLong(),TOTAL_LIMIT-total)) }
                val (w,h)=requireNotNull(imageBounds(image))
                require(maxOf(w,h)<=2400)
                val probe=decodeImport(image) ?: error("Invalid image")
                probe.recycle()
                images.add(index to image)
            }
            saved to planned
        }
        val ids=withContext(Dispatchers.Main.immediate) { mergeImported(places,wishes) }
        placePhotos.installBackup(images,ids)
    } finally { dir.deleteRecursively() }
}

internal fun wallpaper(context: Context) = File(context.noBackupFilesDir,"wallpaper.jpg")

internal suspend fun setWallpaperPhoto(context: Context, source: Uri) = withContext(Dispatchers.IO) {
    require(source.scheme=="content")
    val tmp=File.createTempFile("photo",".tmp",context.cacheDir)
    try {
        requireNotNull(context.contentResolver.openInputStream(source)).use { input ->
            tmp.outputStream().use { copyLimited(input,it,IMAGE_LIMIT.toLong()) }
        }
        val image=decodeImport(tmp) ?: error("Invalid wallpaper")
        val file=AtomicFile(wallpaper(context))
        try {
            val stream=file.startWrite()
            try {
                check(image.compress(android.graphics.Bitmap.CompressFormat.JPEG,87,stream))
                file.finishWrite(stream)
            } catch (e: Throwable) {
                file.failWrite(stream)
                throw e
            }
        } finally { image.recycle() }
    } finally { tmp.delete() }
}
