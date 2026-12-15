package pl.getdatrip.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.firebase.firestore.DocumentReference
import java.io.File
import java.io.FileInputStream
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*
import pl.getdatrip.*
import pl.getdatrip.data.Place

// One active transport per process. A change of screen or loss of foreground
// immediately releases the player. There is no background microphone service.
private object AudioFocus {
    var stop: (() -> Unit)? = null
    fun claim(release: () -> Unit) {
        stop?.invoke()
        stop = release
    }
}

@Composable
private fun OnAudioExit(cleanup: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current by rememberUpdatedState(cleanup)
    DisposableEffect(lifecycle) {
        val listener = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) current()
        }
        lifecycle.addObserver(listener)
        onDispose { lifecycle.removeObserver(listener); current() }
    }
}

@Composable
internal fun AudioPlayer(duration: Int, load: suspend () -> ByteArray) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var engine by remember { mutableStateOf<MediaPlayer?>(null) }
    var busy by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var error by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    val release: () -> Unit = remember {
        {
            job?.cancel()
            job = null
            engine?.release()
            engine = null
            playing = false
            busy = false
            position = 0
        }
    }
    fun close() {
        if (AudioFocus.stop === release) AudioFocus.stop = null
        release()
    }
    OnAudioExit { close() }
    LaunchedEffect(playing) {
        while (playing) {
            position = runCatching { engine?.currentPosition ?: 0 }.getOrDefault(0)
            delay(180)
        }
    }
    fun toggle() {
        val previous = engine
        if (previous != null) {
            try {
                if (playing) previous.pause() else previous.start()
                playing = !playing
            } catch (_: Exception) { close(); error = true }
            return
        }
        AudioFocus.claim(release)
        error = false
        busy = true
        job = scope.launch {
            try {
                val bytes = load()
                require(bytes.size in 1..VOICE_BYTES)
                ensureActive()
                val player = MediaPlayer()
                engine = player
                val tmp = File.createTempFile("play-", ".m4a", context.cacheDir)
                try {
                    tmp.writeBytes(bytes)
                    FileInputStream(tmp).use { player.setDataSource(it.fd) }
                } finally { tmp.delete() }
                player.setOnErrorListener { source, _, _ ->
                    if (engine === source) { close(); error = true }
                    true
                }
                player.setOnCompletionListener { if (engine === it) close() }
                player.setOnPreparedListener {
                    if (engine === it) {
                        busy = false
                        try { it.start(); playing = true } catch (_: Exception) { close(); error = true }
                    }
                }
                player.prepareAsync()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { close(); error = true }
        }
    }
    Column {
        Row(Modifier.widthIn(max = 222.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = ::toggle, enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) word("Pauza","Pause") else word("Odtwórz","Play"))
            }
            LinearProgressIndicator(progress = { (position.toFloat() / duration).coerceIn(0f,1f) },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            Text(voiceTime((duration-position).coerceAtLeast(0)), style = MaterialTheme.typography.labelLarge)
        }
        if (error) Muted(word("Nie udało się odtworzyć nagrania.","Could not play audio."))
    }
}

@Composable
internal fun VoiceButton(enabled: Boolean, local: Boolean = false, submit: suspend (VoiceClip) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val title = if (local) word("Pocztówki głosowe","Voice postcards") else word("Wiadomość głosowa","Voice message")
    FilledTonalIconButton(onClick = { open = true }, enabled = enabled) { Icon(Icons.Rounded.Mic, title) }
    if (open) RecorderDialog(title, local, { open = false }, submit)
}

