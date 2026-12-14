package pl.getdatrip.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import pl.getdatrip.PlacePhotoStore
import pl.getdatrip.SocialProfile
import pl.getdatrip.albumBitmap
import pl.getdatrip.ui.theme.*

private const val PAGE_SIZE = 12L
private data class AlbumItem(val id: String, val author: String, val name: String, val image: ByteArray)
private data class PageAfter(val time: Timestamp, val id: String)

@Composable
internal fun TeamAlbum(
    team: DocumentReference, title: String, owner: String, me: SocialProfile,
    photos: PlacePhotoStore, back: () -> Unit,
) = key(me.uid, team.path) {
    val album = remember(team) { team.collection("album") }
    val scope = rememberCoroutineScope()
    var pages by remember { mutableStateOf(emptyList<PageAfter>()) }
    var next by remember { mutableStateOf<PageAfter?>(null) }
    var items by remember { mutableStateOf<List<AlbumItem>?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }

    fun perform(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            catch (_: OutOfMemoryError) { failed = true }
            finally { busy = false }
        }
    }

    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) perform { pending = photos.prepareGroupPhoto(uri) }
    }
    LaunchedEffect(album, pages, revision, items == null) {
        if (items == null) {
            delay(10_000)
            if (items == null) failed = true
        }
    }
    DisposableEffect(album, pages, revision) {
        items = null
        next = null
        val order = Query.Direction.DESCENDING
        val base = album.orderBy("createdAt", order).orderBy(FieldPath.documentId(), order)
        val query = pages.lastOrNull()?.let { base.startAfter(it.time, it.id) } ?: base
        val listener = query.limit(PAGE_SIZE).addSnapshotListener(MetadataChanges.INCLUDE) { result, error ->
            // A cached result could have been read by a different signed-in
            // account. Check membership again on the server before displaying.
            if (error != null || result == null || result.metadata.isFromCache) {
                items = null
                next = null
                selected = null
                if (error != null) failed = true
            } else if (!result.metadata.hasPendingWrites()) {
                failed = false
                val docs = result.documents
                items = docs.mapNotNull { doc ->
                    AlbumItem(doc.id, doc.getString("authorUid") ?: return@mapNotNull null,
                        doc.getString("name") ?: return@mapNotNull null,
                        doc.getBlob("image")?.toBytes() ?: return@mapNotNull null)
                }
                next = docs.lastOrNull()?.takeIf { docs.size.toLong() == PAGE_SIZE }?.let { last ->
                    last.getTimestamp("createdAt")?.let { PageAfter(it, last.id) }
                }
            }
        }
        onDispose { listener.remove() }
    }

    val failure = word("Sprawdź połączenie i reguły albumu w Firestore.", "Check your connection and the Firestore album rules.")
    val add = word("Dodaj zdjęcie", "Add photo")
    val close = word("Zamknij", "Close")
    Column(Modifier.fillMaxSize().opening()) {
        PageTitle(word("Wspólny album", "Shared album"), back)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Muted(word("Tylko dla członków grupy. Zdjęcia są pomniejszane i pozbawiane danych GPS.",
                "Group members only. Photos are resized and GPS metadata is removed."))
            Button({
                try { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                catch (_: Exception) { failed = true }
            }, Modifier.fillMaxWidth(), enabled = items != null && !busy) {
                Icon(Icons.Rounded.AddPhotoAlternate, null)
                Spacer(Modifier.width(8.dp))
                Text(add)
            }
            if (busy || (items == null && !failed)) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) {
                Muted(failure)
                TextButton({ failed = false; revision++ }) { Text(word("Ponów", "Retry")) }
            }
            if (items?.isEmpty() == true) Muted(word("Brak zdjęć", "No photos"))
        }
        key(pages) {
            LazyVerticalGrid(GridCells.Adaptive(130.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items.orEmpty(), key = { it.id }) { post ->
                    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(GetDaTripDesign.colors.card)
                        .clickable { selected = post.id; confirm = false }) {
                        AlbumImage(post.image, post.name, true)
                        Text(post.name, Modifier.padding(10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (pages.isNotEmpty() || next != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ pages = pages.dropLast(1) }, enabled = pages.isNotEmpty() && !busy) {
                    Icon(Icons.Rounded.ChevronLeft, word("Poprzednie", "Previous"))
                }
                Text((pages.size + 1).toString())
                IconButton({ next?.let { pages = pages + it } }, enabled = next != null && !busy) {
                    Icon(Icons.Rounded.ChevronRight, word("Następne", "Next"))
                }
            }
        }
    }
    pending?.let { jpeg ->
        TripDialog(onDismissRequest = { if (!busy) pending = null },
            title = { Text(word("Udostępnić grupie?", "Share with the group?")) },
            text = { Column { Text(title); AlbumImage(jpeg, title, false); if (failed) Muted(failure) } },
            confirmButton = {
                TextButton({
                    perform {
                        album.add(mapOf("authorUid" to me.uid, "name" to me.displayName,
                            "image" to Blob.fromBytes(jpeg), "createdAt" to FieldValue.serverTimestamp())).await()
                        pending = null
                        pages = emptyList()
                    }
                }, enabled = !busy) { Text(word("Udostępnij", "Share")) }
            }, dismissButton = { TextButton({ pending = null }, enabled = !busy) { Text(word("Anuluj", "Cancel")) } })
    }
    items?.find { it.id == selected }?.let { post ->
        TripDialog(onDismissRequest = { selected = null },
            title = { Text(if (confirm) word("Usunąć zdjęcie z albumu?", "Delete photo from album?") else post.name) },
            text = { Column { AlbumImage(post.image, post.name, false); if (failed) Muted(failure) } },
            confirmButton = { TextButton({ selected = null }) { Text(close) } },
            dismissButton = {
                if (post.author == me.uid || me.uid == owner) {
                    TextButton({
                        if (!confirm) confirm = true else perform {
                            album.document(post.id).delete().await()
                            selected = null
                        }
                    }, enabled = !busy) { Text(word("Usuń", "Delete"), color = MaterialTheme.colorScheme.error) }
                }
            })
    }
}

@Composable
private fun AlbumImage(bytes: ByteArray, name: String, small: Boolean) {
    val image by key(bytes, small) { produceState<android.graphics.Bitmap?>(null, bytes, small) {
        value = albumBitmap(bytes, small)
    } }
    val bounds = if (small) Modifier.aspectRatio(1f) else Modifier.heightIn(min = 90.dp, max = 360.dp)
    Box(Modifier.fillMaxWidth().then(bounds).clip(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
        if (image != null) Image(image!!.asImageBitmap(), name, Modifier.fillMaxWidth(),
            contentScale = if (small) ContentScale.Crop else ContentScale.Fit)
        else Icon(Icons.Rounded.Image, null)
    }
}
