package pl.getdatrip.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import pl.getdatrip.*
import pl.getdatrip.ui.theme.*

internal fun filterFriends(friends: List<SocialFriend>, query: String): List<SocialFriend> {
    val part = directoryKey(query.trim()).lowercase()
    if (part.isBlank()) return friends
    return friends.filter { part in directoryKey(it.displayName).lowercase() }
}

@Composable
internal fun DirectorySetting(social: SocialState, profile: SocialProfile) {
    Row(Modifier.fillMaxWidth().toggleable(profile.listed, role=Role.Switch, enabled=!social.loading,
        onValueChange=social::setListed), verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(word("Znajdź mnie po nazwie","Find me by name"), style=MaterialTheme.typography.titleSmall)
            Muted(word("Inni użytkownicy zobaczą Twoją nazwę i będą mogli Cię zaprosić.",
                "Other users can see your name and invite you."))
        }
        Switch(profile.listed, null, enabled=!social.loading)
    }
}

@Composable
internal fun FriendSearch(social: SocialState, profile: SocialProfile, query: String, edit: (String) -> Unit, nfc: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var results by remember(query) { mutableStateOf<List<FriendTarget>?>(null) }
    var error by remember(query) { mutableStateOf(false) }
    var working by remember(query) { mutableStateOf(false) }
    val ready = query.trim().length >= 2 && !working
    fun search() {
        if (!ready) return
        keyboard?.hide()
        error = false
        working = true
        job?.cancel()
        job = scope.launch {
            try { results = social.findPeople(query) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = true }
            finally { working = false }
        }
    }
    fun changed(name: String) {
        if (name == query) return
        job?.cancel()
        edit(name.take(MAX_PROFILE_NAME_LENGTH))
    }
    Panel {
        Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(query, ::changed, Modifier.weight(1f),
                singleLine=true, label={ Text(word("Szukaj po nazwie","Search by name")) },
                leadingIcon={ Icon(Icons.Rounded.Search,null) },
                trailingIcon=if (query.isBlank()) null else { {
                    IconButton({ changed("") }) { Icon(Icons.Rounded.Close, word("Wyczyść","Clear")) }
                } },
                shape=RoundedCornerShape(18.dp), keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                keyboardActions=KeyboardActions(onSearch={ search() }))
            FilledTonalIconButton(nfc) {
                Icon(Icons.Rounded.Nfc, tr("Dodaj przez NFC", "Add via NFC", "Per NFC hinzufügen", "Añadir por NFC"))
            }
        }
        if (query.isBlank()) DirectorySetting(social,profile)
        else {
            if (query.trim().length < 2) Muted(tr("Wpisz co najmniej 2 znaki.", "Enter at least 2 characters.",
                "Gib mindestens 2 Zeichen ein.", "Introduce al menos 2 caracteres."))
            else FilledTonalButton(::search, Modifier.fillMaxWidth(), enabled=ready) {
                Text(word("Szukaj w LogDeGlobe","Search LogDeGlobe"))
            }
            if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error) Muted(word("Sprawdź połączenie i reguły Firestore.","Check your connection and Firestore rules."))
            results?.let { found ->
                val people = found.filter { row -> social.friends.none { it.uid == row.uid } }
                if (people.isEmpty()) Muted(word("Brak nowych osób. Wyszukiwanie po nazwie musi być włączone.",
                    "No new people. Name search must be enabled."))
                for (person in people) key(person.uid) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(person.displayName, Modifier.weight(1f), maxLines=2, overflow=TextOverflow.Ellipsis)
                        when {
                            social.outgoing.any { it.uid == person.uid } -> Muted(word("Wysłane","Sent"))
                            social.invitations.any { it.senderUid == person.uid } -> Muted(word("Otrzymane","Received"))
                            else -> TextButton({ social.invite(person) {} }, enabled=!social.loading) {
                                Text(word("Zaproś","Invite"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FriendRow(friend: SocialFriend, show: () -> Unit, chat: () -> Unit) {
    Row(Modifier.fillMaxWidth().tripSurface(RoundedCornerShape(20.dp)).padding(horizontal=12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable(role=Role.Button,onClick=show).padding(vertical=10.dp),
            horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
            SocialAvatar(friend.photo,38.dp,friend.frame)
            Text(friend.displayName, maxLines=2, overflow=TextOverflow.Ellipsis, style=MaterialTheme.typography.titleMedium)
        }
        IconButton(chat) {
            Icon(Icons.AutoMirrored.Rounded.Send, word("Napisz wiadomość","Send message"), tint=GetDaTripDesign.colors.accent)
        }
    }
}

@Composable
internal fun FriendDetail(social: SocialState, friend: SocialFriend, close: () -> Unit, chat: (() -> Unit)? = null) {
    val cover = rememberBanner(social, friend.uid)
    TripDialog(onDismissRequest=close,
        title={ Text(tr("Profil","Profile","Profil","Perfil")) },
        text={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                ProfileCover(cover)
                Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    SocialAvatar(friend.photo, 48.dp, friend.frame)
                    Column {
                        Text(friend.displayName,style=MaterialTheme.typography.titleMedium)
                        Muted(friend.score.toString()+" "+word("pkt","pts"))
                    }
                }
            }
        },
        dismissButton={ TextButton(close) { Text(word("Zamknij","Close")) } },
        confirmButton={ if(chat!=null) Button(chat) { Text(word("Napisz wiadomość","Send message")) } })
}
