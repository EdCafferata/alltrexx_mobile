package info.cafferata.alltrexx

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.osmdroid.config.Configuration

val Groen = Color(0xFF34C759)
val Rood = Color(0xFFFF3B30)
val Blauw = Color(0xFF007AFF)
val Indigo = Color(0xFF5856D6)

/** Start tracking, eerst toestemming vragen voor locatie (en meldingen, voor de vaste melding). */
val LocalStartTracking = compositionLocalOf<() -> Unit> { {} }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Opslag.init(this); Instellingen.init(this); PositieLogboek.init(this)
        TrackingService.appContext = applicationContext
        Configuration.getInstance().apply {
            load(this@MainActivity, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = packageName
        }
        // Tracking stond aan (bijv. na herstart van de app): weer oppakken zolang de app open is.
        if (Opslag.trackingActief && TrackingService.heeftToestemming(this) && !TrackingService.actief) {
            TrackingService.start(this)
        }
        PositieUploader.verstuurOnverzonden()
        setContent { AlltrexxThema { App() } }
    }
}

@Composable
fun AlltrexxThema(inhoud: @Composable () -> Unit) {
    val schema = if (isSystemInDarkTheme()) darkColorScheme(primary = Groen, onPrimary = Color.White)
    else lightColorScheme(primary = Groen, onPrimary = Color.White)
    MaterialTheme(colorScheme = schema, content = inhoud)
}

@Composable
private fun App() {
    val context = LocalContext.current
    var toestemmingUitleg by remember { mutableStateOf(false) }
    val vraag = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.ACCESS_FINE_LOCATION] == true) TrackingService.start(context)
        else { Opslag.zetTrackingActief(false); toestemmingUitleg = true }
    }
    val startTracking: () -> Unit = {
        if (TrackingService.heeftToestemming(context)) TrackingService.start(context)
        else vraag.launch(buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalStartTracking provides startTracking) {
        var kiesType by rememberSaveable { mutableStateOf(false) }
        when {
            !Opslag.onboardingGezien -> OnboardingScherm()
            !Opslag.heeftSleutel || kiesType -> TypeSelectieScherm(klaar = { kiesType = false; startTracking() })
            else -> Hoofdscherm(onWijzig = { kiesType = true })
        }
    }

    if (toestemmingUitleg) {
        AlertDialog(
            onDismissRequest = { toestemmingUitleg = false },
            text = { Text(stringResource(R.string.locatie_nodig)) },
            confirmButton = {
                TextButton({
                    toestemmingUitleg = false
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }) { Text(stringResource(R.string.naar_instellingen)) }
            },
            dismissButton = { TextButton({ toestemmingUitleg = false }) { Text(stringResource(R.string.annuleren)) } },
        )
    }
}

@Composable
private fun Hoofdscherm(onWijzig: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(bottomBar = {
        NavigationBar {
            NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.Info, null) }, label = { Text(stringResource(R.string.status)) })
            NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Filled.Map, null) }, label = { Text(stringResource(R.string.tracking)) })
            NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Filled.Public, null) }, label = { Text(stringResource(R.string.live_kaart)) })
        }
    }) { p ->
        val m = Modifier.padding(p)
        when (tab) {
            1 -> TrackingKaartScherm(m)
            2 -> LiveKaartScherm(m)
            else -> StatusScherm(m, naarKaart = { tab = 1 }, naarLive = { tab = 2 }, onWijzig = onWijzig)
        }
    }
}