@Composable
private fun RecorderDialog(title: String, local: Boolean, close: () -> Unit, submit: suspend (VoiceClip) -> Unit) {
    val context = LocalContext.current.applicationContext
    val recorder = remember { VoiceCapture(context) }
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    var clip by remember { mutableStateOf<VoiceClip?>(null) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    val permission = Manifest.permission.RECORD_AUDIO
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun begin() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        AudioFocus.stop?.invoke()
        AudioFocus.stop = null
        try {
            recorder.start()
            recording = true
            elapsed = 0
            error = 0
        } catch (_: Exception) { error = 2 }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) begin() else error = 1
    }
    fun stop() {
        if (!recording) return
        recording = false
        try { clip = recorder.finish() } catch (_: Exception) { error = 2 }
    }
    OnAudioExit { if (recording) { recorder.abort(); recording = false; error = 2 } }
    LaunchedEffect(recording) {
        while (recording) {
            elapsed = recorder.elapsed
            if (elapsed >= VOICE_LIMIT) stop() else delay(75)
        }
    }
    TripDialog(
        onDismissRequest = { if (!sending) close() }, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Muted(if (local) word("Tylko na tym telefonie · do 30 s","Only on this phone · up to 30 s")
                    else word("Do 30 s. Odsłuchaj przed wysłaniem.","Up to 30 s. Preview before sending."))
                val result = clip
                if (result != null) {
                    AudioPlayer(result.ms) { result.data }
                    TextButton({ clip = null; error = 0 }, enabled = !sending) { Text(word("Nagraj ponownie","Record again")) }
                } else if (recording) {
                    LinearProgressIndicator(progress = { elapsed / 30000f }, modifier = Modifier.fillMaxWidth())
                    Button(::stop, enabled = elapsed >= 600) {
                        Icon(Icons.Rounded.Stop, null)
                        Text(word("Zatrzymaj","Stop") + "  " + voiceTime(elapsed))
                    }
                } else {
                    Button({
                        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) begin()
                        else request.launch(permission)
                    }) { Icon(Icons.Rounded.Mic,null); Text(word("Nagraj","Record")) }
                }
                if (sending) LinearProgressIndicator(Modifier.fillMaxWidth())
                when (error) {
                    1 -> Muted(word("Zezwól na dostęp do mikrofonu w ustawieniach telefonu.","Allow microphone access in phone settings."))
                    2 -> Muted(word("Nagranie przerwane. Spróbuj ponownie.","Recording interrupted. Try again."))
                    3 -> Muted(word("Nie zapisano nagrania. Spróbuj ponownie.","Could not save audio. Try again."))
                }
            }
        },
        dismissButton = { TextButton(close,enabled = !sending) { Text(word("Anuluj","Cancel")) } },
        confirmButton = {
            val result = clip
            if (result != null) Button({
                sending = true
                error = 0
                scope.launch {
                    try { submit(result); close() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = 3 }
                    finally { sending = false }
                }
            }, enabled = !sending) { Text(if (local) word("Zapisz","Save") else word("Wyślij","Send")) }
        },
    )
}

@Composable
internal fun VoicePostcards(state: AppState, place: Place) = key(place.id) {
    val context = LocalContext.current.applicationContext
    val storage = remember { Postcards(context) }
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var remove by remember { mutableStateOf<Postcard?>(null) }
    var error by remember { mutableStateOf(false) }
    val items by produceState<List<Postcard>>(emptyList(), revision) {
        value = storage.list(state.photoPlaceIds(place.id))
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(word("Pocztówki głosowe","Voice postcards") + " · " + items.size, Modifier.weight(1f))
            VoiceButton(true, local = true) { storage.save(place.id, it); revision++ }
        }
        items.forEach { note -> key(note.file.name) {
            Text(DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(note.time)),
                style = MaterialTheme.typography.labelMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { AudioPlayer(note.duration) { withContext(Dispatchers.IO) { note.file.readBytes() } } }
                IconButton({ remove = note }) { Icon(Icons.Rounded.Delete,word("Usuń","Delete")) }
            }
        } }
        if (error) Muted(word("Nie udało się usunąć nagrania.","Could not delete audio."))
    }
    remove?.let { note ->
        TripDialog(onDismissRequest = { remove = null }, title = { Text(word("Usunąć nagranie?","Delete recording?")) },
            dismissButton = { TextButton({ remove = null }) { Text(word("Anuluj","Cancel")) } },
            confirmButton = { TextButton({
                remove = null
                scope.launch {
                    error = !withContext(Dispatchers.IO) { note.file.delete() }
                    revision++
                }
            }) { Text(word("Usuń","Delete")) } })
    }
}
