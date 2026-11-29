#!/usr/bin/env python3
"""Genereert de Android strings.xml (nl/en/de/fr/es) uit de iOS Localizable.xcstrings,
zodat iOS en Android dezelfde teksten houden:  python3 android/tools/maak_strings.py
Standaard (values/) = Engels, values-nl = Nederlands (de brontaal)."""
import json, os, re
from xml.sax.saxutils import escape

HIER = os.path.dirname(os.path.abspath(__file__))
XC = os.path.join(HIER, "../../AlltrexxMobile/Localizable.xcstrings")
RES = os.path.join(HIER, "../app/src/main/res")
TALEN = ["nl", "en", "de", "fr", "es"]

UIT_IOS = {
    "fout_onverwacht": "De server gaf een onverwacht antwoord. Probeer het later opnieuw.",
    "fout_geweigerd": "De sleutel werd geweigerd (onbekend of verlopen).",
    "fout_te_vaak": "Je hebt te snel achter elkaar sleutels aangemaakt. Wacht even en probeer het dan opnieuw.",
    "fout_server": "De server meldde een fout (%@). Probeer het later opnieuw.",
    "instellingen": "Instellingen",
    "lagen_uitleg": "Optionele kaartlagen. Zonder sleutel worden deze lagen verborgen; de app werkt verder gewoon.",
    "owm_titel": "🌧 Neerslag (OpenWeatherMap)", "owm_aanvragen": "Gratis OpenWeatherMap-sleutel aanvragen",
    "aip_titel": "✈️ Luchtvaart (OpenAIP)", "aip_aanvragen": "Gratis OpenAIP-sleutel aanvragen",
    "plak_sleutel": "Plak hier je gratis API-sleutel", "wissen": "Wissen",
    "neerslag_tonen": "Neerslag tonen op de kaart",
    "steun_titel": "❤️ Steun Alltrexx",
    "steun_uitleg": "Alltrexx Mobile is gratis. Met een kleine fooi steun je de verdere ontwikkeling — helemaal vrijblijvend.",
    "fooien_laden": "Donaties laden…", "beoordeel": "⭐ Beoordeel Alltrexx Mobile",
    "fooien_binnenkort": "Donaties zijn binnenkort beschikbaar.",
    "bedankt": "Bedankt! 🙏", "bedankt_tekst": "Je bijdrage helpt Alltrexx verder te ontwikkelen.", "graag_gedaan": "Graag gedaan",
    "sleutel_ingesteld": "✓ Sleutel ingesteld", "geen_sleutel": "Geen sleutel — laag verborgen",
    "fooi_klein": "☕️ Kleine fooi", "fooi_gemiddeld": "🥐 Gemiddelde fooi", "fooi_groot": "🍰 Grote fooi",
    "neerslag": "Neerslag",
    "welkom": "Welkom bij Alltrexx Mobile",
    "intro_1": "Deel je live positie met alltrexx.live, zodat anderen je op de kaart kunnen volgen.",
    "intro_2": "Je positie wordt (bijna) real-time doorgestuurd, ook als de app op de achtergrond draait.",
    "intro_3": "Alleen je positie en de naam die je kiest worden gedeeld. Je kunt alles op elk moment verwijderen.",
    "aan_de_slag": "Aan de slag",
    "type_persoon": "Persoon", "type_boot": "Boot", "type_fiets": "Fiets", "type_auto": "Auto",
    "type_trein": "Trein", "type_vliegtuig": "Vliegtuig",
    "luchtvaart": "✈️ Luchtvaart", "live_kaart": "Live kaart", "mijn_kaart": "🗺 Mijn kaart",
    "bekijk_live": "🌐 Bekijk mij live", "instellingen_knop": "⚙︎ Instellingen",
    "wijzigen": "Naam of type wijzigen", "verwijder_gegevens": "Verwijder mijn gegevens",
    "tracking_stoppen": "Tracking stoppen", "tracking_starten": "Tracking starten",
    "tracking_actief": "🟢 Tracking actief", "tracking_gestopt": "⚪️ Tracking gestopt",
    "laatste_positie": "Laatste positie: %@", "alles_doorgestuurd": "✓ Alles doorgestuurd",
    "wachtrij": "%lld positie(s) wachten op verzending", "snelheid": "Snelheid: %lld km/u",
    "onbekend": "onbekend", "sleutel_kort": "Sleutel …%@",
    "verwijderen_titel": "Gegevens verwijderen?",
    "verwijderen_tekst": "Dit stopt de tracking en verwijdert je tracker, sleutel en lokaal opgeslagen posities van dit toestel. Dit kan niet ongedaan worden gemaakt.",
    "annuleren": "Annuleren", "verwijderen": "Verwijderen",
    "wat_volgen": "Wat wil je volgen met dit toestel?",
    "naam_vraag": "Onder welke naam wil je dit toestel laten zien op Alltrexx Live?",
    "naam": "Naam", "kiezen": "Kiezen", "mislukt": "Mislukt", "sleutel_mislukt": "Kon geen sleutel aanmaken: %@",
    "status": "Status",
}

