import Foundation

/// Stuurt gelogde posities (bijna) real-time door naar Alltrexx Live, en vangt
/// onderbrekingen op: alles wat lokaal in `PositieLogboek` staat en nog niet is
/// bevestigd, wordt bij de eerstvolgende gelegenheid alsnog ingehaald. Zo sta je
/// vrijwel direct op de live kaart in plaats van met minutenlange vertraging.
enum PositieUploader {
    /// Minimale tijd tussen twee verzend-rondes, om een reeks snelle updates te bundelen.
    private static let minimaleTussentijd: TimeInterval = 3
    private static var laatstePoging: Date?
    private static var bezig = false

    /// Door `LocatieManager` aangeroepen zodra er een nieuwe positie is gelogd.
    static func nieuwePositie() {
        if let laatste = laatstePoging, Date().timeIntervalSince(laatste) < minimaleTussentijd {
            return
        }
        laatstePoging = Date()
        verstuurOnverzonden()
    }

    /// Verstuurt alle nog niet bevestigde posities op volgorde van meten; één ronde tegelijk.
    static func verstuurOnverzonden() {
        guard !bezig, let token = TrackerOpslag.token else { return }
        let wachtrij = PositieLogboek.onverzonden
        guard !wachtrij.isEmpty else { return }
        bezig = true
        verstuur(wachtrij[...], token: token)
    }

    /// Eén voor één; bij een fout stopt de ronde en blijft de rest in de wachtrij staan.
    private static func verstuur(_ wachtrij: ArraySlice<PositieLogEntry>, token: String) {
        guard let entry = wachtrij.first, TrackerOpslag.token == token else {
            bezig = false
            return
        }
        AlltrexxAPI.stuurPositie(token: token, tijdstip: entry.tijdstip, lat: entry.lat, lon: entry.lon, snelheid: entry.snelheid, koers: entry.koers, hoogte: entry.hoogte) { result in
            guard case .success = result else {
                bezig = false
                return
            }
            PositieLogboek.markeerVerzonden(entry.id)
            verstuur(wachtrij.dropFirst(), token: token)
        }
    }
}
