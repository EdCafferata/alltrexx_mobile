package info.cafferata.alltrexx

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Bewaart het eigen tracker-token (na typeselectie) lokaal op het toestel — port van TrackerOpslag.swift.
 * Tokens staan versleuteld (AES-256-GCM, sleutel in de Android Keystore); ze gaan niet mee in back-ups.
 */
object Opslag {
    private const val PREFS = "tracker"
    private const val KEY_ALIAS = "alltrexx-token-sleutel"
    private lateinit var p: SharedPreferences

    /** Compose-zichtbare toestand, zodat schermen meteen bijwerken. */
    var token by mutableStateOf<String?>(null); private set
    var type by mutableStateOf<TrackerType?>(null); private set
    var trackingActief by mutableStateOf(false); private set
    var onboardingGezien by mutableStateOf(false); private set
    var sleutelGeweigerd by mutableStateOf(false)

    fun init(context: Context) {
        if (::p.isInitialized) return
        p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        token = p.getString("token", null)?.let(::ontsleutel)
        if (token == null && p.contains("token")) p.edit().remove("token").apply()   // onleesbaar → opnieuw kiezen
        type = TrackerType.van(p.getString("type", null))
        trackingActief = token != null && p.getBoolean("tracking-actief", false)
        onboardingGezien = p.getBoolean("onboarding-gezien", false)
    }

    val heeftSleutel get() = token != null
    val trackerId: Int? get() = p.getInt("tracker-id", 0).takeIf { it > 0 }

    fun zetTrackingActief(aan: Boolean) {
        trackingActief = aan
        p.edit().putBoolean("tracking-actief", aan).apply()
    }

    fun markeerOnboardingGezien() {
        onboardingGezien = true
        p.edit().putBoolean("onboarding-gezien", true).apply()
    }

    /** Maak dit de actieve tracker. */
    fun activeer(type: TrackerType, token: String, trackerId: Int) {
        this.token = token
        this.type = type
        sleutelGeweigerd = false
        p.edit()
            .putString("token", versleutel(token))
            .putString("type", type.code)
            .putInt("tracker-id", trackerId)
            .apply()
        zetTrackingActief(true)
    }

    /** Per categorie de laatst gebruikte naam (voorstel bij opnieuw kiezen). */
    fun laatsteNaam(type: TrackerType): String? = p.getString("naam-${type.code}", null)
    fun bewaarNaam(naam: String, type: TrackerType) = p.edit().putString("naam-${type.code}", naam).apply()

    /** Per categorie de aangemaakte sleutel, zodat hetzelfde type dezelfde tracker hergebruikt. */
    fun sleutelVoor(type: TrackerType): Pair<String, Int>? {
        val t = p.getString("token-${type.code}", null)?.let(::ontsleutel) ?: return null
        return t to p.getInt("id-${type.code}", 0)
    }

    fun bewaarSleutel(token: String, trackerId: Int, type: TrackerType) =
        p.edit().putString("token-${type.code}", versleutel(token)).putInt("id-${type.code}", trackerId).apply()

    /** Een door de server geweigerde sleutel weggooien (ook als per-type-sleutel). */
    fun vergeetHuidigeSleutel() {
        val t = type
        token = null
        sleutelGeweigerd = true
        zetTrackingActief(false)
        p.edit().remove("token").remove("tracker-id").apply {
            if (t != null) remove("token-${t.code}").remove("id-${t.code}")
        }.apply()
    }

    /** Wist alle lokaal bewaarde trackergegevens (voor 'Verwijder mijn gegevens'). Onboarding blijft gezien. */
    fun wisAlles() {
        val gezien = onboardingGezien
        p.edit().clear().putBoolean("onboarding-gezien", gezien).apply()
        token = null; type = null; trackingActief = false; sleutelGeweigerd = false
    }

    /** Alle tokens (huidig + per type), om ze bij 'Verwijder mijn gegevens' ook op de server te wissen. */
    fun alleTokens(): Set<String> =
        (listOfNotNull(token) + TrackerType.entries.mapNotNull { sleutelVoor(it)?.first }).toSet()

    // --- AES-GCM met een sleutel in de Android Keystore ---

    private fun sleutel(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    internal fun versleutel(tekst: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, sleutel()) }
        return Base64.encodeToString(c.iv + c.doFinal(tekst.toByteArray()), Base64.NO_WRAP)
    }

    internal fun ontsleutel(opgeslagen: String): String? = runCatching {
        val data = Base64.decode(opgeslagen, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, sleutel(), GCMParameterSpec(128, data, 0, 12))
        String(c.doFinal(data, 12, data.size - 12))
    }.getOrNull()
}

/**
 * Optionele kaartsleutels en weergave-instellingen.
 * De API-sleutels (OpenWeatherMap, OpenAIP) staan versleuteld met dezelfde Keystore-sleutel als de tokens.
 * Die Keystore-sleutel verlaat het toestel niet: na een back-up-herstel of toestelwissel zijn de
 * versleutelde waarden onleesbaar en worden ze weggegooid (opnieuw invoeren). De overige instellingen
 * gaan gewoon mee in de (versleutelde) back-up.
 */
object Instellingen {
    private const val OWM = "owm-v"          // versleuteld; "owm" was de oude, onversleutelde sleutel
    private const val OPENAIP = "openaip-v"  // idem voor "openaip"
    private lateinit var p: SharedPreferences
    var owmSleutel by mutableStateOf<String?>(null); private set
    var openAipSleutel by mutableStateOf<String?>(null); private set
    var neerslagStandaard by mutableStateOf(false); private set

    fun init(context: Context) {
        if (::p.isInitialized) return
        p = context.applicationContext.getSharedPreferences("instellingen", Context.MODE_PRIVATE)
        migreer("owm", OWM)
        migreer("openaip", OPENAIP)
        owmSleutel = lees(OWM)
        openAipSleutel = lees(OPENAIP)
        neerslagStandaard = p.getBoolean("neerslag-standaard", false) && owmSleutel != null
    }

    /** Oude onversleutelde waarde versleuteld overzetten en de platte tekst wissen. */
    private fun migreer(oud: String, nieuw: String) {
        val plat = p.getString(oud, null) ?: return
        p.edit().remove(oud).apply { if (!p.contains(nieuw)) putString(nieuw, Opslag.versleutel(plat)) }.apply()
    }

    private fun lees(sleutel: String): String? {
        val opgeslagen = p.getString(sleutel, null) ?: return null
        return Opslag.ontsleutel(opgeslagen) ?: run { p.edit().remove(sleutel).apply(); null }   // onleesbaar (bv. na herstel)
    }

    private fun bewaar(sleutel: String, waarde: String?) =
        p.edit().apply { if (waarde == null) remove(sleutel) else putString(sleutel, Opslag.versleutel(waarde)) }.apply()

    fun zetOwm(s: String?) {
        owmSleutel = s?.trim()?.ifEmpty { null }
        bewaar(OWM, owmSleutel)
        if (owmSleutel == null) zetNeerslagStandaard(false)
    }

    fun zetOpenAip(s: String?) {
        openAipSleutel = s?.trim()?.ifEmpty { null }
        bewaar(OPENAIP, openAipSleutel)
    }

    fun zetNeerslagStandaard(aan: Boolean) {
        neerslagStandaard = aan && owmSleutel != null
        p.edit().putBoolean("neerslag-standaard", neerslagStandaard).apply()
    }
}
