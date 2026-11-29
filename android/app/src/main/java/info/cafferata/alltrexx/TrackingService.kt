package info.cafferata.alltrexx

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import org.osmdroid.util.GeoPoint

/**
 * Live positie delen — port van LocatieManager.swift. Een foreground service (door de gebruiker gestart,
 * met vaste melding) blijft GPS-posities ontvangen als de app op de achtergrond staat. Logfrequentie en
 * nauwkeurigheid passen zich aan de snelheid aan om de batterij te sparen. Geen achtergrondlocatie-
 * toestemming nodig: de service draait alleen zolang de gebruiker hem aan laat staan.
 */
class TrackingService : Service() {
    private val lm by lazy { getSystemService(LocationManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var laatstGelogd = 0L
    private var logInterval = 10_000L
    private var profiel = -1

    private val luisteraar = LocationListener { l -> bijLocatie(l) }
    private val veiligheid = object : Runnable {
        // Flusht de wachtrij ook als er even geen nieuwe positie komt (bijv. weer online terwijl je stilstaat).
        override fun run() { PositieUploader.verstuurOnverzonden(); handler.postDelayed(this, 60_000) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Opslag.init(this); PositieLogboek.init(this)
        if (intent?.action == ACTIE_STOP) {
            Opslag.zetTrackingActief(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!heeftToestemming(this) || !Opslag.heeftSleutel) { stopSelf(); return START_NOT_STICKY }
        ServiceCompat.startForeground(this, MELDING_ID, melding(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        actief = true
        pasProfielAan(0.0)
        handler.removeCallbacks(veiligheid)
        handler.postDelayed(veiligheid, 60_000)
        return START_STICKY
    }

    override fun onDestroy() {
        actief = false
        handler.removeCallbacks(veiligheid)
        lm.removeUpdates(luisteraar)
        super.onDestroy()
    }

    /** Zuinig als je (vrijwel) stilstaat, vloeiend als je snel beweegt — zelfde drempels als iOS. */
    @SuppressLint("MissingPermission")
    private fun pasProfielAan(snelheid: Double) {
        val nieuw = when { snelheid < 1.0 -> 0; snelheid < 8.0 -> 1; else -> 2 }
        if (nieuw == profiel) return
        profiel = nieuw
        val (minTijd, afstand, interval) = when (nieuw) {
            0 -> Triple(10_000L, 50f, 30_000L)
            1 -> Triple(3_000L, 25f, 10_000L)
            else -> Triple(1_000L, 20f, 5_000L)
        }
        logInterval = interval
        lm.removeUpdates(luisteraar)
        try {
            val aanbieder = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER
            else LocationManager.NETWORK_PROVIDER
            lm.requestLocationUpdates(aanbieder, minTijd, afstand, luisteraar, Looper.getMainLooper())
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun bijLocatie(l: Location) {
        huidig = l
        route.add(GeoPoint(l.latitude, l.longitude))
        if (route.size > 5000) route.removeAt(0)
        val snelheid = if (l.hasSpeed()) l.speed.toDouble() else null
        pasProfielAan(snelheid ?: 0.0)
        val nu = System.currentTimeMillis()
        if (laatstGelogd == 0L || nu - laatstGelogd >= logInterval) {
            laatstGelogd = nu
            PositieLogboek.voegToe(
                l.latitude, l.longitude, snelheid,
                if (l.hasBearing()) l.bearing.toDouble() else null,
                if (l.hasAltitude()) l.altitude else null,
            )
            PositieUploader.nieuwePositie()
        }
    }

    private fun melding(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(KANAAL, getString(R.string.kanaal_naam), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, TrackingService::class.java).setAction(ACTIE_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, KANAAL)
            .setSmallIcon(R.drawable.ic_melding)
            .setContentTitle(getString(R.string.melding_titel))
            .setContentText(getString(R.string.melding_tekst))
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop), stop)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val KANAAL = "tracking"
        private const val MELDING_ID = 1
        private const val ACTIE_STOP = "info.cafferata.alltrexx.STOP"

        /** Voor de schermen: laatste positie en de route van deze sessie. */
        var huidig by mutableStateOf<Location?>(null); private set
        val route = mutableStateListOf<GeoPoint>()
        var actief by mutableStateOf(false); private set

        fun heeftToestemming(c: Context) =
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun start(c: Context) {
            Opslag.zetTrackingActief(true)
            ContextCompat.startForegroundService(c, Intent(c, TrackingService::class.java))
        }

        fun stop(c: Context) {
            Opslag.zetTrackingActief(false)
            c.stopService(Intent(c, TrackingService::class.java))
        }

        /** Server weigert de sleutel: stoppen en de gebruiker een nieuwe laten kiezen. */
        internal var appContext: Context? = null
        fun weigering() {
            Opslag.vergeetHuidigeSleutel()
            appContext?.let { it.stopService(Intent(it, TrackingService::class.java)) }
        }
    }
}
