package info.cafferata.alltrexx

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** Eén gelogde positie, met of deze al bevestigd is verzonden. */
data class PositieLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val tijdstip: Long = System.currentTimeMillis(),
    val lat: Double, val lon: Double,
    val snelheid: Double?, val koers: Double?, val hoogte: Double?,
    var verzonden: Boolean = false,
)

/**
 * Alle gelogde posities lokaal (bestand in de app-map), inclusief of ze al verzonden zijn — port van
 * PositieLogboek.swift. Verzonden posities ouder dan een week worden opgeruimd; onverzonden blijven
 * bewaard tot ze alsnog zijn verstuurd.
 */
object PositieLogboek {
    private const val BEWAAR_MS = 7L * 24 * 60 * 60 * 1000
    private lateinit var bestand: File
    private val entries = mutableListOf<PositieLogEntry>()

    var aantalOnverzonden by mutableIntStateOf(0); private set
    var laatste by mutableStateOf<PositieLogEntry?>(null); private set

    @Synchronized fun init(context: Context) {
        if (::bestand.isInitialized) return
        bestand = File(context.filesDir, "positie-logboek.json")
        runCatching {
            val arr = JSONArray(bestand.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                fun d(k: String) = if (o.has(k) && !o.isNull(k)) o.getDouble(k) else null
                entries += PositieLogEntry(o.getString("id"), o.getLong("t"), o.getDouble("lat"), o.getDouble("lon"),
                    d("v"), d("k"), d("h"), o.getBoolean("ok"))
            }
        }
        publiceer()
    }

    private fun publiceer() {
        aantalOnverzonden = entries.count { !it.verzonden }
        laatste = entries.lastOrNull()
    }

    private fun bewaar() {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().put("id", e.id).put("t", e.tijdstip).put("lat", e.lat).put("lon", e.lon)
                .put("v", e.snelheid ?: JSONObject.NULL).put("k", e.koers ?: JSONObject.NULL)
                .put("h", e.hoogte ?: JSONObject.NULL).put("ok", e.verzonden))
        }
        val tmp = File(bestand.parentFile, bestand.name + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(bestand)
    }

    @Synchronized fun voegToe(lat: Double, lon: Double, snelheid: Double?, koers: Double?, hoogte: Double?) {
        entries += PositieLogEntry(lat = lat, lon = lon, snelheid = snelheid, koers = koers, hoogte = hoogte)
        val grens = System.currentTimeMillis() - BEWAAR_MS
        entries.removeAll { it.verzonden && it.tijdstip < grens }
        bewaar(); publiceer()
    }

    @Synchronized fun onverzonden(): List<PositieLogEntry> = entries.filter { !it.verzonden }

    @Synchronized fun markeerVerzonden(id: String) {
        entries.firstOrNull { it.id == id }?.verzonden = true
        bewaar(); publiceer()
    }

    @Synchronized fun wisAlles() {
        entries.clear()
        bewaar(); publiceer()
    }
}
