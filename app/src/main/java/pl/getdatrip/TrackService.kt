package pl.getdatrip

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationRequestCompat
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import kotlinx.coroutines.*
import pl.getdatrip.data.*

internal const val TRACK_ACTION = "pl.getdatrip.TRACKS"
private const val STOP = "pl.getdatrip.END_TRACK"
private const val CHANNEL = "logdeglobe_track"
private const val NOTIFICATION = 4206
private val disk = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

internal data class TrackInfo(val file: File, val time: Long, val seconds: Long, val metres: Float)
internal data class Recording(val time: Long, val startElapsed: Long, val fixes: Int = 0, val metres: Float = 0f)
internal object TrackSession {
    var recording by mutableStateOf<Recording?>(null)
    var error by mutableStateOf(false)
    var revision by mutableIntStateOf(0)
    var starting by mutableStateOf(false)
    fun start(context: Context) {
        if (starting || recording != null) return
        starting = true
        error = false
        try {
            ContextCompat.startForegroundService(context, Intent(context, TrackService::class.java))
        } catch (_: Exception) { error = true; starting = false }
    }
    fun stop(context: Context) {
        context.stopService(Intent(context, TrackService::class.java))
    }
}

private fun directory(context: Context) = File(context.noBackupFilesDir, "tracks")

// The last line has the current totals even if the system stopped the service.
// Only the expanded trip loads coordinates. Reads and writes share a serial queue.
internal suspend fun trackHistory(context: Context, active: Long?) = withContext(disk) {
    directory(context).listFiles().orEmpty().mapNotNull { file ->
        val time = file.nameWithoutExtension.toLongOrNull() ?: return@mapNotNull null
        if (time == active || file.extension != "csv") return@mapNotNull null
        runCatching {
            RandomAccessFile(file, "r").use { input ->
                input.seek((input.length() - 320).coerceAtLeast(0))
                val rows = generateSequence { input.readLine() }.toList()
                val fields = rows.last { it.count { c -> c == ',' } == 3 }.split(',')
                TrackInfo(file, time, fields[0].toLong(), fields[1].toFloat())
            }
        }.getOrNull()
    }.sortedByDescending { it.time }
}

internal suspend fun removeTrack(item: TrackInfo) = withContext(disk) { item.file.delete() }

internal suspend fun trackLine(item: TrackInfo) = withContext(disk) {
    val points = ArrayList<TripStop>()
    // Bound the line drawn on the small preview. The full log remains intact.
    val stride = (item.file.length() / 48000 + 1).toInt().coerceAtLeast(1)
    var last: TripStop? = null
    item.file.bufferedReader().useLines { rows ->
        rows.forEachIndexed { index, row ->
            val values = row.split(',')
            val lat = values.getOrNull(2)?.toDoubleOrNull()
            val lon = values.getOrNull(3)?.toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                val point = TripStop(Place(index.toString(), "", lat, lon), 0)
                if (index % stride == 0) points.add(point)
                last = point
            }
        }
    }
    last?.let { if (it != points.lastOrNull()) points.add(it) }
    points.toList()
}

internal fun acceptableStep(distance: Float, accuracy: Float, seconds: Double): Boolean =
    seconds > 0 && distance.isFinite() && distance >= maxOf(5f, accuracy * .8f) &&
        distance <= seconds * 100.0 + accuracy

class TrackService : Service(), LocationListenerCompat {
    private val manager by lazy { getSystemService(LocationManager::class.java) }
    private var last: Location? = null
    private val writer = CoroutineScope(SupervisorJob() + disk)
    private var session: Recording? = null
    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        TrackSession.starting = false
        if (intent?.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (session != null) return START_NOT_STICKY
        try {
            check(ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            val gps = checkNotNull(manager)
            check(gps.isProviderEnabled(LocationManager.GPS_PROVIDER))
            val lang = AppState.get(this).language
            val title = lang.text("Tryb podróży","Trip mode","Reisemodus","Modo viaje")
            if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_LOW))
            val pending = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val open = PendingIntent.getActivity(this, NOTIFICATION,
                Intent(this, MainActivity::class.java).setAction(TRACK_ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), pending)
            val stop = PendingIntent.getService(this, NOTIFICATION, Intent(this, TrackService::class.java).setAction(STOP), pending)
            val notice = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("LogDeGlobe · " + title).setContentIntent(open)
                .setContentText(lang.text("Trwa zapis trasy GPS","Recording GPS track","GPS-Route wird aufgezeichnet","Grabando ruta GPS"))
                .setUsesChronometer(true).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_media_pause, lang.text("Zatrzymaj","Stop","Stopp","Detener"), stop).build()
            ServiceCompat.startForeground(this, NOTIFICATION, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            val request = LocationRequestCompat.Builder(5000L)
                .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY).setMinUpdateIntervalMillis(3500L).build()
            check(gps.subscribeForFixes(LocationManager.GPS_PROVIDER, request, this))
            session = Recording(System.currentTimeMillis(), SystemClock.elapsedRealtime())
            TrackSession.recording = session
        } catch (_: Exception) {
            TrackSession.error = true
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onProviderDisabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) { TrackSession.error = true; stopSelf() }
    }

    private fun append(record: Recording, point: Location?) {
        val duration = (SystemClock.elapsedRealtime() - record.startElapsed) / 1000
        val coords = if (point == null) "," else point.latitude.toString() + "," + point.longitude
        val row = "$duration,${record.metres},$coords\n"
        val dir = directory(applicationContext)
        writer.launch {
            try {
                dir.mkdirs()
                File(dir, "${record.time}.csv").appendText(row)
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    TrackSession.error = true
                    if (session?.time == record.time) stopSelf()
                }
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        val current = session ?: return
        if (!location.isRecentFix(12000, 40f) || location.elapsedRealtimeNanos / 1_000_000 < current.startElapsed) return
        val previous = last
        val step = previous?.distanceTo(location) ?: 0f
        if (previous != null && !acceptableStep(step, maxOf(previous.accuracy, location.accuracy),
                (location.elapsedRealtimeNanos - previous.elapsedRealtimeNanos) / 1e9)) return
        last = Location(location)
        val next = current.copy(fixes = current.fixes + 1, metres = current.metres + step)
        session = next
        TrackSession.recording = next
        append(next, location)
    }

    override fun onDestroy() {
        manager?.unsubscribeFromFixes(this)
        session?.let { record ->
            if (record.fixes > 0) append(record, null) else TrackSession.error = true
            TrackSession.recording = null
            TrackSession.revision++
        }
        session = null
        TrackSession.starting = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
