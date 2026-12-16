package info.cafferata.alltrexx

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Eigen live kaart (port van KaartViewController): positie, de route van deze sessie, kaartlagen per categorie,
 * optioneel neerslag (OpenWeatherMap) en luchtvaart (OpenAIP), en een windpijl (Open-Meteo). Start/Stop werkt
 * net als op het statusscherm.
 */
@Composable
fun TrackingKaartScherm(modifier: Modifier) {
    val context = LocalContext.current
    val startTracking = LocalStartTracking.current
    val type = Opslag.type
    var luchtvaartAan by remember { mutableStateOf(type == TrackerType.PLANE && Instellingen.openAipSleutel != null) }
    var instellingen by remember { mutableStateOf(false) }

    val kaart = remember {
        MapView(context).apply {
            setTileSource(Kaartlagen.basis(type))
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            controller.setZoom(15.0)
            TrackingService.huidig?.let { controller.setCenter(GeoPoint(it.latitude, it.longitude)) }
                ?: controller.setCenter(GeoPoint(52.2, 5.3)).also { controller.setZoom(7.5) }
        }
    }
    val lijn = remember { Polyline(kaart).apply { outlinePaint.color = android.graphics.Color.rgb(0, 122, 255); outlinePaint.strokeWidth = 12f } }
    val windMarker = remember { Marker(kaart).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER); infoWindow = null } }
    var lagen by remember { mutableStateOf<List<TilesOverlay>>(emptyList()) }

    // Lagen opnieuw opbouwen als de instellingen veranderen.
    LaunchedEffect(Instellingen.owmSleutel, Instellingen.neerslagStandaard, Instellingen.openAipSleutel, luchtvaartAan) {
        kaart.overlays.removeAll(lagen)
        val bronnen = Kaartlagen.extra(type, if (luchtvaartAan) Instellingen.openAipSleutel else null) +
            listOfNotNull(Instellingen.owmSleutel?.takeIf { Instellingen.neerslagStandaard }?.let { Kaartlagen.neerslag(it) })
        lagen = bronnen.map { Kaartlagen.laag(context, kaart, it) }
        kaart.overlays.addAll(0, lagen)
        if (lijn !in kaart.overlays) kaart.overlays.add(lijn)
        if (TrackingService.heeftToestemming(context) && kaart.overlays.none { it is MyLocationNewOverlay }) {
            kaart.overlays.add(MyLocationNewOverlay(GpsMyLocationProvider(context), kaart).apply { enableMyLocation() })
        }
        kaart.invalidate()
    }

    // Volg de positie tijdens tracking; zoom per categorie en snelheid (zoals iOS).
    val plek = TrackingService.huidig
    var gecentreerd by remember { mutableStateOf(false) }
    LaunchedEffect(plek, TrackingService.route.size) {
        lijn.setPoints(TrackingService.route.toList())
        if (plek != null) {
            val p = GeoPoint(plek.latitude, plek.longitude)
            if (Opslag.trackingActief) {
                val straal = gewensteStraal(type, if (plek.hasSpeed()) plek.speed.toDouble() else 0.0)
                val zoom = 16.0 - ln(straal / 300.0) / ln(2.0)
                if (gecentreerd) kaart.controller.animateTo(p, zoom.coerceIn(5.0, 18.0), 600L)
                else { kaart.controller.setZoom(zoom.coerceIn(5.0, 18.0)); kaart.controller.setCenter(p) }
            } else if (!gecentreerd) {
                kaart.controller.setZoom(16.0); kaart.controller.setCenter(p)
            }
            gecentreerd = true
        }
        kaart.invalidate()
    }

    // Wind: hooguit elke 5 minuten, afgeronde positie (≈ 1 km) naar Open-Meteo.
    var laatsteWind by remember { mutableLongStateOf(0L) }
    LaunchedEffect(plek) {
        if (plek == null || System.currentTimeMillis() - laatsteWind < 5 * 60_000) return@LaunchedEffect
        laatsteWind = System.currentTimeMillis()
        val wind = withContext(Dispatchers.IO) { haalWind(plek.latitude, plek.longitude) } ?: return@LaunchedEffect
        windMarker.position = GeoPoint(plek.latitude, plek.longitude)
        windMarker.icon = windIcoon(context, wind.first, wind.second)
        if (windMarker !in kaart.overlays) kaart.overlays.add(windMarker)
        kaart.invalidate()
    }
    DisposableEffect(Unit) { onDispose { kaart.onDetach() } }

    Box(modifier.fillMaxSize()) {
        AndroidView({ kaart }, Modifier.fillMaxSize().clipToBounds())
        if (Instellingen.owmSleutel != null && Instellingen.neerslagStandaard) {
            Neerslaglegenda(Modifier.align(Alignment.TopEnd).padding(12.dp))
        }
        Text(kaart.tileProvider.tileSource.copyrightNotice ?: "", Modifier.align(Alignment.BottomStart)
            .padding(start = 8.dp, bottom = 84.dp), fontSize = 10.sp, color = Color.DarkGray)
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (type == TrackerType.PLANE) {
                Button({
                    if (Instellingen.openAipSleutel == null) instellingen = true else luchtvaartAan = !luchtvaartAan
                }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(
                    containerColor = if (luchtvaartAan) Blauw else Color.White,
                    contentColor = if (luchtvaartAan) Color.White else Color.Black)) { Text(stringResource(R.string.luchtvaart)) }
            }
            val actief = Opslag.trackingActief
            Button({ if (actief) TrackingService.stop(context) else startTracking() }, Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = if (actief) Rood else Groen, contentColor = Color.White)) {
                Text(if (actief) "⏹ " + stringResource(R.string.stop) else "▶︎ " + stringResource(R.string.start))
            }
        }
    }
    if (instellingen) InstellingenScherm(onSluit = {
        instellingen = false
        if (Instellingen.openAipSleutel != null) luchtvaartAan = true
    })
}

