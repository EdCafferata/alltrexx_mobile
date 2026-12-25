package info.cafferata.alltrexx

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/** Antwoord van POST /api/sleutel/gratis. */
data class TrackerSleutel(val id: Int, val naam: String, val type: String, val token: String)

sealed class ApiFout : Exception() {
    object OngeldigAntwoord : ApiFout()
    /** HTTP 403 — token onbekend, inactief of verlopen. */
    object TokenGeweigerd : ApiFout()
    /** HTTP 429 — te veel aanvragen in korte tijd. */
    object TeVaak : ApiFout()
    data class Server(val detail: String) : ApiFout()
}

/** Kleine netwerkclient voor alltrexx.live (blokkerend: aanroepen vanaf Dispatchers.IO). Port van AlltrexxAPI.swift. */
object AlltrexxApi {
    const val BASIS = "https://alltrexx.live"

    fun maakSleutel(naam: String, type: TrackerType): TrackerSleutel {
        val (code, tekst) = post("/api/sleutel/gratis", JSONObject().put("naam", naam).put("type", type.code))
        when (code) {
            429 -> throw ApiFout.TeVaak
            403 -> throw ApiFout.TokenGeweigerd
            in 200..299 -> {}
            else -> throw ApiFout.Server("status $code")
        }
        val j = runCatching { JSONObject(tekst) }.getOrNull() ?: throw ApiFout.OngeldigAntwoord
        val token = j.optString("token").ifBlank { throw ApiFout.OngeldigAntwoord }
        return TrackerSleutel(j.optInt("id"), j.optString("naam", naam), j.optString("type", type.code), token)
    }

    /** Met de meettijd erbij; [PositieLogEntry.snelheid] is in m/s, de server rekent in km/u. */
    fun stuurPositie(token: String, p: PositieLogEntry) {
        val body = JSONObject().put("token", token).put("lat", p.lat).put("lon", p.lon)
            .put("tijdstip", p.tijdstip)
        p.snelheid?.let { body.put("snelheid", it * 3.6) }
        p.koers?.let { body.put("koers", it) }
        p.hoogte?.let { body.put("hoogte", it) }
        val (code, _) = post("/api/mobiel/positie", body)
        if (code == 403) throw ApiFout.TokenGeweigerd
        if (code == 400) return   // neemt de server nooit aan (bv. ouder dan 7 dagen): niet blijven proberen
        if (code !in 200..299) throw ApiFout.Server("status $code")
    }

    /** Wijzigt de naam waaronder deze tracker op de kaart staat. */
    fun wijzigNaam(token: String, naam: String) {
        val (code, _) = post("/api/mobiel/naam", JSONObject().put("token", token).put("naam", naam))
        if (code == 403) throw ApiFout.TokenGeweigerd
        if (code !in 200..299) throw ApiFout.Server("status $code")
    }

    /** Verwijdert tracker + alle posities op de server (alleen de token-houder kan dat). true = gelukt of al weg. */
    fun verwijderTracker(token: String): Boolean = runCatching {
        val (code, _) = post("/api/mobiel/verwijder", JSONObject().put("token", token))
        code in 200..299 || code == 403
    }.getOrDefault(false)

    private fun post(pad: String, body: JSONObject): Pair<Int, String> {
        val conn = URL(BASIS + pad).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("User-Agent", "AlltrexxMobile-Android")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val tekst = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return code to tekst
        } finally {
            conn.disconnect()
        }
    }
}
