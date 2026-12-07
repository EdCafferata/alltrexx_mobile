# Alltrexx Mobile

🔒 Laatste security check: 2026-12-07 21:02 CET

Alltrexx Mobile — iOS-app voor het Alltrexx platform. Kies bij het openen wat voor
tracker dit toestel is (persoon, boot, fiets, auto, trein, vliegtuig) en volg jezelf
mee op [alltrexx.live](https://alltrexx.live).

**Status:** 🟢 **LIVE in de App Store** sinds 10 nov 2026 (iOS 1.0; **iOS 1.0.1 live sinds 21 nov 2026**, macOS 1.0.1 live sinds 21 nov 2026; [App Store](https://apps.apple.com/nl/app/alltrexx-mobile/id1553691366)). Typeselectie + sleutel aanmaken, achtergrond-
locatie-tracking (throttled elke 15s), en een tabbar met drie schermen:
- **Status** — huidig type/naam, tracking starten/stoppen
- **Tracking** — eigen positie + route op de kaart, met per-categorie kaartlagen
  exact gelijk aan de website (OpenSeaMap voor boten, CyclOSM voor fietsen, OpenAIP
  luchtruim voor vliegtuigen, OpenRailwayMap voor treinen, OpenTopoMap voor wandelen)
- **Live kaart** — de volledige alltrexx.live-website ingebed

Zie `CLAUDE.md` voor de volledige feature-status en backlog (fastlane-metadata en
achtergrond-test op toestel staan nog open).

**Android:** een Kotlin/Compose-poort (zelfde functies) staat in `android/` — nog niet in Google Play.

## Eigenaar
- **Ed Cafferata** (edcafferata@icloud.com)
- **Ondersteund door:** The IT Crowd

## Locatie
`/Volumes/Backup-Ed/AI/alltrexx_mobile/`

## GitHub
https://github.com/EdCafferata/alltrexx_mobile — branch: `main`

## Sessie start
1. `git pull origin main`
2. Lees `CLAUDE.md` + dit bestand

## Sessie einde
1. `git add -A && git commit && git push`
2. Werk `CLAUDE.md` bij
