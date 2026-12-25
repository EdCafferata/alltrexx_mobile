import Foundation

/// Houdt de posities die nog verstuurd moeten worden lokaal bij (bestand in
/// Documents), zodat `PositieUploader` ze ook na een langere verbindingsonderbreking
/// kan inhalen. Verzonden posities gaan meteen weg; alleen de laatst gelogde blijft
/// staan, voor het statusscherm (#33).
enum PositieLogboek {
    private static let bestandsURL: URL = {
        let map = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        return map.appendingPathComponent("positie-logboek.json")
    }()

    private static var entries: [PositieLogEntry] = laad()

    private static func laad() -> [PositieLogEntry] {
        guard let data = try? Data(contentsOf: bestandsURL) else { return [] }
        return (try? JSONDecoder().decode([PositieLogEntry].self, from: data)) ?? []
    }

    private static func bewaar() {
        guard let data = try? JSONEncoder().encode(entries) else { return }
        try? data.write(to: bestandsURL, options: .atomic)
    }

    static func voegToe(lat: Double, lon: Double, snelheid: Double?, koers: Double?, hoogte: Double?) {
        entries.append(PositieLogEntry(lat: lat, lon: lon, snelheid: snelheid, koers: koers, hoogte: hoogte))
        schoonOp()
        bewaar()
    }

    static var onverzonden: [PositieLogEntry] { entries.filter { !$0.verzonden } }

    /// Aantal posities dat nog op bevestiging van de server wacht (voor het statusscherm).
    static var aantalOnverzonden: Int { entries.lazy.filter { !$0.verzonden }.count }

    /// De meest recent gelogde positie (voor het statusscherm).
    static var laatste: PositieLogEntry? { entries.last }

    static func markeerVerzonden(_ id: UUID) {
        guard let index = entries.firstIndex(where: { $0.id == id }) else { return }
        entries[index].verzonden = true
        schoonOp()
        bewaar()
    }

    /// Wist het volledige logboek (voor 'Verwijder mijn gegevens').
    static func wisAlles() {
        entries.removeAll()
        bewaar()
    }

    private static func schoonOp() {
        let laatsteID = entries.last?.id
        entries.removeAll { $0.verzonden && $0.id != laatsteID }
    }
}
