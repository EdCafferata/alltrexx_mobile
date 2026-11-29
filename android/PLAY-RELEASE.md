# Alltrexx Mobile Android: Google Play-release

**Package:** `info.cafferata.alltrexx` · **Versie:** 1.0.1 (vc1) · AAB: `android-release-builds/alltrexxmobile-1.0.1-vc1.aab` (NAS)
Signing: upload-sleutel `android-release-keys/alltrexx-release.keystore`, wachtwoorden in `~/.gradle/gradle.properties` (`ALLTREXX_*`).

## 1. App aanmaken (Ed, Play Console)
Alle apps → App maken → naam "Alltrexx Mobile", standaardtaal Nederlands, App, Gratis. Daarna kan de rest via de Play API
(service-account `the-it-crowd.json` rechten op deze app geven).

## 2. Store-vermelding
Klaar in `fastlane/metadata/android/` (nl-NL, en-US, de-DE): titel, korte en volledige beschrijving, icoon, feature graphic,
5 telefoon-screenshots. Categorie: **Kaarten en navigatie**. Website `https://alltrexx.live`, privacy `https://cafferata.info/alltrexx/privacy.html`
(controleer of die pagina ook Android en de kaartdiensten noemt).

## 3. App-content
- **Foreground-service-rechten (verplicht bij indienen):** type *Locatie*, use case "door de gebruiker gestart live locatie
  delen" (de gebruiker drukt op "Tracking starten"; vaste melding met Stop-knop). Video van de flow nodig (zoals bij BVK).
  Geen ACCESS_BACKGROUND_LOCATION.
- **Advertenties:** nee. **Doelgroep:** 13+. **IARC:** "deelt de locatie van de gebruiker met anderen" → **ja**.
- **Data safety:**
  - *Locatie → Exacte locatie:* **verzameld én gedeeld** (live zichtbaar voor iedereen op alltrexx.live), verplicht zodra
    je de app gebruikt, doel: app-functionaliteit. Opgeslagen op de server (bewaartermijn 7 jaar, zie privacybeleid).
  - *Locatie → Geschatte locatie:* **gedeeld** met kaarttegel-diensten (OSM, CyclOSM, OpenTopoMap, OpenSeaMap, Carto,
    OpenRailwayMap, Waymarked Trails) en Open-Meteo (afgerond op ~1 km), app-functionaliteit.
  - *Persoonsgegevens → Overige info:* de zelfgekozen trackernaam, verzameld én gedeeld (zichtbaar op de kaart), app-functionaliteit.
  - Versleuteld onderweg: ja. **Verwijderen:** ja, in de app ("Verwijder mijn gegevens" wist tracker en posities op de server)
    en op verzoek via het privacybeleid.
  - Geen account (alleen een anoniem tracker-token).

## 4. Fooien (optioneel)
3 verbruiksartikelen: `info.cafferata.alltrexx.tip.klein`, `.tip.gemiddeld`, `.tip.groot` (gelijk aan iOS).

## 5. Vóór indienen
Eerst de skill **pre-release-app-review** (verplicht) en een test op een echt toestel (intern testkanaal), ook een rit met het
scherm uit.

## Bekend
- De website alltrexx.live toont alleen een App Store-knop; voeg een Play Store-knop toe zodra de app live staat.