EIGEN = {
    "app_name": dict(nl="Alltrexx Mobile", en="Alltrexx Mobile", de="Alltrexx Mobile", fr="Alltrexx Mobile", es="Alltrexx Mobile"),
    "tracking": dict(nl="Tracking", en="Tracking", de="Tracking", fr="Suivi", es="Seguimiento"),
    "kanaal_naam": dict(nl="Live positie delen", en="Live location sharing", de="Live-Standort teilen",
                        fr="Partage de position en direct", es="Compartir ubicación en directo"),
    "melding_titel": dict(nl="Je positie wordt live gedeeld", en="Your position is shared live", de="Dein Standort wird live geteilt",
                          fr="Votre position est partagée en direct", es="Tu ubicación se comparte en directo"),
    "melding_tekst": dict(nl="Zichtbaar op alltrexx.live. Tik om de app te openen.", en="Visible on alltrexx.live. Tap to open the app.",
                          de="Sichtbar auf alltrexx.live. Tippen, um die App zu öffnen.", fr="Visible sur alltrexx.live. Touchez pour ouvrir l’app.",
                          es="Visible en alltrexx.live. Toca para abrir la app."),
    "stop": dict(nl="Stop", en="Stop", de="Stopp", fr="Arrêter", es="Detener"),
    "start": dict(nl="Start", en="Start", de="Start", fr="Démarrer", es="Iniciar"),
    "locatie_nodig": dict(
        nl="Alltrexx Mobile heeft je locatie nodig om je positie live te delen. Geef toestemming voor ‘Exacte locatie’.",
        en="Alltrexx Mobile needs your location to share your position live. Please allow ‘Precise location’.",
        de="Alltrexx Mobile benötigt deinen Standort, um deine Position live zu teilen. Bitte ‘Genauer Standort’ erlauben.",
        fr="Alltrexx Mobile a besoin de votre position pour la partager en direct. Autorisez la ‘Position exacte’.",
        es="Alltrexx Mobile necesita tu ubicación para compartirla en directo. Permite la ‘Ubicación exacta’."),
    "naar_instellingen": dict(nl="Naar instellingen", en="Open settings", de="Zu den Einstellungen", fr="Ouvrir les réglages", es="Abrir ajustes"),
    "verwijderd_lokaal": dict(
        nl="Je gegevens zijn van dit toestel verwijderd. Op alltrexx.live lukte het verwijderen nu niet; probeer het later opnieuw of mail ons.",
        en="Your data was deleted from this device. Deleting on alltrexx.live failed for now; try again later or email us.",
        de="Deine Daten wurden von diesem Gerät gelöscht. Auf alltrexx.live hat das Löschen gerade nicht geklappt; versuche es später erneut oder schreib uns.",
        fr="Vos données ont été supprimées de cet appareil. La suppression sur alltrexx.live a échoué pour l’instant ; réessayez plus tard ou écrivez-nous.",
        es="Tus datos se han borrado de este dispositivo. No se pudo borrar en alltrexx.live por ahora; inténtalo más tarde o escríbenos."),
    "sleutel_geweigerd_status": dict(
        nl="⚠️ Je sleutel is geweigerd. Kies opnieuw een type om een nieuwe sleutel te maken.",
        en="⚠️ Your key was rejected. Choose a type again to create a new key.",
        de="⚠️ Dein Schlüssel wurde abgelehnt. Wähle erneut einen Typ, um einen neuen Schlüssel zu erstellen.",
        fr="⚠️ Votre clé a été refusée. Choisissez à nouveau un type pour créer une nouvelle clé.",
        es="⚠️ Tu clave fue rechazada. Elige de nuevo un tipo para crear una clave nueva."),
    "gereed": dict(nl="Gereed", en="Done", de="Fertig", fr="Terminé", es="Listo"),
    "versie": dict(nl="Alltrexx Mobile %1$s (%2$d)", en="Alltrexx Mobile %1$s (%2$d)", de="Alltrexx Mobile %1$s (%2$d)",
                   fr="Alltrexx Mobile %1$s (%2$d)", es="Alltrexx Mobile %1$s (%2$d)"),
}

def android_fmt(s):
    n = [0]
    def sub(m):
        n[0] += 1
        return f"%{n[0]}$" + ("s" if m.group(0) == "%@" else "d")
    s = re.sub(r"%@|%lld", sub, s)
    return re.sub(r"%(?!\d+\$)", "%%", s)

def xml_tekst(s):
    s = escape(s).replace("'", "\\'").replace('"', '\\"')
    return "\\" + s if s[:1] in "@?" else s

def main():
    d = json.load(open(XC))["strings"]
    per_taal = {t: {} for t in TALEN}
    for naam, sleutel in UIT_IOS.items():
        if sleutel not in d:
            raise SystemExit(f"Sleutel ontbreekt in xcstrings: {sleutel!r}")
        loc = d[sleutel].get("localizations", {})
        for t in TALEN:
            w = loc.get(t, {}).get("stringUnit", {}).get("value") or sleutel
            per_taal[t][naam] = android_fmt(w)
    for naam, v in EIGEN.items():
        for t in TALEN:
            per_taal[t][naam] = v[t]
    for t in TALEN:
        map_ = "values" if t == "en" else f"values-{t}"
        os.makedirs(os.path.join(RES, map_), exist_ok=True)
        with open(os.path.join(RES, map_, "strings.xml"), "w") as f:
            f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Gegenereerd door tools/maak_strings.py; niet met de hand bewerken. -->\n<resources>\n')
            for naam in sorted(per_taal[t]):
                f.write(f'    <string name="{naam}">{xml_tekst(per_taal[t][naam])}</string>\n')
            f.write("</resources>\n")
    print("strings.xml geschreven voor", ", ".join(TALEN))

main()
