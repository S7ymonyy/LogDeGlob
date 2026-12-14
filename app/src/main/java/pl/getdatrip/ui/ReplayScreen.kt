package pl.getdatrip.ui

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import pl.getdatrip.*
import pl.getdatrip.data.Place
import pl.getdatrip.ui.theme.*
import kotlin.math.roundToInt

@Composable
private fun PlaceCover(state: AppState, place: Place, modifier: Modifier) {
    val bitmap by key(place.id) { produceState<Bitmap?>(null, place) {
        state.loadPlacePhotos(place)
        value = state.photosFor(place).firstOrNull()?.loadBitmap()
    } }
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(GetDaTripDesign.colors.accent.copy(.15f)),
        contentAlignment = Alignment.Center) {
        if (bitmap == null) Icon(Icons.Rounded.LocationOn, null, tint = GetDaTripDesign.colors.accent)
        else Image(bitmap!!.asImageBitmap(), place.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun Memories(state: AppState, visits: List<TripStop>, open: (Place) -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.History, null, tint = GetDaTripDesign.colors.accent)
            Text(word("Rok temu tutaj", "A year ago today"), style = MaterialTheme.typography.titleLarge)
        }
        Muted(dateLabel(visits.first().day))
        visits.forEach { (place) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { open(place) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaceCover(state, place, Modifier.size(72.dp))
                Column(Modifier.weight(1f)) {
                    Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Muted(place.displayCountry(state.language))
                }
                Icon(Icons.Rounded.ChevronRight, null)
            }
        }
        if (visits.any { state.photosFor(it.place).isNotEmpty() })
            Muted(word("Zdjęcia z galerii odwiedzonych miejsc", "Photos from the places you visited"))
    }
}

