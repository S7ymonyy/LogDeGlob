package pl.getdatrip.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import pl.getdatrip.AppState
import pl.getdatrip.SocialState
import pl.getdatrip.SocialProfile
import pl.getdatrip.postVoice
import pl.getdatrip.voiceBytes

private data class Participant(val uid:String,val name:String,val since:Long?,val count:Int)
private data class Crew(val id:String,val name:String,val owner:String,val goal:Int,val members:List<String>,val players:List<Participant>)
private data class TeamNote(val id:String,val sender:String,val text:String,val uid:String?,val ms:Int?)

private fun DocumentSnapshot.crew():Crew? {
    if(getBoolean("closed")==true) return null
    val ids=(get("members") as? List<*>)?.filterIsInstance<String>() ?: return null
    val data=get("players") as? Map<*,*> ?: return null
    val players=ids.mapNotNull { uid ->
        val player=data[uid] as? Map<*,*> ?: return@mapNotNull null
        Participant(uid,player["name"] as? String ?: return@mapNotNull null,
            (player["since"] as? Timestamp)?.toDate()?.time,(player["count"] as? Number)?.toInt() ?: 0)
    }
    return Crew(id,getString("title") ?: return null,getString("owner") ?: return null,
        getLong("goal")?.toInt() ?: return null,ids,players)
}

@Composable
internal fun TeamScreen(social:SocialState,state:AppState,back:()->Unit) {
    val user=social.profile
    val db=social.database
    if(user==null || db==null) {
        Column { PageTitle(word("Grupy podróżnicze","Travel groups"),back); Muted(word("Zaloguj się w profilu.","Sign in from Profile.")) }
        return
    }
    key(user.uid) { Teams(db,user,social,state,back) }
}

