package pl.getdatrip.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.tech.IsoDep
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import pl.getdatrip.*

private enum class NfcMode { Choose, Send, Receive, Confirm }

@Composable
internal fun FriendNfcDialog(social: SocialState, me: SocialProfile, onSent: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = remember(context) { context.nfcActivity() }
    val adapter = remember(context) { runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull() }
    val canSend = context.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
    val db = social.database ?: return
    val offers = remember(db) { db.collection("nearby") }
    var mode by remember { mutableStateOf(NfcMode.Choose) }
    var enabled by remember { mutableStateOf(adapter?.isEnabled == true) }
    var pending by remember { mutableStateOf<FriendTarget?>(null) }
    var failed by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(60) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val waiting = mode != NfcMode.Choose
    val session = remember(waiting) { UUID.randomUUID().toString().replace("-", "") }
    val activeSession by rememberUpdatedState(session)
    val error = word("Nie udało się połączyć. Spróbuj ponownie.","Connection failed. Try again.")
    fun reset(failure: Boolean) {
        mode = NfcMode.Choose
        failed = failure
        busy = false
        pending = null
    }
    DisposableEffect(lifecycle, adapter) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> enabled = adapter?.isEnabled == true
                Lifecycle.Event.ON_PAUSE -> {
                    FriendNfcCard.hide()
                    reset(false)
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(session, waiting) {
        if (waiting) {
            for (n in 60 downTo 1) { seconds = n; delay(1_000) }
            reset(true)
        }
    }
    if (mode == NfcMode.Send) {
        val ref = remember(session) { offers.document(session) }
        DisposableEffect(ref) {
            onDispose {
                FriendNfcCard.hide()
                // Revocation is best effort. Server time limits reads if the phone goes offline.
                ref.delete()
            }
        }
        LaunchedEffect(ref) {
            busy = true
            try {
                ref.set(mapOf("uid" to me.uid, "displayName" to me.displayName,
                    "createdAt" to FieldValue.serverTimestamp())).await()
                ensureActive()
                if (mode == NfcMode.Send && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    FriendNfcCard.show(session)
                    busy = false
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { reset(true) }
        }
    }
    if (mode == NfcMode.Receive && adapter != null && activity != null) {
        DisposableEffect(session, activity, adapter) {
            val active = AtomicBoolean(true)
            val listener = NfcAdapter.ReaderCallback { tag ->
                val found = runCatching {
                    IsoDep.get(tag)?.use { device ->
                        device.connect()
                        device.timeout = 3000
                        FriendNfcCard.read(device.transceive(FriendNfcCard.selectCommand))
                    }
                }.getOrNull()
                activity.runOnUiThread {
                    if (!active.compareAndSet(true,false) || mode != NfcMode.Receive) return@runOnUiThread
                    if (found == null) { reset(true); return@runOnUiThread }
                    busy = true
                    scope.launch {
                        try {
                            val snap = offers.document(found).get(Source.SERVER).await()
                            val uid = checkNotNull(snap.getString("uid"))
                            check(uid != me.uid)
                            if (mode == NfcMode.Receive && activeSession == session) {
                                pending = FriendTarget(uid, checkNotNull(snap.getString("displayName")), found)
                                mode = NfcMode.Confirm
                                busy = false
                            }
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { if (mode == NfcMode.Receive && activeSession == session) reset(true) }
                    }
                }
            }
            runCatching { adapter.enableReaderMode(activity, listener,
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null) }.onFailure { reset(true) }
            onDispose {
                active.set(false)
                runCatching { adapter.disableReaderMode(activity) }
            }
        }
    }
    TripDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Dodaj przez NFC", "Add via NFC", "Per NFC hinzufügen", "Añadir por NFC")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (adapter == null || activity == null) {
                    Muted(word("Ten telefon nie obsługuje NFC. Wyszukaj osobę po nazwie.",
                        "This phone has no NFC. Search by name instead."))
                } else if (!enabled) {
                    TextButton({ runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) } }) {
                        Text(word("Włącz NFC","Turn on NFC"))
                    }
                } else if (mode == NfcMode.Choose) {
                    Muted(word("Na jednym telefonie udostępnij profil, na drugim wybierz skanowanie.",
                        "Share a profile on one phone and scan on the other."))
                    if (canSend) FilledTonalButton({ failed = false; mode = NfcMode.Send }, Modifier.fillMaxWidth()) {
                        Text(word("Udostępnij profil","Share profile"))
                    }
                    Button({ failed = false; mode = NfcMode.Receive }, Modifier.fillMaxWidth()) {
                        Text(word("Skanuj telefon","Scan phone"))
                    }
                } else {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Nfc,null)
                        Text("NFC  ·  $seconds s")
                    }
                    if (mode == NfcMode.Confirm) Text(pending?.displayName.orEmpty(), style=MaterialTheme.typography.titleLarge)
                    else Muted(word("Zbliż do siebie odblokowane telefony. Pozostań na tym ekranie.",
                        "Hold both unlocked phones together. Stay on this screen."))
                }
                if (failed) Text(error, color=MaterialTheme.colorScheme.error)
                social.error?.let { Text(it, color=MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton = { TextButton(onClick=onDismiss) { Text(word("Zamknij","Close")) } },
        confirmButton = { pending?.let { person ->
            Button({ social.invite(person, onSent) }, enabled = !social.loading && !busy) {
                Text(word("Zaproś","Invite"))
            }
        } },
    )
}

private tailrec fun Context.nfcActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.nfcActivity()
    else -> null
}
