package info.cafferata.alltrexx

import android.annotation.SuppressLint
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Eenmalig introscherm bij de allereerste start. */
@Composable
fun OnboardingScherm() {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Logo(96)
        Text(stringResource(R.string.welkom), Modifier.fillMaxWidth(), fontSize = 28.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center)
        Punt(Icons.Filled.LocationOn, stringResource(R.string.intro_1))
        Punt(Icons.Filled.Bolt, stringResource(R.string.intro_2))
        Punt(Icons.Filled.Shield, stringResource(R.string.intro_3))
        Button({ Opslag.markeerOnboardingGezien() }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.aan_de_slag), fontSize = 17.sp) }
    }
}

@Composable
private fun Punt(icoon: ImageVector, tekst: String) {
    Row {
        Icon(icoon, null, Modifier.width(28.dp), tint = Groen)
        Spacer(Modifier.width(14.dp))
        Text(tekst, fontSize = 16.sp)
    }
}

@Composable
fun Logo(grootte: Int) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.alltrexx_logo), null, Modifier.size(grootte.dp).clip(RoundedCornerShape(20.dp)))
    }
}

/** Kies wat voor tracker dit toestel is; maakt (of hergebruikt) een gratis sleutel op alltrexx.live. */
@Composable
fun TypeSelectieScherm(klaar: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var vraagNaamVoor by remember { mutableStateOf<TrackerType?>(null) }
    var bezig by remember { mutableStateOf(false) }
    var fout by remember { mutableStateOf<String?>(null) }
    val toestelNaam = remember {
        runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            ?: Build.MODEL
    }

    // getString draait hier in een klik-handler/coroutine, niet tijdens compositie.
    @SuppressLint("LocalContextGetResourceValueCall")
    fun kies(type: TrackerType, naam: String) {
        val bestaand = Opslag.sleutelVoor(type)
        if (bestaand != null && naam == Opslag.laatsteNaam(type)) {
            Opslag.activeer(type, bestaand.first, bestaand.second); klaar(); return
        }
        bezig = true
        scope.launch {
            try {
                val (token, id) = withContext(Dispatchers.IO) {
                    bestaand?.also { AlltrexxApi.wijzigNaam(it.first, naam) }
                        ?: AlltrexxApi.maakSleutel(naam, type).let { it.token to it.id }
                }
                Opslag.bewaarNaam(naam, type)
                if (bestaand == null) Opslag.bewaarSleutel(token, id, type)
                Opslag.activeer(type, token, id)
                klaar()
            } catch (e: Exception) {
                fout = if (bestaand != null) foutTekst(context, e)
                    else context.getString(R.string.sleutel_mislukt, foutTekst(context, e))
            } finally {
                bezig = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Logo(88)
        Text("Alltrexx Mobile", Modifier.fillMaxWidth().padding(top = 8.dp), fontSize = 30.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, fontFamily = FontFamily.SansSerif)
        Text(stringResource(R.string.wat_volgen), Modifier.fillMaxWidth().padding(bottom = 28.dp), fontSize = 17.sp,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TrackerType.entries.forEach { type ->
            val isActief = Opslag.heeftSleutel && Opslag.type == type
            Button(
                { vraagNaamVoor = type },
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                enabled = !bezig,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isActief) Groen else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isActief) Color.White else MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${type.emoji}  ${stringResource(type.label)}${if (isActief) "  ✓" else ""}", fontSize = 18.sp)
                    Opslag.laatsteNaam(type)?.let { Text(it, fontSize = 13.sp) }
                }
            }
        }
        if (bezig) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }

    vraagNaamVoor?.let { type ->
        var naam by remember(type) { mutableStateOf(Opslag.laatsteNaam(type) ?: toestelNaam) }
        AlertDialog(
            onDismissRequest = { vraagNaamVoor = null },
            title = { Text("${type.emoji} ${stringResource(type.label)}") },
            text = {
                Column {
                    Text(stringResource(R.string.naam_vraag))
                    OutlinedTextField(naam, { naam = it }, Modifier.padding(top = 12.dp), singleLine = true,
                        label = { Text(stringResource(R.string.naam)) })
                }
            },
            confirmButton = {
                TextButton({ vraagNaamVoor = null; kies(type, naam.trim().ifEmpty { toestelNaam }) }) { Text(stringResource(R.string.kiezen)) }
            },
            dismissButton = { TextButton({ vraagNaamVoor = null }) { Text(stringResource(R.string.annuleren)) } },
        )
    }
    fout?.let {
        AlertDialog(
            onDismissRequest = { fout = null }, title = { Text(stringResource(R.string.mislukt)) }, text = { Text(it) },
            confirmButton = { TextButton({ fout = null }) { Text("OK") } },
        )
    }
}

fun foutTekst(context: android.content.Context, e: Exception): String = when (e) {
    is ApiFout.TeVaak -> context.getString(R.string.fout_te_vaak)
    is ApiFout.TokenGeweigerd -> context.getString(R.string.fout_geweigerd)
    is ApiFout.Server -> context.getString(R.string.fout_server, e.detail)
    is ApiFout.OngeldigAntwoord -> context.getString(R.string.fout_onverwacht)
    else -> e.localizedMessage ?: context.getString(R.string.fout_onverwacht)
}
