package pl.getdatrip.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.util.*
import kotlinx.coroutines.*
import pl.getdatrip.*
import pl.getdatrip.ui.theme.GetDaTripDesign

private fun trackTime(s: Long) = "%02d:%02d:%02d".format(Locale.ROOT,s/3600,s/60%60,s%60)
@Composable private fun LiveStats(current: Recording) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(current.time) {
        while (true) { now = SystemClock.elapsedRealtime(); delay(1000) }
    }
    Text(trackTime((now-current.startElapsed).coerceAtLeast(0)/1000) + "   ·   " +
        distanceLabel(current.metres,LocalAppLanguage.current), style=MaterialTheme.typography.headlineSmall,
        color=GetDaTripDesign.colors.accent)
    if (current.fixes == 0) Muted(word("Czekam na sygnał GPS…","Waiting for GPS…"))
    else Muted("GPS  ·  " + current.fixes)
}

@Composable
internal fun TrackScreen(back: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val current = TrackSession.recording
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    var removing by remember { mutableStateOf<TrackInfo?>(null) }
    val trips by produceState<List<TrackInfo>>(emptyList(), TrackSession.revision, current?.time) {
        value = trackHistory(context, current?.time)
    }
    val fine = Manifest.permission.ACCESS_FINE_LOCATION
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ContextCompat.checkSelfPermission(context, fine) == PackageManager.PERMISSION_GRANTED) TrackSession.start(context)
        else TrackSession.error = true
    }
    Column(Modifier.fillMaxSize()) {
        PageTitle(word("Tryb podróży","Trip mode"), back)
        LazyColumn(contentPadding=PaddingValues(16.dp,8.dp,16.dp,48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Panel {
                    Muted(word("Ślad GPS, czas i odległość zostają na telefonie. Zapis trwa do zatrzymania, również przy wygaszonym ekranie.",
                        "Your GPS track, time and distance stay on this phone. Recording continues with the screen off until you stop it."))
                    if (current == null) {
                        Button({
                            val permissions = buildList {
                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                add(fine)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            if (permissions.all { ContextCompat.checkSelfPermission(context,it) == PackageManager.PERMISSION_GRANTED })
                                TrackSession.start(context)
                            else request.launch(permissions.toTypedArray())
                        }, Modifier.fillMaxWidth(), enabled = !TrackSession.starting) {
                            Icon(Icons.Rounded.Route, null)
                            Spacer(Modifier.width(8.dp))
                            Text(word("Rozpocznij podróż","Start trip"))
                        }
                    } else {
                        LiveStats(current)
                        FilledTonalButton({ TrackSession.stop(context) }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Stop, null)
                            Text(word("Zakończ i zapisz","Finish and save"))
                        }
                    }
                    if (TrackSession.error) Muted(word("Niepełny zapis. Sprawdź sygnał GPS, dokładną lokalizację i wolne miejsce.",
                        "Recording incomplete. Check GPS, precise location and free storage."))
                }
            }
            item { Text(word("Zapisane trasy","Saved tracks") + " · " + trips.size, style=MaterialTheme.typography.titleLarge) }
            items(trips, key = { it.time }) { trip ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT, LocalAppLanguage.current.locale)
                            Text(date.format(Date(trip.time)), style=MaterialTheme.typography.titleMedium)
                            Muted(trackTime(trip.seconds) + "  ·  " + distanceLabel(trip.metres, LocalAppLanguage.current))
                        }
                        IconButton({ expanded = if (expanded == trip.time) null else trip.time }) {
                            Icon(Icons.Rounded.Map, word("Mapa","Map"))
                        }
                        IconButton({ removing = trip }) { Icon(Icons.Rounded.Delete, word("Usuń","Delete")) }
                    }
                    if (expanded == trip.time) {
                        val points by produceState<List<TripStop>?>(null, trip) {
                            value = try { trackLine(trip) } catch (e: CancellationException) { throw e }
                                catch (_: Exception) { emptyList() }
                        }
                        if (points == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (points.isNullOrEmpty()) Muted(word("Brak wyników","No results"))
                        else MemoryMap(points.orEmpty(), true)
                    }
                }
            }
        }
    }
    removing?.let { trip ->
        TripDialog(onDismissRequest = { removing=null }, title = { Text(word("Usunąć trasę?","Delete track?")) },
            dismissButton = { TextButton({ removing=null }) { Text(word("Anuluj","Cancel")) } },
            confirmButton = { TextButton({
                removing=null
                scope.launch {
                    if (removeTrack(trip)) TrackSession.revision++ else TrackSession.error=true
                }
            }) { Text(word("Usuń","Delete")) } })
    }
}
