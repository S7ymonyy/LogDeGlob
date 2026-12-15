package pl.getdatrip.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import pl.getdatrip.AppState
import pl.getdatrip.data.DailyWeather
import pl.getdatrip.data.Place
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

internal fun weekendDates(now: Calendar): List<String> {
    val day = now.clone() as Calendar
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = day.timeZone }
    if (day.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) return listOf(date.format(day.time))
    day.add(Calendar.DAY_OF_YEAR, Calendar.SATURDAY - day.get(Calendar.DAY_OF_WEEK))
    val saturday = date.format(day.time)
    day.add(Calendar.DAY_OF_YEAR, 1)
    return listOf(saturday, date.format(day.time))
}

internal data class WeekendPick(val place: Place, val distance: Float, val days: List<DailyWeather>) {
    // Smaller is better. A storm outweighs modest differences in distance.
    val cost = distance / 5000.0 + days.map {
        it.precipitationProbability * .6 + abs(it.high - 22) * 1.4 + if (it.code >= 95) 55.0 else 0.0
    }.average()
}

private suspend fun weekendPicks(state: AppState, targets: List<Place>, origin: Place?): List<WeekendPick> {
    val fix = if (origin == null) state.repository.currentLocation() else null
    val lat = origin?.latitude ?: checkNotNull(fix).latitude
    val lon = origin?.longitude ?: checkNotNull(fix).longitude
    val nearest = withContext(Dispatchers.Default) {
        targets.filter { it.id != origin?.id }.map {
            val result = FloatArray(1)
            Location.distanceBetween(lat, lon, it.latitude, it.longitude, result)
            it to result[0]
        }.sortedBy { it.second }.take(6)
    }
    val dates = weekendDates(Calendar.getInstance())
    val choices = mutableListOf<WeekendPick>()
    for (batch in nearest.chunked(2)) {
        choices += coroutineScope {
            batch.map { (town, distance) -> async {
                try {
                    val days = state.repository.forecast(town).daily.filter { it.date in dates }
                    if (days.isEmpty()) null else WeekendPick(town, distance, days)
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
            } }.awaitAll().filterNotNull()
        }
    }
    return choices.sortedBy { it.cost }.take(3)
}

@Composable
internal fun WeekendPanel(state: AppState, open: (Place) -> Unit) = key(state.wishlist) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Place?>(null) }
    var results by remember { mutableStateOf<List<WeekendPick>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var gpsError by remember { mutableStateOf(false) }
    val permissions = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    fun search() {
        if (busy) return
        busy = true
        gpsError = false
        results = null
        scope.launch {
            try { results = weekendPicks(state, state.wishlist, selected) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { gpsError = true }
            finally { busy = false }
        }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.any { ok -> ok }) search() else gpsError = true
    }
    Panel {
        Text(word("Wypad na weekend","Weekend getaway"), style = MaterialTheme.typography.titleLarge)
        Muted(word("Wybierz start. Porównamy pogodę i odległość dla 6 najbliższych celów.",
            "Choose a start. Compare weather and distance for the 6 nearest destinations."))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(selected == null, { selected = null; results = null; gpsError = false },
                    { Text(word("Moja lokalizacja","My location")) }, enabled = !busy)
            }
            items(state.savedPlaces) { p ->
                FilterChip(selected == p, { selected = p; results = null; gpsError = false },
                    { Text(p.name) }, enabled = !busy)
            }
        }
        FilledTonalButton({
            if (selected != null || permissions.any { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }) search()
            else request.launch(permissions)
        }, Modifier.fillMaxWidth(), enabled = !busy) {
            Icon(Icons.Rounded.Explore,null)
            Spacer(Modifier.width(8.dp))
            Text(word("Zaproponuj wyjazd","Suggest a trip"))
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (gpsError) Muted(word("Brak lokalizacji. Sprawdź GPS lub wybierz miejsce startu.",
            "Location unavailable. Check GPS or pick a starting place."))
        if (results?.isEmpty() == true) Muted(word("Brak prognozy na weekend.","Weekend forecast unavailable."))
        results?.forEach { pick ->
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().clickable { open(pick.place) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pick.place.name + "  ·  " + distanceLabel(pick.distance, state.language), style=MaterialTheme.typography.titleMedium)
                    pick.days.forEach { day ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Muted(day.date.takeLast(2) + "." + day.date.substring(5,7) + "   " +
                                day.low.roundToInt() + "–" + day.high.roundToInt() + " °C   ")
                            Icon(Icons.Rounded.WaterDrop,null,Modifier.size(15.dp))
                            Muted(" " + day.precipitationProbability + "%")
                            if (day.code >= 95) Icon(Icons.Rounded.Thunderstorm, null, Modifier.size(18.dp))
                        }
                    }
                }
                Icon(Icons.Rounded.ChevronRight,null)
            }
        }
        if (!results.isNullOrEmpty()) Muted("Open-Meteo")
    }
}
