package pl.getdatrip.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.firebase.firestore.*
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import pl.getdatrip.*
import pl.getdatrip.data.Place
import pl.getdatrip.ui.theme.GetDaTripDesign

// A token is identical only within this pair. Do not send a user's GPS fix,
// a date, an image, or their unselected list. This does not hide a small
// dictionary of candidate towns from someone who knows the friendship ID.
internal fun memoryKey(pair: String, place: Place): String {
    fun clean(value: String) = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace("ł","l").filter(Char::isLetterOrDigit)
    val town = place.localityId.ifBlank { place.id.takeIf { it.toLongOrNull() != null }.orEmpty() }
    val identity = if (town.isNotBlank()) "id|$town" else
        "town|" + clean(place.countryCode.ifBlank { place.countryName }) + "|" +
            clean(place.subdivisionCode.ifBlank { place.region }) + "|" + clean(place.name)
    return digestKey("v1|$pair|$identity")
}

@Composable
internal fun MemoryMap(stops: List<TripStop>, track: Boolean) {
    if (stops.isEmpty()) return
    val dark = GetDaTripDesign.darkTheme
    val color = GetDaTripDesign.colors.accent.toArgb()
    key(stops, dark, color, track) {
        var ink by remember { mutableStateOf<RouteDrawing?>(null) }
        Box(Modifier.fillMaxWidth().height(246.dp).clip(RoundedCornerShape(20.dp))) {
            AndroidView(factory = { ctx ->
                ReplayMap(ctx, stops, dark, closeUp = true) { ink = it.route(color) }.also { it.onResume() }
            }, modifier = Modifier.fillMaxSize(), onReset = null, onRelease = { it.release() })
            Canvas(Modifier.matchParentSize()) { ink?.preview(drawContext.canvas.nativeCanvas, track) }
        }
    }
}

@Composable
internal fun SharedPlacesScreen(state: AppState, social: SocialState, back: () -> Unit) {
    val me = social.profile
    val db = social.database
    var focus by rememberSaveable(me?.uid) { mutableStateOf<String?>(null) }
    val friend = social.friends.firstOrNull { it.uid == focus }
    val close = { if (friend == null) back() else focus = null }
    BackHandler(friend != null) { focus = null }
    Column(Modifier.fillMaxSize()) {
        PageTitle(word("Wspólne miejsca","Shared places"), close)
        if (me != null && db != null && friend != null) {
            key(me.uid, friend.friendshipId) { SharedDetail(state, db, me, friend) }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (social.friends.isEmpty()) item { Muted(word("Najpierw dodaj znajomego.","Add a friend first.")) }
                items(social.friends, key = { it.uid }) { person ->
                    Panel {
                        Row(Modifier.fillMaxWidth().clickable { focus = person.uid }.padding(vertical = 8.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Person, null)
                            Text(person.displayName, Modifier.weight(1f).padding(horizontal = 12.dp))
                            Icon(Icons.Rounded.ChevronRight, null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedDetail(state: AppState, db: FirebaseFirestore, me: SocialProfile, friend: SocialFriend) {
    val pair = friend.friendshipId
    val shares = remember { db.collection("friendships").document(pair).collection("memoryShares") }
    val mine = remember { shares.document(me.uid) }
    var sent by remember { mutableStateOf<Set<String>?>(null) }
    var received by remember { mutableStateOf<Set<String>?>(null) }
    var draft by remember { mutableStateOf<Set<String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val places = state.savedPlaces
    val verified = state.verified
    val towns by produceState<Map<String,Place>>(emptyMap(), places, verified) {
        value = withContext(Dispatchers.Default) {
            verified.filter { p -> !p.manuallyAdded && places.any { with(state) { it.sameCity(p) } } }
                .sortedBy { it.name }.associateBy { memoryKey(pair, it) }
        }
    }
    DisposableEffect(attempt) {
        var active = true
        failed = false
        fun watch(ref: DocumentReference, own: Boolean) =
            ref.addSnapshotListener(MetadataChanges.INCLUDE) { doc, issue ->
                if (!active) return@addSnapshotListener
                if (issue != null || doc == null) {
                    failed = true
                    sent = null
                    received = null
                } else if (!doc.metadata.isFromCache && !doc.metadata.hasPendingWrites()) {
                    val tokens = doc.getString("tokens").orEmpty().chunked(64).toSet()
                    if (own) sent = tokens else received = tokens
                }
            }
        val a = watch(mine, true)
        val b = watch(shares.document(friend.uid), false)
        onDispose { active = false; a.remove(); b.remove() }
    }
    val shared = remember(towns, sent, received) {
        towns.filterKeys { it in sent.orEmpty() && it in received.orEmpty() }.values.toList()
    }
    val selected = draft ?: sent.orEmpty().intersect(towns.keys)
    fun save(keys: Set<String>) {
        if (busy) return
        busy = true
        error = false
        scope.launch {
            try {
                if (keys.isEmpty()) mine.delete().await()
                else mine.set(mapOf("tokens" to keys.sorted().joinToString(""), "updatedAt" to FieldValue.serverTimestamp())).await()
                sent = keys
                draft = null
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = true }
            finally { busy = false }
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp,8.dp,16.dp,48.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Panel {
                Text(friend.displayName, style=MaterialTheme.typography.titleLarge)
                Muted(word("Mapa pokazuje miejsca wybrane przez obie osoby.",
                    "The map shows places you both picked."))
                if (failed) {
                    Muted(word("Sprawdź połączenie i reguły Firestore.","Check your connection and Firestore rules."))
                    TextButton({ attempt++ }) { Text(word("Spróbuj ponownie","Try again")) }
                } else if (sent == null || received == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    Text(word("Wspólne miejsca","Shared places") + " · " + shared.size)
                    if (shared.isNotEmpty()) {
                        MemoryMap(remember(shared) { shared.map { TripStop(it, 0) } }, false)
                        shared.forEachIndexed { index, p -> Muted((index+1).toString() + "  " + p.name + " · " + p.displayCountry(state.language)) }
                    }
                }
            }
        }
        if (!failed && sent != null) {
            item {
                Panel {
                    Text(word("Udostępnij miejsca","Share places") + "  ·  " + selected.size + "/40", style=MaterialTheme.typography.titleMedium)
                    Muted(word("Wysyłasz skróty wybranych miejsc bez dat i współrzędnych. Znajomy może odgadnąć nazwy. Cofnij dostęp tutaj.",
                        "You share hashes without dates or coordinates. Your friend may guess place names. Revoke here."))
                    Button({ save(selected) }, Modifier.fillMaxWidth(), enabled = !busy && selected.isNotEmpty() &&
                        selected != sent && selected.size <= 40) { Text(word("Udostępnij","Share")) }
                    if (!sent.isNullOrEmpty()) TextButton({ save(emptySet()) }, enabled = !busy) {
                        Text(word("Cofnij udostępnianie","Stop sharing"))
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (error) Muted(word("Sprawdź połączenie i reguły Firestore.","Check your connection and Firestore rules."))
                    if (towns.isEmpty()) Muted(word("Dodaj miejsca przez GPS.","Add places using GPS."))
                }
            }
            items(towns.keys.toList(), key = { it }) { token ->
                val p = towns.getValue(token)
                val checked = token in selected
                Row(Modifier.fillMaxWidth().toggleable(checked, enabled = !busy && (checked || selected.size < 40),
                    role=Role.Checkbox, onValueChange = { draft = if (it) selected + token else selected - token })
                    .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, null)
                    Column(Modifier.padding(start=16.dp)) { Text(p.name); Muted(p.displayCountry(state.language)) }
                }
            }
        }
    }
}
