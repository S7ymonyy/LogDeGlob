package pl.getdatrip

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.google.firebase.firestore.*
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal const val VOICE_LIMIT = 30_000
internal const val VOICE_BYTES = 163_840
internal class VoiceClip(val data: ByteArray, val ms: Int) {
    init { require(ms in 500..VOICE_LIMIT && data.size in 1..VOICE_BYTES) }
}

internal fun voiceTime(ms: Int) = String.format(Locale.ROOT, "0:%02d", (ms+500)/1000)

internal class VoiceCapture(private val context: Context) {
    private var device: MediaRecorder? = null
    private var file: File? = null
    private var startAt = 0L
    fun level(): Int = runCatching { device?.maxAmplitude ?: 0 }.getOrDefault(0)
    val elapsed get() = (SystemClock.elapsedRealtime() - startAt).coerceIn(0L, VOICE_LIMIT.toLong()).toInt()

    @Suppress("DEPRECATION")
    fun start() {
        check(device == null)
        try {
            val tmp = File.createTempFile("record-", ".m4a", context.cacheDir)
            file = tmp
            val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            device = recorder
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(32000)
                setMaxDuration(VOICE_LIMIT + 500)
                setMaxFileSize(VOICE_BYTES.toLong())
                setOutputFile(tmp.absolutePath)
                prepare()
                start()
            }
            startAt = SystemClock.elapsedRealtime()
        } catch (e: Exception) { abort(); throw e }
    }

    fun finish(): VoiceClip {
        val duration = elapsed
        try {
            checkNotNull(device).stop()
            val source = checkNotNull(file)
            require(source.length() in 1..VOICE_BYTES.toLong())
            return VoiceClip(source.readBytes(), duration)
        } finally { abort() }
    }

    fun abort() {
        runCatching { device?.release() }
        device = null
        file?.delete()
        file = null
    }
}

// Fetch the binary only when the recipient presses Play. The chat listener
// receives lightweight metadata that older clients can display as text.
internal suspend fun postVoice(message: DocumentReference, user: SocialProfile, group: Boolean, clip: VoiceClip) {
    val fields = mutableMapOf<String, Any>(
        "senderUid" to user.uid, "text" to "🎙 " + voiceTime(clip.ms),
        "voiceMs" to clip.ms, "createdAt" to FieldValue.serverTimestamp(),
    )
    if (group) fields["name"] = user.displayName
    message.firestore.runTransaction { tx ->
        tx.set(message, fields)
        tx.set(message.collection("audio").document("clip"), mapOf("aac" to Blob.fromBytes(clip.data)))
    }.await()
}

internal suspend fun voiceBytes(post: DocumentReference): ByteArray {
    val snap = post.collection("audio").document("clip").get(Source.SERVER).await()
    return checkNotNull(snap.getBlob("aac")).toBytes().also { require(it.size in 1..VOICE_BYTES) }
}

internal data class Postcard(val file: File, val time: Long, val duration: Int)

internal fun digestKey(value: String): String {
    val hex = "0123456789abcdef"
    return buildString {
        for (byte in MessageDigest.getInstance("SHA-256").digest(value.toByteArray())) {
            append(hex[(byte.toInt() and 255) shr 4])
            append(hex[byte.toInt() and 15])
        }
    }
}

internal class Postcards(context: Context) {
    private val base = File(context.noBackupFilesDir, "postcards")
    private fun directory(id: String) = File(base, digestKey(id))
    suspend fun list(ids: Set<String>) = withContext(Dispatchers.IO) {
        ids.flatMap { directory(it).listFiles()?.toList().orEmpty() }.mapNotNull { item ->
            if (item.extension != "m4a" || item.length() !in 1..VOICE_BYTES.toLong()) return@mapNotNull null
            val parts = item.nameWithoutExtension.split('_')
            val time = parts.first().toLongOrNull() ?: return@mapNotNull null
            val ms = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            Postcard(item, time, ms)
        }.sortedByDescending { it.time }
    }

    suspend fun save(id: String, clip: VoiceClip) = withContext(Dispatchers.IO) {
        val dir = directory(id)
        dir.mkdirs()
        val tmp = File.createTempFile("note", ".tmp", dir)
        try {
            tmp.writeBytes(clip.data)
            check(tmp.renameTo(File(dir, "${System.currentTimeMillis()}_${clip.ms}_${UUID.randomUUID()}.m4a")))
        } finally { tmp.delete() }
    }
}
