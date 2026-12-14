package pl.getdatrip.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.getdatrip.AppState
import pl.getdatrip.R
import pl.getdatrip.data.Place
import pl.getdatrip.ui.theme.GetDaTripDesign
import pl.getdatrip.ui.theme.LocalAppMotion
import pl.getdatrip.ui.theme.LocalRefreshWave
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalView
import pl.getdatrip.ui.theme.tripSurface
import java.text.NumberFormat
import java.util.Locale

@Composable
fun HomeScreen(
    state: AppState,
    onAdd: () -> Unit,
    onRefresh: () -> Unit,
    onLocation: () -> Unit,
    onPlace: (Place) -> Unit,
    onGallery: (Place) -> Unit,
    onShop: () -> Unit,
    onLeaderboard: () -> Unit,
    onJournal: () -> Unit,
    navigationClearance: Dp = 0.dp,
) {
    val colors = GetDaTripDesign.colors
    val motion = LocalAppMotion.current
    val language = LocalAppLanguage.current
    val places = state.unlockedPlaces
    val refreshing = state.locationLoading || state.weatherLoading
    var removalPlaceId by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .padding(start = 16.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                androidx.compose.ui.res.stringResource(R.string.app_name),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                color = colors.text,
            )
            IconButton(onClick = onLeaderboard) {
                Icon(
                    Icons.Rounded.EmojiEvents,
                    tr("Topka znajomych", "Friends ranking", "Freundesrangliste", "Clasificación de amigos"),
                    tint = colors.accent,
                )
            }
            val balance = state.pointBalance
            val formattedBalance = remember(balance, language) {
                NumberFormat.getIntegerInstance(language.locale).format(balance)
            }
            PointsBalanceButton(formattedBalance, onShop)
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 8.dp,
                    end = 16.dp,
                    bottom = 150.dp + navigationClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { PassportEntry(state, onJournal) }
                state.locationError?.let { error ->
                    item { Text(error, style = MaterialTheme.typography.bodyMedium, color = colors.mutedText) }
                }
                if (places.isEmpty() && !state.locationLoading) {
                    item {
                        Column(Modifier.padding(top = 12.dp)) {
                            Text(
                                tr(
                                    "Dodaj miejsce lub użyj lokalizacji telefonu",
                                    "Add a place or use your phone’s location",
                                    "Füge einen Ort hinzu oder verwende den Standort deines Geräts",
                                    "Añade una localidad o usa la ubicación de tu teléfono",
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.mutedText,
                            )
                            TextButton(onClick = onLocation) {
                                Text(tr("Użyj mojej lokalizacji", "Use my location", "Meinen Standort verwenden", "Usar mi ubicación"))
                            }
                        }
                    }
                }
                items(places, key = { it.id }) { place ->
                    HomePlaceCard(
                        modifier = if (motion.enabled && !motion.lightweight) Modifier.animateItem(
                            fadeInSpec = tween(motion.duration(160)),
                            placementSpec = tween(motion.duration(190)),
                            fadeOutSpec = tween(motion.duration(120)),
                        ) else Modifier,
                        place = place,
                        showFlag = state.showCountryFlags,
                        distance = distanceLabel(state.distanceTo(place), language),
                        onOpen = { onPlace(place) },
                        onGallery = { onGallery(place) },
                        onRemoveRequest = { removalPlaceId = place.id },
                    )
                }
            }
            HomeActions(
                refreshing = refreshing,
                onAdd = onAdd,
                onRefresh = onRefresh,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp + navigationClearance),
            )
        }
    }

    val removalPlace = places.firstOrNull { it.id == removalPlaceId }
    if (removalPlace != null) {
        val placeName = removalPlace.displayName(language)
        TripDialog(
            onDismissRequest = { removalPlaceId = null },
            title = { Text(tr("Usunąć $placeName?", "Remove $placeName?", "$placeName entfernen?", "¿Eliminar $placeName?")) },
            text = {
                Text(tr(
                    "Miejscowość zniknie z listy i mapy.",
                    "This place will be removed from the list and map.",
                    "Dieser Ort wird aus der Liste und von der Karte entfernt.",
                    "Esta localidad se eliminará de la lista y del mapa.",
                ))
            },
            confirmButton = {
                TextButton(onClick = {
                    removalPlaceId = null
                    state.removeUnlocked(removalPlace)
                }) {
                    Text(tr("Usuń", "Remove", "Entfernen", "Eliminar"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { removalPlaceId = null }) { Text(tr("Anuluj", "Cancel", "Abbrechen", "Cancelar")) }
            },
        )
    }
}

@Composable
private fun PointsBalanceButton(balance: String, onShop: () -> Unit) {
    val colors = GetDaTripDesign.colors
    val label = tr(
        "Otwórz sklep. Saldo: $balance pkt",
        "Open shop. Balance: $balance points",
        "Shop öffnen. Guthaben: $balance Punkte",
        "Abrir la tienda. Saldo: $balance puntos",
    )
    TextButton(
        onClick = onShop,
        modifier = Modifier.semantics { contentDescription = label },
        colors = ButtonDefaults.textButtonColors(
            containerColor = colors.accent.copy(alpha = 0.13f),
            contentColor = colors.accent,
        ),
        contentPadding = PaddingValues(horizontal = 9.dp),
    ) {
        Icon(Icons.Rounded.Toll, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(4.dp))
        Text(balance, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun HomeActions(
    refreshing: Boolean,
    onAdd: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier,
) {
    val colors = GetDaTripDesign.colors
    val motion = LocalAppMotion.current
    val glassEnabled = GetDaTripDesign.liquidGlass
    val transparency = GetDaTripDesign.glassTransparency
    val target = if (glassEnabled) 1f else 0f
    val animateMerge = motion.enabled
    val wave = LocalRefreshWave.current
    var previousGlass by rememberSaveable { mutableStateOf(false) }
    val merge = remember { Animatable(if (previousGlass) 1f else 0f) }
    LaunchedEffect(glassEnabled, animateMerge, motion.speed) {
        previousGlass = glassEnabled
        if (animateMerge) merge.animateTo(target, tween(motion.duration(300), easing = FastOutSlowInEasing))
        else merge.snapTo(target)
    }

    val progress = if (animateMerge) merge.value else target
    val actionSize = (56f - 4f * progress).dp
    val actionShape = RoundedCornerShape((15f + 11f * progress).dp)
    val button = Modifier
        .size(actionSize)
        .shadow(((if (motion.lightweight) 2f else 4f) * (1f - progress)).dp, actionShape, clip = false)
        .clip(actionShape)
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        if (progress > 0f) {
            val shape = if (progress < 1f) {
                JoinedGlassShape(neck = 0.92f * progress * (1f - progress), vertical = true)
            } else RoundedCornerShape(percent = 50)
            Box(
                Modifier
                    .matchParentSize()
                    .then(if (progress < 1f) Modifier.graphicsLayer { alpha = progress } else Modifier)
                    .glassHighlight(
                        shape = shape,
                        accent = colors.accent,
                        depth = lerp(colors.canvas, colors.card, 0.43f),
                        transparency = transparency,
                        backgroundOpacity = 0.97f,
                        lightweight = motion.lightweight,
                    ),
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .width(26.dp)
                    .height(1.dp)
                    .background(colors.text.copy(alpha = 0.20f * progress)),
            )
        }

        Column(
            modifier = Modifier.padding((4f * progress).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((12f * (1f - progress)).dp),
        ) {
            IconButton(
                onClick = onAdd,
                modifier = button.softPress().background(scheme.primaryContainer.copy(alpha = 1f - progress)),
            ) {
                Icon(
                    Icons.Filled.Add,
                    tr("Dodaj miejsce", "Add a place", "Ort hinzufügen", "Añadir localidad"),
                    Modifier.size(27.dp),
                    tint = lerp(scheme.onPrimaryContainer, colors.text, progress),
                )
            }
            IconButton(
                onClick = onRefresh,
                enabled = !refreshing,
                modifier = button.onGloballyPositioned { wave.source=it.boundsInWindow().center }
                    .graphicsLayer {
                        val t=wave.progress.value
                        val beat=kotlin.math.sin(t*3.141593f)
                        scaleX=1f+.13f*beat
                        scaleY=scaleX
                        rotationZ=if(!refreshing) 360f*t else 0f
                    }.background(colors.accent.copy(alpha = 1f - progress)),
            ) {
                LocationActionContent(refreshing, lerp(colors.accentInk, colors.accent, progress))
            }
        }
    }
}

@Composable
private fun LocationActionContent(refreshing: Boolean, tint: Color) {
    val label = tr("Dodaj bieżącą miejscowość", "Unlock the current place", "Aktuellen Ort freischalten", "Desbloquear la localidad actual")
    Box(
        modifier = Modifier.semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (refreshing) {
            CircularProgressIndicator(Modifier.size(23.dp), color = tint, strokeWidth = 2.5.dp)
        } else {
            Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(28.dp), tint = tint)
        }
    }
}

@Composable
private fun HomePlaceCard(
    modifier: Modifier,
    place: Place,
    showFlag: Boolean,
    distance: String?,
    onOpen: () -> Unit,
    onGallery: () -> Unit,
    onRemoveRequest: () -> Unit,
) {
    val colors = GetDaTripDesign.colors
    val language = LocalAppLanguage.current
    val placeName = place.displayName(language)
    val shape = RoundedCornerShape(20.dp)
    val wave=LocalRefreshWave.current
    val view=LocalView.current
    val rowCenter=remember { floatArrayOf(.43f) }
    val card = Modifier.onGloballyPositioned {
        rowCenter[0]=(it.boundsInWindow().center.y / view.height.coerceAtLeast(1)).coerceIn(.08f,.94f)
    }.softPress().graphicsLayer {
        val t=(wave.progress.value*1.72f-(1f-rowCenter[0])*.72f).coerceIn(0f,1f)
        translationY=-4.dp.toPx()*kotlin.math.sin(t*3.141593f)
    }.tripSurface(shape)
    val sourceLabel = if (place.manuallyAdded) tr(
        "Dodane ręcznie", "Added manually", "Manuell hinzugefügt", "Añadida manualmente",
    ) else null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 78.dp)
            .then(card)
            .combinedClickable(
                role = Role.Button,
                onClick = {wave.placeAnchor=rowCenter[0]; onOpen()},
                onLongClickLabel = tr(
                    "Usuń $placeName z listy",
                    "Remove $placeName from the list",
                    "$placeName aus der Liste entfernen",
                    "Eliminar $placeName de la lista",
                ),
                onLongClick = onRemoveRequest,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (place.manuallyAdded) Icons.Filled.Add else Icons.Filled.Place,
                sourceLabel,
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(placeName, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val country = place.displayCountry(language)
            val flag = if (showFlag) countryFlag(place.countryCode) else null
            if (country.isNotBlank() || flag != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (flag != null) {
                        Text(flag, Modifier.clearAndSetSemantics {}, fontSize = 15.sp)
                        if (country.isNotBlank()) Spacer(Modifier.width(6.dp))
                    }
                    Text(country, style = MaterialTheme.typography.bodyMedium, color = colors.mutedText)
                }
            }
            if (distance != null) {
                Text(tr("$distance od Ciebie", "$distance away", "$distance entfernt", "A $distance de distancia"), style = MaterialTheme.typography.bodySmall, color = colors.accent)
            }
        }
        IconButton(onClick = onGallery) {
            Icon(
                Icons.Rounded.Collections,
                tr("Zdjęcia: $placeName", "Photos for $placeName", "Fotos für $placeName", "Fotos de $placeName"),
                tint = colors.accent,
            )
        }
    }
}

internal fun countryFlag(code: String): String? {
    val letters = code.trim().uppercase(Locale.ROOT)
    if (letters.length != 2 || letters.any { it !in 'A'..'Z' }) return null
    return buildString {
        letters.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) }
    }
}
