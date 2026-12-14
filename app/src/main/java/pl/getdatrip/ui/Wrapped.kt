package pl.getdatrip.ui

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import pl.getdatrip.*
import pl.getdatrip.ui.theme.LocalAppMotion
import java.io.File

private data class Story(val year: Int, val places: Int, val countries: Int, val days: Int,
                         val title: String, val labels: List<String>, val accent: Int)

@Composable internal fun WrappedPanel(state: AppState, stats: TravelStats) {
    val context = LocalContext.current
    val motion = LocalAppMotion.current
    val scope = rememberCoroutineScope()
    var year by rememberSaveable { mutableIntStateOf(stats.years.first()) }
    val trips = remember(stats,year) { stats.visits.filter { it.day/10000==year } }
    val places = remember(stats,year) { trips.mapNotNull { stats.index[it.placeId] }.distinctBy { it.id } }
    val countries = places.map { it.countryCode }.filter { c -> worldRegions.any { c in it } }.distinct().size
    val days = trips.distinctBy { it.day }.size
    val photos by key(year) { produceState<List<Pair<PlacePhoto,String>>>(emptyList(),year,stats,state.unlockedPlaces) {
        value=emptyList()
        val list = mutableListOf<Pair<PlacePhoto,String>>()
        val index = state.savedPlaces.associateBy { it.id }
        for (batch in places.chunked(40)) {
            val galleries = batch.mapNotNull { p ->
                val saved = index[p.id] ?: state.savedPhotoPlace(p) ?: return@mapNotNull null
                state.photoPlaceIds(saved.id) to p.name
            }
            state.placePhotos.load(galleries.flatMap { it.first }.toSet())
            for ((keys,name) in galleries) {
                state.placePhotos.photosFor(keys).take(4).forEach { list.add(it to name) }
                if (list.size >= 50) break
            }
            if (list.size >= 50) break
        }
        value=list.distinctBy { it.first.id }.take(50)
    } }
    var index by remember(year,photos) { mutableIntStateOf(0) }
    var playing by remember(year,photos,motion.enabled) { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    val current = photos.getOrNull(index)
    val cover = Story(year,places.size,countries,days,current?.second ?: word("Moje podróże","My travels"),
        listOf(word("Miejsca","Places"),word("Kraje","Countries"),word("Dni","Days")),state.accent.color.toArgb())
    var sharing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val bitmap by key(cover,current) { produceState<Bitmap?>(null) {
        error=false
        if(places.isEmpty()) return@produceState
        value=withContext(Dispatchers.Default) {
            val photo=current?.first?.loadBitmap(false)
            try { renderStory(cover,photo) } catch (_: OutOfMemoryError) { null } finally { photo?.recycle() }
        }
        error = value == null
    } }
    LaunchedEffect(playing,index,bitmap,owner) {
        if(playing && bitmap!=null && photos.isNotEmpty()) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                delay(4000)
                if (index >= photos.size) playing=false else index++
            }
        }
    }
    val progress=remember { Animatable(1f) }
    LaunchedEffect(bitmap,motion.enabled) {
        if (motion.enabled && bitmap != null) {
            progress.snapTo(0f)
            progress.animateTo(1f,tween(motion.duration(700)))
        } else progress.snapTo(1f)
    }
    Panel {
        Text("LogDeGlobe Wrapped",style=MaterialTheme.typography.titleLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            stats.years.forEach { y -> FilterChip(selected=year==y,onClick={year=y},label={Text(y.toString())}) }
        }
        if (places.isEmpty()) {
            Muted(word("Czekamy na pierwszą wizytę z datą w tym roku. Starsze stemple bez daty znajdziesz w paszporcie.",
                "Waiting for a dated visit this year. Undated stamps are in your passport."))
        } else {
            val image=bitmap
            Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max=300.dp).fillMaxWidth().aspectRatio(9f/16f),contentAlignment=Alignment.Center) {
                if(image!=null) Image(image.asImageBitmap(), "LogDeGlobe $year · ${places.size} / $countries / $days",
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha=.35f+.65f*progress.value
                        rotationZ=(1f-progress.value)*-4f
                        scaleX=.93f+.07f*progress.value
                        scaleY=scaleX
                    }.clip(RoundedCornerShape(24.dp)))
                else if (!error) CircularProgressIndicator()
            }
            if (photos.isNotEmpty()) {
                Muted(word("Zdjęcia z galerii odwiedzonych miejsc","Photos from the places you visited"))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    IconButton({playing=false;index=(index+photos.size)%(photos.size+1)}) { Icon(Icons.Rounded.ChevronLeft,word("Poprzednie","Previous")) }
                    Text(if (current==null) word("Bez zdjęcia","No photo") else "${index+1} / ${photos.size}")
                    if(motion.enabled) TextButton({
                        if(!playing && index==photos.size) index=0
                        playing=!playing
                    }) {
                        Icon(if(playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,null)
                        Text(if(playing) word("Pauza","Pause") else word("Pokaz","Play"))
                    }
                    IconButton({playing=false;index=(index+1)%(photos.size+1)}) { Icon(Icons.Rounded.ChevronRight,word("Następne","Next")) }
                }
            }
            if(error) Text(word("Nie udało się przygotować obrazu.","Could not prepare the image."))
            Button({
                if(image!=null) scope.launch {
                    playing=false
                    sharing=true
                    try {
                        val uri = withContext(Dispatchers.IO) {
                            val dir=File(context.cacheDir,"wrapped").apply { mkdirs() }
                            val cutoff = System.currentTimeMillis() - 24L*60*60*1000
                            dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
                            val file=File.createTempFile("LogDeGlobe-$year-", ".jpg",dir)
                            file.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG,94,it)) }
                            FileProvider.getUriForFile(context,context.packageName+".wrapped",file)
                        }
                        val intent=Intent(Intent.ACTION_SEND).apply {
                            type="image/jpeg"
                            putExtra(Intent.EXTRA_STREAM,uri)
                            clipData=ClipData.newRawUri("Wrapped",uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent,"LogDeGlobe Wrapped"))
                    } catch(e:CancellationException) { throw e } catch(_:Exception){error=true}
                    finally {sharing=false}
                }
            },Modifier.fillMaxWidth(),enabled=image!=null && !sharing) {
                Icon(Icons.Rounded.Share,null);Spacer(Modifier.width(6.dp))
                Text(word("Udostępnij obraz","Share image"))
            }
            Muted(word("Wybierz Instagram lub inną aplikację w menu telefonu.",
                "Choose Instagram or another app in your phone’s share menu."))
        }
    }
}

