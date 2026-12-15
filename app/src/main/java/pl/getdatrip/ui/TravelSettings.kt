package pl.getdatrip.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import pl.getdatrip.*
import pl.getdatrip.ui.theme.*

@Composable
internal fun TravelBackdrop(state: AppState, visible: Boolean, behindIntro: Boolean) {
    val context = LocalContext.current
    val style = state.journal.background
    val motion = LocalAppMotion.current
    val playing = visible && !behindIntro && motion.enabled && state.journal.animateBackground
    // Keep the phase across the map tab, without rendering or ticking under the map.
    val phase = rememberRibbonPhase(playing)
    if (!visible) return
    if (style == Backdrop.Photo) {
        val image by produceState<ImageBitmap?>(null, state.journal.wallpaperVersion) {
            value = withContext(Dispatchers.IO) {
                try {
                    BitmapFactory.decodeFile(wallpaper(context).path, BitmapFactory.Options().apply {
                        inSampleSize = if (motion.lightweight) 2 else 1
                    })?.asImageBitmap()
                } catch (_: OutOfMemoryError) { null }
            }
        }
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .36f) }
    }
    GlobeBackdrop(state.accent, style, phase, playing, Modifier.fillMaxSize())
}

@Composable internal fun StyleSettings(state: AppState) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val book=state.journal
    val motion = LocalAppMotion.current
    var preview by remember { mutableStateOf(false) }
    if (preview) LaunchPreview(state, state.appIcon) { preview = false }
    var error by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    val photo=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null) scope.launch {
            loading=true
            error=false
            try {
                setWallpaperPhoto(ctx,uri)
                book.chooseBackdrop(Backdrop.Photo)
            } catch(e:CancellationException){throw e} catch(_:Exception){error=true}
            catch(_:OutOfMemoryError){error=true} finally { loading=false }
        }
    }
    Panel {
        Row(Modifier.fillMaxWidth().toggleable(state.seasonal, role = Role.Switch,
            onValueChange = state::enableSeasonal), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(androidx.compose.ui.res.painterResource(state.appIcon.drawable), null, Modifier.size(44.dp))
            Column(Modifier.weight(1f)) {
                Text(word("Ikona sezonowa","Seasonal icon"), fontWeight = FontWeight.Bold)
                Muted(state.appIcon.label(state.language))
            }
            Switch(state.seasonal, null)
        }
        HorizontalDivider()
        Text(word("Tło aplikacji","App background"),fontWeight=FontWeight.Bold)
        val labels=listOf(word("Paski","Ribbons"),word("Zorza","Aurora"),word("Zachód","Sunset"),word("Moje zdjęcie","My photo"))
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Backdrop.entries.forEach { style ->
                FilterChip(book.background==style,{
                    if(style==Backdrop.Photo) photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    else book.chooseBackdrop(style)
                },label={Text(labels[style.ordinal])}, enabled=!loading)
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error) Muted(word("Nie udało się otworzyć zdjęcia. Limit 12 MB.","Could not open photo. Limit 12 MB."))
        if (book.background==Backdrop.Photo) TextButton({
            book.chooseBackdrop(Backdrop.Stripes)
            wallpaper(ctx).delete()
        }) { Text(word("Usuń zdjęcie tła","Remove background photo")) }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .toggleable(value = book.animateBackground, role = Role.Switch,
                    onValueChange = book::changeBackgroundMotion),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(word("Animacje tła","Background animations"), style = MaterialTheme.typography.titleMedium)
                val hint = if (motion.enabled) word("Zatrzymaj tło bez zmiany animacji startowej.","Pause the background without changing the launch animation.")
                    else word("Animacje są wyłączone w aplikacji lub w systemie.","Animations are disabled in the app or system settings.")
                Text(hint, style = MaterialTheme.typography.bodySmall, color = GetDaTripDesign.colors.mutedText)
            }
            Switch(checked = book.animateBackground, onCheckedChange = null)
        }
        HorizontalDivider(color = GetDaTripDesign.colors.line.copy(alpha = .55f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(word("Animacja startowa","Launch animation"), Modifier.weight(1f), fontWeight = FontWeight.Bold)
            if (motion.enabled && book.intro != Startup.Off) {
                TextButton(onClick = { preview = true }) {
                    Icon(Icons.Rounded.PlayCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(word("Podgląd","Preview"))
                }
            }
        }
        val names=listOf(word("Paski","Ribbons"),word("Orbita","Orbit"), word("Wyłączona","Off"))
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Startup.entries.forEach { value ->
                FilterChip(book.intro==value,{book.chooseIntro(value)},label={Text(names[value.ordinal])})
            }
        }
    }
}

