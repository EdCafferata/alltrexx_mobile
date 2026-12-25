package info.cafferata.alltrexx

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Live status: tracking aan/uit, laatste positie, wachtrij, snelheid; plus de acties. Port van StatusViewController. */
@Composable
fun StatusScherm(modifier: Modifier, naarKaart: () -> Unit, naarLive: () -> Unit, onWijzig: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startTracking = LocalStartTracking.current
    var nu by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var instellingen by remember { mutableStateOf(false) }
    var vraagVerwijderen by remember { mutableStateOf(false) }
    var serverWisMislukt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); nu = System.currentTimeMillis() } }

    val type = Opslag.type
    val actief = Opslag.trackingActief
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${type?.emoji ?: ""} ${type?.let { stringResource(it.label) } ?: ""}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        type?.let { Opslag.laatsteNaam(it) }?.let {
            Text(it, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        val regels = buildList {
            if (Opslag.sleutelGeweigerd) add(stringResource(R.string.sleutel_geweigerd_status))
            add(stringResource(if (actief) R.string.tracking_actief else R.string.tracking_gestopt))
            PositieLogboek.laatste?.let {
                add(stringResource(R.string.laatste_positie,
                    DateUtils.getRelativeTimeSpanString(it.tijdstip, nu, DateUtils.SECOND_IN_MILLIS).toString()))
            }
            val wachtrij = PositieLogboek.aantalOnverzonden
            if (wachtrij == 0) { if (PositieLogboek.laatste != null) add(stringResource(R.string.alles_doorgestuurd)) }
            else add(stringResource(R.string.wachtrij, wachtrij))
            TrackingService.huidig?.takeIf { actief && it.hasSpeed() }?.let {
                add(stringResource(R.string.snelheid, Math.round(it.speed * 3.6).toInt()))
            }
            add(stringResource(R.string.sleutel_kort, Opslag.token?.takeLast(6) ?: stringResource(R.string.onbekend)))
        }
        Text(regels.joinToString("\n"), fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))

        Button(
            { if (actief) TrackingService.stop(context) else startTracking() },
            Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (actief) Rood else Groen, contentColor = Color.White),
        ) { Text(stringResource(if (actief) R.string.tracking_stoppen else R.string.tracking_starten), fontSize = 17.sp) }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(naarKaart, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Indigo, contentColor = Color.White)) {
                Text(stringResource(R.string.mijn_kaart))
            }
            Button(naarLive, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blauw, contentColor = Color.White)) {
                Text(stringResource(R.string.bekijk_live))
            }
        }
        FilledTonalButton({ instellingen = true }, Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.instellingen_knop))
        }
        TextButton(onWijzig) { Text(stringResource(R.string.wijzigen)) }
        TextButton({ vraagVerwijderen = true }) { Text(stringResource(R.string.verwijder_gegevens), color = Rood) }
    }

    if (instellingen) InstellingenScherm(onSluit = { instellingen = false })

    if (vraagVerwijderen) {
        AlertDialog(
            onDismissRequest = { vraagVerwijderen = false },
            title = { Text(stringResource(R.string.verwijderen_titel)) },
            text = { Text(stringResource(R.string.verwijderen_tekst)) },
            confirmButton = {
                TextButton({
                    vraagVerwijderen = false
                    TrackingService.stop(context)
                    val tokens = Opslag.alleTokens()
                    scope.launch {
                        // Tracker + posities ook op alltrexx.live wissen (alle sleutels van dit toestel).
                        val gelukt = withContext(Dispatchers.IO) { tokens.map { AlltrexxApi.verwijderTracker(it) }.all { it } }
                        // Pas lokaal wissen na bevestiging: zonder de sleutels is de tracker op de server niet meer te verwijderen.
                        if (gelukt) {
                            Opslag.wisAlles(); PositieLogboek.wisAlles(); TrackingService.route.clear()
                        } else serverWisMislukt = true
                    }
                }) { Text(stringResource(R.string.verwijderen), color = Rood) }
            },
            dismissButton = { TextButton({ vraagVerwijderen = false }) { Text(stringResource(R.string.annuleren)) } },
        )
    }
    if (serverWisMislukt) {
        AlertDialog(
            onDismissRequest = { serverWisMislukt = false }, text = { Text(stringResource(R.string.verwijderen_mislukt)) },
            confirmButton = { TextButton({ serverWisMislukt = false }) { Text("OK") } },
        )
    }
}
