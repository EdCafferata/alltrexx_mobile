package info.cafferata.alltrexx

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.PackageInfoCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Optionele kaartsleutels, neerslag standaard tonen, fooienpot en beoordelen. Port van InstellingenViewController. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstellingenScherm(onSluit: () -> Unit) {
    val context = LocalContext.current
    val pot = remember { Fooienpot(context) }
    DisposableEffect(Unit) { pot.start(); onDispose { pot.stop() } }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Dialog(onSluit, DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(title = { Text(stringResource(R.string.instellingen)) },
                actions = { TextButton(onSluit) { Text(stringResource(R.string.gereed)) } })
        }) { p ->
            Column(Modifier.padding(p).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)) {
                Text(stringResource(R.string.lagen_uitleg), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                SleutelBlok(stringResource(R.string.owm_titel), stringResource(R.string.owm_aanvragen),
                    "https://home.openweathermap.org/api_keys", Instellingen.owmSleutel, Instellingen::zetOwm, ::open)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.neerslag_tonen), Modifier.weight(1f), fontSize = 16.sp)
                    Switch(Instellingen.neerslagStandaard, { Instellingen.zetNeerslagStandaard(it) },
                        enabled = Instellingen.owmSleutel != null)
                }

                SleutelBlok(stringResource(R.string.aip_titel), stringResource(R.string.aip_aanvragen),
                    "https://www.openaip.net/", Instellingen.openAipSleutel, Instellingen::zetOpenAip, ::open)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.steun_titel), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text(stringResource(R.string.steun_uitleg), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when {
                        pot.laden -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.padding(end = 8.dp)); Text(stringResource(R.string.fooien_laden))
                        }
                        pot.producten.isEmpty() -> Text(stringResource(R.string.fooien_binnenkort), fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.outline)
                        else -> pot.producten.forEach { prod ->
                            FilledTonalButton({ (context as? Activity)?.let { pot.koop(it, prod) } }, Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)) {
                                Text(stringResource(Fooienpot.label(prod.productId)) + " — " +
                                    (prod.oneTimePurchaseOfferDetails?.formattedPrice ?: ""))
                            }
                        }
                    }
                    Spacer(Modifier.padding(2.dp))
                    FilledTonalButton({ open("https://play.google.com/store/apps/details?id=${context.packageName}") },
                        Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(stringResource(R.string.beoordeel)) }
                }

                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                Text(stringResource(R.string.versie, info.versionName ?: "?", PackageInfoCompat.getLongVersionCode(info).toInt()),
                    Modifier.fillMaxWidth(), fontSize = 13.sp, color = MaterialTheme.colorScheme.outline,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    if (pot.bedankt) {
        AlertDialog(
            onDismissRequest = { pot.bedankt = false },
            title = { Text(stringResource(R.string.bedankt)) }, text = { Text(stringResource(R.string.bedankt_tekst)) },
            confirmButton = { TextButton({ pot.bedankt = false }) { Text(stringResource(R.string.graag_gedaan)) } },
        )
    }
}

@Composable
private fun SleutelBlok(titel: String, aanvraagTitel: String, aanvraagUrl: String, huidig: String?,
                        bewaar: (String?) -> Unit, open: (String) -> Unit) {
    var tekst by remember(huidig) { mutableStateOf(huidig ?: "") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(titel, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        Text(stringResource(if (huidig != null) R.string.sleutel_ingesteld else R.string.geen_sleutel), fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({ open(aanvraagUrl) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("🔑 $aanvraagTitel →")
        }
        OutlinedTextField(tekst, { tekst = it; bewaar(it) }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(stringResource(R.string.plak_sleutel)) })
        if (huidig != null) TextButton({ tekst = ""; bewaar(null) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text(stringResource(R.string.wissen), color = Rood)
        }
    }
}