private fun renderStory(s:Story,photo:Bitmap?): Bitmap {
    val target=Bitmap.createBitmap(900,1600,Bitmap.Config.ARGB_8888)
    val canvas=AndroidCanvas(target)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    paint.shader=LinearGradient(0f,0f,900f,1540f,0xff0f1226.toInt(),0xff303253.toInt(),Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader=null
    fun label(value:String,x:Float,y:Float,size:Float,color:Int=-1,max:Float=800f) {
        paint.style=Paint.Style.FILL
        paint.color=color
        paint.textSize=size
        paint.typeface=Typeface.create("sans-serif", Typeface.BOLD)
        val short = if(value.length>42) value.take(40)+"…" else value
        if(paint.measureText(short)>max) paint.textSize=size*max/paint.measureText(short)
        canvas.drawText(short,x,y,paint)
    }
    label("LogDeGlobe   /   WRAPPED",56f,100f,35f,s.accent)
    label(s.year.toString(),40f,353f,286f)
    if(photo!=null) {
        val scale=maxOf(790f/photo.width,700f/photo.height)
        paint.shader=BitmapShader(photo,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(scale,scale);postTranslate(450f-photo.width*scale/2f,768f-photo.height*scale/2f)
            })
        }
        canvas.drawRoundRect(55f,418f,845f,1118f,58f,58f,paint)
        paint.shader=null
    } else {
        paint.color=s.accent
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=10f
        canvas.save()
        canvas.rotate(-16f,450f,768f)
        for (i in 1..4) canvas.drawOval(450f-i*80f,448f,450f+i*80f,1088f,paint)
        for (i in -2..2) {
            val w=kotlin.math.sqrt(320f*320-i*i*110*110)
            canvas.drawLine(450f-w,768f+i*110,450f+w,768f+i*110,paint)
        }
        canvas.restore()
    }
    label(s.title,55f,1220f,64f)
    paint.color=s.accent
    canvas.drawRoundRect(55f,1296f,845f,1530f,50f,50f,paint)
    listOf(s.places,s.countries,s.days).forEachIndexed { i,count ->
        val x=91f+i*261f
        label(count.toString(),x,1422f,90f,0xff12162b.toInt(),195f)
        label(s.labels[i],x,1486f,33f,0xff12162b.toInt(),209f)
    }
    return target
}