// Keep the document launchers and transfer job alive when the lazy list scrolls.
@Composable internal fun rememberBackupPanel(state:AppState): @Composable () -> Unit {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by rememberSaveable { mutableStateOf("") }
    val error=word("Sprawdź plik i wolne miejsce. Zapisane dane nie są usuwane.",
        "Check the file and available storage. Existing data is kept.")
    val success=word("Gotowe. Liczba zdjęć","Done. Photos processed")
    fun transfer(uri:Uri,restore:Boolean) {
        if(busy) return
        busy=true
        status=""
        scope.launch {
            try {
                val count=if(restore) state.importTravel(context,uri) else state.exportTravel(context,uri)
                status="$success · $count"
            } catch(e:CancellationException){throw e}
            catch(_:Exception){status=error}
            catch(_:OutOfMemoryError){status=error}
            finally {busy=false}
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let { dest -> transfer(dest,false) } }
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending=it }
    val panel: @Composable () -> Unit = { Panel {
        Text(word("Kopia zapasowa","Backup"),style=MaterialTheme.typography.titleMedium)
        Muted(word("Plik ZIP zawiera listę miejsc, plany, współrzędne i zdjęcia. Przechowuj go prywatnie. Punkty i stemple zostają na urządzeniu.",
            "The ZIP contains saved places, plans, coordinates and photos. Keep it private. Points and stamps stay on this device."))
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            FilledTonalButton({save.launch("LogDeGlobe-${localDay()}.zip")},enabled=!busy) { Text(word("Zapisz ZIP","Save ZIP")) }
            OutlinedButton({open.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))},enabled=!busy) {
                Text(word("Przywróć","Restore"))
            }
        }
        if(busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Muted(word("Pozostań w ustawieniach do końca operacji.","Stay in Settings until the operation finishes."))
        }
        if(status.isNotEmpty()) Text(status)
    } }
    pending?.let { file ->
        TripDialog(onDismissRequest={pending=null},title={Text(word("Połączyć dane?","Merge data?"))},
            text={Text(word("Nowe miejsca i zdjęcia zostaną dodane do obecnych. Import nie przyznaje punktów.",
                "New places and photos will be added to your collection. Imports do not award points."))},
            confirmButton={ TextButton({ pending=null;transfer(file,true) }) { Text(word("Połącz","Merge")) }},
            dismissButton={TextButton({pending=null}){Text(word("Anuluj","Cancel"))}})
    }
    return panel
}

@Composable internal fun FrameRing(frame:Frame,content:@Composable ()->Unit) {
    if(frame==Frame.Plain) { content();return }
    val colors=when(frame) {
        Frame.Aurora -> listOf(Color(0xFF76FFD0),Color(0xFF40B5FF),Color(0xFFAB66FF))
        Frame.Meridian -> listOf(Color(0xFFFAE3AA),Color(0xFFFF9155),Color(0xFFED4A74))
        Frame.Tide -> listOf(Color(0xFF59F5D7),Color(0xFF386BFF))
        Frame.Solar -> listOf(Color(0xFFFFD848),Color(0xFFFF6737))
        Frame.Dusk -> listOf(Color(0xFFF878DB),Color(0xFF6947FF))
        else -> listOf(Color.White,Color.White,Color(0xFFED1B3D),Color(0xFFED1B3D))
    }
    Box(Modifier.border(3.dp,Brush.verticalGradient(colors),CircleShape).padding(5.dp),contentAlignment=Alignment.Center) {content()}
}

@Composable internal fun FrameShop(state:AppState, onPick:(Frame)->Unit) {
    Panel {
        val names=listOf(word("Bez ramki","No frame"),word("Ocean","Ocean"),word("Zmierzch","Dusk"),word("Słońce","Sun"),word("Polska","Poland"),word("Zorza","Aurora"),word("Południk","Meridian"))
        Text(word("Ramki profilowe","Profile frames"),style=MaterialTheme.typography.titleLarge)
        Frame.entries.forEach { frame ->
            val owned=state.ownsFrame(frame)
            if (frame.secret && !owned) return@forEach
            val selected=state.frame==frame
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                FrameRing(frame) { Icon(Icons.Rounded.Person,null,Modifier.size(29.dp)) }
                Text(names[frame.ordinal],Modifier.weight(1f))
                if (!owned && frame!=Frame.Poland && state.prices.frame<FRAME_PRICE) OldPrice(FRAME_PRICE)
                FilledTonalButton({onPick(frame)},enabled=!selected && (owned || (frame!=Frame.Poland && state.pointBalance>=state.prices.frame))) {
                    Text(when {
                        selected -> "✓"
                        owned -> word("Wybierz","Select")
                        frame==Frame.Poland -> "${state.verified.mapNotNull(::province).distinct().size}/16"
                        else -> "${state.prices.frame} "+word("pkt","pts")
                    })
                }
            }
        }
    }
}
