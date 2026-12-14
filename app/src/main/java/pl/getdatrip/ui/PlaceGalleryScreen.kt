package pl.getdatrip.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pl.getdatrip.AppState
import pl.getdatrip.MAX_PLACE_PHOTOS
import pl.getdatrip.PlacePhoto
import pl.getdatrip.data.Place
import pl.getdatrip.loadBitmap
import pl.getdatrip.ui.theme.GetDaTripDesign

@Composable
internal fun PlaceGalleryScreen(state: AppState, place: Place, onBack: () -> Unit) {
    val colors = GetDaTripDesign.colors
    val placeName = place.displayName(LocalAppLanguage.current)
    val photos = state.photosFor(place)
    val addLabel = tr("Dodaj zdjęcia", "Add photos", "Fotos hinzufügen", "Añadir fotos")
    val loadFailure = tr("Nie udało się wczytać zdjęć.", "The photos could not be loaded.", "Die Fotos konnten nicht geladen werden.", "No se pudieron cargar las fotos.")
    val addFailure = tr("Nie udało się dodać zdjęć.", "The photos could not be added.", "Die Fotos konnten nicht hinzugefügt werden.", "No se pudieron añadir las fotos.")
    val pickerFailure = tr("Nie można otworzyć wyboru zdjęć.", "The photo picker could not be opened.", "Die Fotoauswahl konnte nicht geöffnet werden.", "No se pudo abrir el selector de fotos.")
    val deleteFailure = tr("Nie udało się usunąć zdjęcia.", "The photo could not be deleted.", "Das Foto konnte nicht gelöscht werden.", "No se pudo eliminar la foto.")
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    var loading by remember(place.id) { mutableStateOf(photos.isEmpty()) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var previewMessage by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(state, place.id) {
        try {
            state.loadPlacePhotos(place)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message = loadFailure
        } finally {
            loading = false
        }
    }

    val pickerContract = remember { ActivityResultContracts.PickMultipleVisualMedia(MAX_PLACE_PHOTOS) }
    val picker = rememberLauncherForActivityResult(pickerContract) { uris ->
        pickerOpen = false
        if (uris.isNotEmpty()) {
            importing = true
            message = null
            scope.launch {
                try {
                    val result = state.addPlacePhotos(place, uris)
                    if (result.failed > 0) {
                        message = if (result.added == 0) addFailure else language.text(
                            "Dodane: ${result.added}. Pominięte: ${result.failed}.",
                            "Added: ${result.added}. Skipped: ${result.failed}.",
                            "Hinzugefügt: ${result.added}. Übersprungen: ${result.failed}.",
                            "Añadidas: ${result.added}. Omitidas: ${result.failed}.",
                        )
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = addFailure
                } finally {
                    importing = false
                }
            }
        }
    }
    val canAdd = !loading && !importing && !pickerOpen && photos.size < MAX_PLACE_PHOTOS
    val pickPhotos: () -> Unit = {
        if (canAdd) {
            pickerOpen = true
            try {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (_: IllegalStateException) {
                pickerOpen = false
                message = pickerFailure
            } catch (_: android.content.ActivityNotFoundException) {
                pickerOpen = false
                message = pickerFailure
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Wstecz", "Back", "Zurück", "Atrás"))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    tr("Zdjęcia", "Photos", "Fotos", "Fotos"),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(placeName, style = MaterialTheme.typography.bodyMedium, color = colors.mutedText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (photos.isNotEmpty()) {
                FilledTonalIconButton(onClick = pickPhotos, enabled = canAdd) {
                    Icon(Icons.Rounded.AddPhotoAlternate, addLabel)
                }
            }
        }

        if (photos.isNotEmpty() || importing || message != null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (photos.size == MAX_PLACE_PHOTOS) {
                    Text(
                        tr("Limit: $MAX_PLACE_PHOTOS zdjęć", "Limit: $MAX_PLACE_PHOTOS photos", "Limit: $MAX_PLACE_PHOTOS Fotos", "Límite: $MAX_PLACE_PHOTOS fotos"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText,
                    )
                }
                if (importing) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(tr("Dodawanie zdjęć…", "Adding photos…", "Fotos werden hinzugefügt …", "Añadiendo fotos…"))
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }

        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (photos.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(26.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Collections, null, Modifier.size(42.dp), tint = colors.accent)
                    Text(tr("Tutaj nie ma jeszcze zdjęć", "No photos yet", "Noch keine Fotos", "Aún no hay fotos"), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Text(
                        tr("Zdjęcia są przechowywane tylko na tym urządzeniu.", "Photos are stored only on this device.", "Fotos werden nur auf diesem Gerät gespeichert.", "Las fotos se guardan solo en este dispositivo."),
                        color = colors.mutedText,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = pickPhotos, enabled = canAdd) { Text(addLabel) }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(124.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 7.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
                    val number = index + 1
                    val label = tr("Otwórz zdjęcie $number", "Open photo $number", "Foto $number öffnen", "Abrir foto $number")
                    GalleryImage(
                        photo = photo,
                        thumbnail = true,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                            .softPress().clip(RoundedCornerShape(17.dp))
                            .clickable(role = Role.Button, onClickLabel = label) {
                                previewMessage = null
                                previewId = photo.id
                            },
                    )
                }
            }
        }
    }

    val preview = photos.firstOrNull { it.id == previewId }
    if (preview != null) {
        PhotoPreview(
            photo = preview,
            deleting = deleting,
            message = previewMessage,
            onDismiss = { if (!deleting) previewId = null },
            onDelete = {
                previewMessage = null
                deleteId = preview.id
            },
        )
    }

    val pendingDelete = photos.firstOrNull { it.id == deleteId }
    if (pendingDelete != null) {
        TripDialog(
            onDismissRequest = { deleteId = null },
            title = { Text(tr("Usunąć zdjęcie?", "Delete photo?", "Foto löschen?", "¿Eliminar la foto?")) },
            text = { Text(tr("Kopia w LogDeGlobe zostanie usunięta.", "The copy in LogDeGlobe will be deleted.", "Die Kopie in LogDeGlobe wird gelöscht.", "Se eliminará la copia en LogDeGlobe.")) },
            confirmButton = {
                TextButton(onClick = {
                    deleteId = null
                    deleting = true
                    scope.launch {
                        try {
                            if (state.removePlacePhoto(place, pendingDelete)) previewId = null
                            else previewMessage = deleteFailure
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            previewMessage = deleteFailure
                        } finally {
                            deleting = false
                        }
                    }
                }) {
                    Text(tr("Usuń", "Delete", "Löschen", "Eliminar"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text(tr("Anuluj", "Cancel", "Abbrechen", "Cancelar")) }
            },
        )
    }
}

@Composable
private fun PhotoPreview(
    photo: PlacePhoto,
    deleting: Boolean,
    message: String?,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = GetDaTripDesign.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            val width = maxWidth.coerceAtMost(720.dp)
            val aspect = photo.height.toFloat() / photo.width.coerceAtLeast(1)
            val displayHeight = (width * aspect).coerceIn(75.dp, (maxHeight - 80.dp).coerceAtLeast(75.dp))
            Surface(shape = RoundedCornerShape(23.dp), modifier = Modifier.widthIn(max = width).fillMaxWidth().menuSurface(RoundedCornerShape(23.dp)), color = androidx.compose.ui.graphics.Color.Transparent, contentColor=colors.text) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("Zdjęcie", "Photo", "Foto", "Foto"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = onDelete, enabled = !deleting) {
                            if (deleting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Rounded.DeleteOutline, tr("Usuń zdjęcie", "Delete photo", "Foto löschen", "Eliminar foto"))
                        }
                        IconButton(onClick = onDismiss, enabled = !deleting) {
                            Icon(Icons.Rounded.Close, tr("Zamknij podgląd", "Close preview", "Vorschau schließen", "Cerrar vista previa"))
                        }
                    }
                    message?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.error) }
                    GalleryImage(photo, thumbnail = false, modifier = Modifier.fillMaxWidth().height(displayHeight))
                }
            }
        }
    }
}

private data class LoadedGalleryImage(val bitmap: ImageBitmap?)

@Composable
private fun GalleryImage(photo: PlacePhoto, thumbnail: Boolean, modifier: Modifier) {
    val colors = GetDaTripDesign.colors
    val image by produceState<LoadedGalleryImage?>(initialValue = null, photo.id, thumbnail) {
        value = LoadedGalleryImage(photo.loadBitmap(thumbnail)?.asImageBitmap())
    }
    Box(modifier.background(colors.cardRaised), contentAlignment = Alignment.Center) {
        val bitmap = image?.bitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = if (thumbnail) null else tr("Podgląd zdjęcia", "Photo preview", "Fotovorschau", "Vista previa de la foto"),
                modifier = Modifier.fillMaxSize().opening(),
                contentScale = if (thumbnail) ContentScale.Crop else ContentScale.Fit,
            )
        } else if (image != null) {
            Icon(
                Icons.Rounded.ImageNotSupported,
                tr("Zdjęcie jest niedostępne", "Photo unavailable", "Foto nicht verfügbar", "Foto no disponible"),
                tint = colors.mutedText,
            )
        }
    }
}