@Composable private fun Teams(db:FirebaseFirestore,me:SocialProfile,social:SocialState,state:AppState,back:()->Unit) {
    val base=remember(db) { db.collection("travelTeams") }
    val scope=rememberCoroutineScope()
    var crews by remember { mutableStateOf<List<Crew>?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    fun perform(block:suspend ()->Unit) {
        if(busy) return
        busy=true
        error=false
        scope.launch {
            try { block() }
            catch(e:CancellationException) {throw e}
            catch(_:Exception){error=true}
            finally {busy=false}
        }
    }
    DisposableEffect(me.uid,revision) {
        val registration=base.whereArrayContains("members",me.uid).limit(50).addSnapshotListener { snap, failure ->
            if(failure!=null) { error=true; crews=null }
            else {
                val data=snap?.documents.orEmpty().mapNotNull { it.crew() }.sortedBy { it.name }
                crews=data
                if(data.none { it.id==selected }) selected=null
            }
        }
        onDispose { registration.remove() }
    }
    val team=crews?.find { it.id==selected }
    var album by rememberSaveable(selected) { mutableStateOf(false) }
    if (team != null && album) {
        BackHandler { album=false }
        TeamAlbum(base.document(team.id), team.name, team.owner, me, state.placePhotos) { album=false }
        return
    }
    val close:()->Unit = {
        if(selected!=null || creating) { selected=null;creating=false;confirm=false }
        else back()
    }
    BackHandler(enabled=selected!=null || creating,onBack=close)
    Column(Modifier.fillMaxSize().imePadding()) {
        PageTitle(team?.name ?: word("Grupy podróżnicze","Travel groups"),close)
        if(error) TextButton({revision++;error=false}) {
            Text(word("Sprawdź połączenie i reguły Firestore 1.4. Ponów","Check your connection and Firestore 1.4 rules. Retry"))
        }
        if(busy || (crews==null && !error)) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(team==null) {
            var title by rememberSaveable { mutableStateOf("") }
            var goal by rememberSaveable { mutableIntStateOf(10) }
            var invited by remember { mutableStateOf(listOf<String>()) }
            LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(!creating) {
                    item {
                        Button({creating=true}, Modifier.fillMaxWidth(),enabled=!busy && social.friends.isNotEmpty()) {
                            Text(word("Utwórz grupę","Create group"))
                        }
                        if(social.friends.isEmpty()) Muted(word("Dodaj znajomego w profilu, aby utworzyć grupę.",
                            "Add a friend in Profile to create a group."))
                    }
                    items(crews.orEmpty(),key={it.id}) { group ->
                        Panel {
                            Text(group.name,style=MaterialTheme.typography.titleLarge)
                            Goal(word("Wspólny cel","Team goal"),group.players.sumOf { it.count },group.goal,"")
                            TextButton({selected=group.id}) { Text(word("Otwórz grupę","Open group")+" · ${group.members.size}") }
                        }
                    }
                } else {
                    item {
                        Panel {
                            OutlinedTextField(title,{title=it.take(48)},label={Text(word("Nazwa grupy","Group name"))},singleLine=true)
                            Text(word("Wspólny cel · odwiedzone miejsca","Team goal · places visited"))
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                listOf(3,10,25,50,100).forEach { n -> FilterChip(goal==n,{goal=n},label={Text(n.toString())}) }
                            }
                            Muted(word("Wybierz do 5 znajomych. Członkowie zobaczą wspólny czat. Każdy osobno włącza udostępnianie wyniku.",
                                "Select up to 5 friends. Group members can read the group chat. Each person chooses whether to share a score."))
                        }
                    }
                    items(social.friends,key={it.uid}) { friend ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Checkbox(friend.uid in invited,{ checked ->
                                invited=if(checked) invited+friend.uid else invited-friend.uid
                            },enabled=friend.uid in invited || invited.size<5)
                            Text(friend.displayName)
                        }
                    }
                    item {
                        Button({
                            val fields=mapOf("title" to title.trim(), "owner" to me.uid,"goal" to goal,
                                "members" to (listOf(me.uid)+invited), "players" to emptyMap<String,Any>(),
                                "createdAt" to FieldValue.serverTimestamp())
                            perform {
                                val ref=base.add(fields).await()
                                creating=false;selected=ref.id
                                title="";invited=emptyList()
                            }
                        },enabled=title.isNotBlank() && invited.isNotEmpty() && !busy) {Text(word("Utwórz","Create"))}
                    }
                }
            }
        } else key(team.id) {
            val ref=base.document(team.id)
            FilledTonalButton({album=true}, Modifier.fillMaxWidth().padding(horizontal=14.dp), enabled=!busy) {
                Text(word("Wspólny album","Shared album"))
            }
            val player=team.players.find { it.uid==me.uid }
            val total=team.players.sumOf { it.count }
            val since=player?.since
            val count=remember(state.journal.visits,since) {
                if(since==null) 0 else state.journal.visits.filter { it.at>=since }.distinctBy { it.placeId }.size.coerceAtMost(team.goal)
            }
            val chat=ref.collection("chat")
            var posts by remember {mutableStateOf(emptyList<TeamNote>())}
            var message by rememberSaveable {mutableStateOf("")}
            DisposableEffect(revision) {
                val registration=chat.orderBy("createdAt",Query.Direction.DESCENDING).limit(50).addSnapshotListener { snapshot, failure ->
                    if(failure!=null) error=true
                    else posts=snapshot?.documents.orEmpty().map { TeamNote(it.id,it.getString("name").orEmpty(),it.getString("text").orEmpty(),it.getString("senderUid"),it.getLong("voiceMs")?.toInt()) }.asReversed()
                }
                onDispose { registration.remove() }
            }
            val listState=rememberLazyListState()
            LaunchedEffect(posts.lastOrNull()?.id) {
                if(posts.isNotEmpty()) listState.scrollToItem(posts.size)
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=listState,contentPadding=PaddingValues(14.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                item {
                    Panel {
                        Goal(if(total>=team.goal) word("Cel osiągnięty!","Goal reached!") else word("Wspólny cel","Team goal"),total,team.goal,"")
                        Muted(word("Liczą się różne miejsca odwiedzone po dołączeniu do wyzwania. Grupa widzi nazwę profilu i liczbę miejsc bez lokalizacji.",
                            "Count distinct places visited after joining. Members see your profile name and count without locations."))
                        team.players.forEach { Text("${it.name}   ·   ${it.count}") }
                        if(player==null) FilledTonalButton({
                            perform { ref.update("players.${me.uid}",mapOf("name" to me.displayName,"count" to 0,"since" to FieldValue.serverTimestamp())).await() }
                        },enabled=!busy) {Text(word("Dołącz do wyzwania","Join challenge"))}
                        else {
                            FilledTonalButton({ perform {
                                ref.update("players.${me.uid}.count",count,"players.${me.uid}.name",me.displayName).await()
                            } },enabled=!busy && since!=null && count>player.count) {
                                Text(word("Udostępnij wynik","Share score")+" · ${maxOf(count,player.count)}")
                            }
                        }
                        TextButton({confirm=true},enabled=!busy) {
                            Text(if(me.uid==team.owner) word("Zamknij grupę","Close group") else word("Opuść grupę","Leave group"))
                        }
                    }
                }
                items(posts,key={it.id}) { post -> Panel {
                    Text(post.sender,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    if (post.ms == null) Text(post.text) else {
                        val doc = chat.document(post.id)
                        AudioPlayer(post.ms) { voiceBytes(doc) }
                        if (post.uid == me.uid) {
                            var remove by remember { mutableStateOf(false) }
                            TextButton({ remove = true }) { Text(word("Usuń","Delete")) }
                            if (remove) TripDialog(onDismissRequest = { remove = false },
                                title = { Text(word("Usunąć nagranie?","Delete recording?")) },
                                dismissButton = { TextButton({ remove = false }) { Text(word("Anuluj","Cancel")) } },
                                confirmButton = { TextButton({
                                    remove = false
                                    perform {
                                        db.batch().delete(doc.collection("audio").document("clip")).delete(doc).commit().await()
                                    }
                                }) { Text(word("Usuń","Delete")) } })
                        }
                    }
                } }
            }
            Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                OutlinedTextField(message,{message=it.take(1200)},label={Text(word("Wiadomość","Message"))},
                    modifier=Modifier.weight(1f),maxLines=3)
                VoiceButton(!busy) { postVoice(chat.document(), me, true, it) }
                if (message.isNotBlank()) IconButton({
                    val sent=message
                    perform {
                        chat.add(mapOf("senderUid" to me.uid,"name" to me.displayName,"text" to sent.trim(),"createdAt" to FieldValue.serverTimestamp())).await()
                        if(message==sent) message=""
                    }
                },enabled=!busy && message.isNotBlank()) {Icon(Icons.AutoMirrored.Rounded.Send,word("Wyślij","Send"))}
            }
            if(confirm) TripDialog(onDismissRequest={confirm=false},title={Text(if(me.uid==team.owner)
                word("Zamknąć grupę dla wszystkich?","Close this group for everyone?") else word("Opuścić grupę?","Leave this group?"))},
                confirmButton={TextButton({
                    confirm=false
                    perform {
                        if(me.uid==team.owner) ref.update("members",listOf(me.uid),"players",emptyMap<String,Any>(),"closed",true).await()
                        else ref.update("members",FieldValue.arrayRemove(me.uid),"players.${me.uid}",FieldValue.delete()).await()
                        selected=null
                    }
                }){Text(word("Tak","Yes"))}},dismissButton={TextButton({confirm=false}){Text(word("Anuluj","Cancel"))}})
        }
    }
}