@Composable
internal fun ReplayScreen(state: AppState, stops: List<TripStop>, back: () -> Unit) {
    BackHandler(onBack = back)
    val days = remember(stops) { stops.groupBy { it.day }.toSortedMap() }
    var start by rememberSaveable { mutableIntStateOf(days.firstKey()) }
    var end by rememberSaveable { mutableIntStateOf(days.lastKey()) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    val visitRange = remember(stops, start, end) { stops.filter { it.day in start..end } }
    var exporting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().opening()) {
        PageTitle(word("Odtwórz podróż", "Replay trip"), back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (first in listOf(true, false)) {
                    OutlinedButton({ pickingStart = first }, Modifier.weight(1f), enabled = !exporting,
                        contentPadding = PaddingValues(8.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (first) word("Od", "From") else word("Do", "To"), style = MaterialTheme.typography.labelMedium)
                            Text(dateLabel(if (first) start else end))
                        }
                    }
                }
            }
            if (visitRange.isNotEmpty()) key(start, end) {
                ReplayPlayer(state, visitRange, exporting) { exporting = it }
            } else Muted(word("Potrzebujesz wizyty z datą.", "Record a dated visit first."))
        }
    }
    pickingStart?.let { first ->
        val chosen = if (first) start else end
        val dates = remember(days) { days.keys.toList() }
        Dialog(onDismissRequest = { pickingStart = null }) {
            Column(Modifier.menuSurface().padding(16.dp)) {
                Text(if (first) word("Od", "From") else word("Do", "To"), style = MaterialTheme.typography.headlineSmall)
                LazyColumn(Modifier.weight(1f, fill = false),
                    state = rememberLazyListState(dates.indexOf(chosen).coerceAtLeast(0))) {
                    items(dates) { date ->
                        Row(Modifier.fillMaxWidth().clickable {
                            if (first) { start = date; end = maxOf(date, end) }
                            else { end = date; start = minOf(start, date) }
                            pickingStart = null
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(dateLabel(date), fontWeight = FontWeight.Bold)
                                Text(days.getValue(date).joinToString(" · ") { it.place.name },
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (date == chosen) Icon(Icons.Rounded.Check, null)
                        }
                    }
                }
                TextButton({ pickingStart = null }, Modifier.align(Alignment.End)) { Text(word("Anuluj", "Cancel")) }
            }
        }
    }
}

@Composable
private fun ReplayPlayer(state: AppState, stops: List<TripStop>, exporting: Boolean, setExport: (Boolean) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val motion = LocalAppMotion.current
    val scope = rememberCoroutineScope()
    val dark = GetDaTripDesign.darkTheme
    val color = state.accent.color.toArgb()
    var map by remember { mutableStateOf<ReplayMap?>(null) }
    var drawing by remember { mutableStateOf<RouteDrawing?>(null) }
    var showPhotos by rememberSaveable { mutableStateOf(true) }
    var clock by rememberSaveable { mutableFloatStateOf(0f) }
    var playing by remember { mutableStateOf(motion.enabled && stops.size > 1) }
    var saving by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf(false) }
    val index by remember(stops) { derivedStateOf { clock.toInt().coerceIn(stops.indices) } }
    val stop = stops[index]
    val count = stops.size
    val closeToEnd = index == stops.lastIndex
    LaunchedEffect(playing, motion, owner, drawing, stops) {
        if (!playing || !motion.enabled || drawing == null) return@LaunchedEffect
        val pace = motion.speed / 100f / motion.systemDurationScale.coerceAtLeast(.25f)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = 0L
            while (clock < count) {
                val now = withFrameNanos { it }
                if (last > 0) clock = (clock + ((now - last) / 1_000_000_000f).coerceIn(0f, .22f) * pace / 2.2f).coerceAtMost(count.toFloat())
                last = now
                if (motion.lightweight) delay(30)
            }
            playing = false
        }
    }
    LaunchedEffect(motion.enabled, count) {
        if (!motion.enabled || count == 1) playing = false
        clock = clock.coerceIn(0f, count.toFloat())
    }

    Panel {
        Box(Modifier.fillMaxWidth().aspectRatio(1.34f).clip(RoundedCornerShape(18.dp))) {
            key(stops, dark, color) {
                AndroidView(factory = { ctx ->
                    ReplayMap(ctx, stops, dark) { ready ->
                        map = ready
                        drawing = ready.route(color)
                    }.also { it.onResume() }
                }, modifier = Modifier.fillMaxSize(), onReset = null, onRelease = {
                    if (map === it) { map = null; drawing = null }
                    it.release()
                })
            }
            Canvas(Modifier.matchParentSize()) {
                drawing?.draw(drawContext.canvas.nativeCanvas, routePosition(clock, count))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (showPhotos) PlaceCover(state, stop.place, Modifier.size(72.dp))
            Column(Modifier.weight(1f)) {
                Muted(dateLabel(stop.day) + "   ·   ${index + 1} / $count")
                Text(stop.place.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Muted(stop.place.displayCountry(state.language))
            }
        }
        if (count > 1) {
            ReplaySlider(count, { clock }, !exporting) { playing = false; clock = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ playing = false; clock = (index - 1).toFloat() }, enabled = index > 0 && !exporting) {
                    Icon(Icons.Rounded.SkipPrevious, word("Poprzednie", "Previous"))
                }
                if (motion.enabled) FilledIconButton({
                    if (!playing && closeToEnd) clock = 0f
                    playing = !playing
                }, enabled = !exporting) {
                    Icon(if (playing) Icons.Rounded.Pause else if (closeToEnd) Icons.Rounded.Replay else Icons.Rounded.PlayArrow,
                        if (playing) word("Pauza", "Pause") else word("Odtwórz podróż", "Replay trip"))
                }
                IconButton({ playing = false; clock = (index + 1).toFloat() }, enabled = !closeToEnd && !exporting) {
                    Icon(Icons.Rounded.SkipNext, word("Następne", "Next"))
                }
            }
        }
        Muted(word("Linia łączy miejscowości w kolejności wizyt. Trasa jest przybliżona.", "The line connects visits and only approximates your route."))
    }
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(word("Zdjęcia z galerii miejsc", "Place photos"), Modifier.weight(1f))
            Switch(showPhotos, { showPhotos = it }, enabled = !exporting)
        }
        Muted(word("Film zawiera miejsca i daty. Zdjęcia mogą pochodzić z innych wizyt.",
            "The video includes places and dates. Photos may be from other visits."))
        if (exporting) LinearProgressIndicator({ saving }, Modifier.fillMaxWidth())
        if (error) Muted(word("Nie udało się utworzyć filmu.", "Could not create the video."))
        Button({
            val view = map ?: return@Button
            playing = false
            saving = 0f
            setExport(true)
            error = false
            scope.launch {
                try {
                    val snapshot = view.snapshot(color)
                    val file = try {
                        exportTrip(context, snapshot, stops, state, showPhotos, color) { saving = it }
                    } finally { snapshot.image.recycle() }
                    ensureActive()
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".wrapped", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri("LogDeGlobe", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "LogDeGlobe"))
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { error = true }
                catch (_: OutOfMemoryError) { error = true }
                finally { setExport(false) }
            }
        }, Modifier.fillMaxWidth(), enabled = !exporting && map != null) {
            Icon(Icons.Rounded.Movie, null)
            Spacer(Modifier.width(8.dp))
            Text(word("Udostępnij film", "Share video") + " · MP4")
        }
    }
}

// Limit frame-by-frame recomposition to the slider and the draw pass.
@Composable
private fun ReplaySlider(count: Int, clock: () -> Float, enabled: Boolean, seek: (Float) -> Unit) {
    Slider(value = routePosition(clock(), count), onValueChange = { seek(it.roundToInt().toFloat()) },
        valueRange = 0f..(count - 1).toFloat(), enabled = enabled)
}