/** Gewenste straal (m) rond de positie per categorie, meeschalend met de snelheid (zelfde waarden als iOS). */
private fun gewensteStraal(type: TrackerType?, v: Double): Double {
    val (basis, vooruit, maximum) = when (type) {
        TrackerType.PERSON -> Triple(200.0, 45.0, 1500.0)
        TrackerType.BIKE -> Triple(400.0, 60.0, 4000.0)
        TrackerType.CAR -> Triple(900.0, 60.0, 12000.0)
        TrackerType.BOAT -> Triple(1200.0, 60.0, 15000.0)
        TrackerType.TRAIN -> Triple(1500.0, 70.0, 25000.0)
        TrackerType.PLANE -> Triple(6000.0, 90.0, 120000.0)
        null -> Triple(700.0, 60.0, 8000.0)
    }
    return min(maximum, max(basis, max(0.0, v) * vooruit))
}

/** (richting in graden, snelheid in knopen) of null. */
private fun haalWind(lat: Double, lon: Double): Pair<Double, Double>? = runCatching {
    val f = { d: Double -> String.format(Locale.ROOT, "%.2f", d) }
    val tekst = URL("https://api.open-meteo.com/v1/forecast?latitude=${f(lat)}&longitude=${f(lon)}" +
        "&current=wind_speed_10m,wind_direction_10m&wind_speed_unit=kn").readText()
    val c = JSONObject(tekst).getJSONObject("current")
    c.getDouble("wind_direction_10m") to c.getDouble("wind_speed_10m")
}.getOrNull()

private fun beaufortVanKnopen(kn: Double): Int =
    listOf(1.0, 4.0, 7.0, 11.0, 17.0, 22.0, 28.0, 34.0, 41.0, 48.0, 56.0, 64.0).indexOfFirst { kn < it }.let { if (it < 0) 12 else it }

/** Windpijl (wijst waar de wind heen waait) met het Beaufort-getal. */
private fun windIcoon(context: android.content.Context, richting: Double, kn: Double): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val s = (56 * d).toInt()
    val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xCC000000.toInt(); c.drawCircle(s / 2f, s / 2f, s / 2f, p)
    c.save(); c.rotate((richting + 180).toFloat(), s / 2f, s / 2f)
    p.color = 0xFFFFFFFF.toInt()
    c.drawPath(Path().apply {
        moveTo(s / 2f, 6 * d); lineTo(s / 2f + 8 * d, 20 * d); lineTo(s / 2f - 8 * d, 20 * d); close()
    }, p)
    c.restore()
    p.textAlign = Paint.Align.CENTER; p.textSize = 13 * d; p.isFakeBoldText = true
    c.drawText("Bft ${beaufortVanKnopen(kn)}", s / 2f, s / 2f + 12 * d, p)
    return BitmapDrawable(context.resources, bmp)
}

@Composable
private fun Neerslaglegenda(modifier: Modifier) {
    val taal = LocalConfiguration.current.locales[0].language
    val rijen = listOf("0.1 mm/u" to Color(0x66A0C8F0), "0.5 mm/u" to Color(0xFF78A0F0), "2 mm/u" to Color(0xFF5064E6),
        "10 mm/u" to Color(0xFF3C28BE), "50+ mm/u" to Color(0xFF8C0096))
    Column(modifier.background(Color(0xA6000000), RoundedCornerShape(10.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(stringResource(R.string.neerslag), color = Color.White, fontSize = 11.sp)
        rijen.forEach { (t, k) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(k, RoundedCornerShape(3.dp)))
                Text(" " + t.replace("mm/u", if (taal == "nl") "mm/u" else "mm/h"), color = Color.White, fontSize = 10.sp)
            }
        }
    }
}

/** De live kaart van alltrexx.live (alle trackers, ook dit toestel), met de kaartlaag van je eigen type. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveKaartScherm(modifier: Modifier) {
    val type = Opslag.type
    // Eigen tracker meegeven: de site springt er dan naartoe en selecteert hem (alltrexx_live#26).
    val url = "https://alltrexx.live" + (type?.let { t ->
        "/?laag=${t.webPreset}&types=${t.code}" + (Opslag.trackerId?.let { "&tracker=$it" } ?: "")
    } ?: "")
    AndroidView({ c ->
        WebView(c).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Vaste (schermvullende) maat: met de standaard WRAP_CONTENT van AndroidView rekent de WebView
            // 100vh als 0 px en blijft de webkaart (height: 100vh) leeg.
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            webViewClient = WebViewClient()   // links binnen alltrexx.live in de app houden
            // Pas laden als de WebView een hoogte heeft: de webkaart leest bij het opstarten de
            // schermhoogte uit, en een WebView van 0 px hoog geeft anders een lege kaart.
            addOnLayoutChangeListener(object : android.view.View.OnLayoutChangeListener {
                override fun onLayoutChange(v: android.view.View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    if (b - t > 0) { removeOnLayoutChangeListener(this); loadUrl(url) }
                }
            })
        }
    }, modifier.fillMaxSize())
}
