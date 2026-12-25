import Foundation

/// Antwoord van POST /api/sleutel/gratis — bevat het token waarmee dit toestel
/// later zijn positie mag versturen naar POST /api/mobiel/positie.
struct TrackerSleutel: Decodable {
    let id: Int
    let naam: String
    let type: String
    let token: String
}

enum AlltrexxAPIError: LocalizedError {
    case ongeldigAntwoord
    /// HTTP 403 — token onbekend, inactief of (gratis) abonnement verlopen.
    case tokenGeweigerd
    /// HTTP 429 — te veel aanvragen in korte tijd (rate limit van de server).
    case teVaak
    case server(String)

    var errorDescription: String? {
        switch self {
        case .ongeldigAntwoord:
            return String(localized: "De server gaf een onverwacht antwoord. Probeer het later opnieuw.")
        case .tokenGeweigerd:
            return String(localized: "De sleutel werd geweigerd (onbekend of verlopen).")
        case .teVaak:
            return String(localized: "Je hebt te snel achter elkaar sleutels aangemaakt. Wacht even en probeer het dan opnieuw.")
        case .server(let detail):
            return String(localized: "De server meldde een fout (\(detail)). Probeer het later opnieuw.")
        }
    }
}

/// Kleine, gerichte netwerkclient voor de Alltrexx Live backend (alltrexx.live).
enum AlltrexxAPI {
    static let basisURL = URL(string: "https://alltrexx.live")!

    /// Maakt een gratis inlogsleutel (tracker-token) aan voor dit toestel.
    static func maakSleutel(naam: String, type: TrackerType, completion: @escaping (Result<TrackerSleutel, Error>) -> Void) {
        var request = URLRequest(url: basisURL.appendingPathComponent("/api/sleutel/gratis"))
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try? JSONSerialization.data(withJSONObject: ["naam": naam, "type": type.rawValue])

        URLSession.shared.dataTask(with: request) { data, response, error in
            if let error = error {
                DispatchQueue.main.async { completion(.failure(error)) }
                return
            }
            if let http = response as? HTTPURLResponse {
                switch http.statusCode {
                case 429:
                    DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.teVaak)) }
                    return
                case 403:
                    DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.tokenGeweigerd)) }
                    return
                case 200...299:
                    break
                default:
                    DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.server("status \(http.statusCode)"))) }
                    return
                }
            }
            guard let data = data, let sleutel = try? JSONDecoder().decode(TrackerSleutel.self, from: data) else {
                DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.ongeldigAntwoord)) }
                return
            }
            DispatchQueue.main.async { completion(.success(sleutel)) }
        }.resume()
    }

    /// Stuurt een gelogde positie van dit toestel naar de server, met de meettijd erbij.
    /// `snelheid` is in m/s (zoals CoreLocation); de server rekent in km/u.
    static func stuurPositie(token: String, tijdstip: Date, lat: Double, lon: Double,
                             snelheid: Double? = nil, koers: Double? = nil, hoogte: Double? = nil, completion: @escaping (Result<Void, Error>) -> Void) {
        var request = URLRequest(url: basisURL.appendingPathComponent("/api/mobiel/positie"))
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        var body: [String: Any] = ["token": token, "lat": lat, "lon": lon,
                                   "tijdstip": Int64(tijdstip.timeIntervalSince1970 * 1000)]
        if let snelheid = snelheid { body["snelheid"] = snelheid * 3.6 }
        if let koers = koers { body["koers"] = koers }
        if let hoogte = hoogte { body["hoogte"] = hoogte }
        request.httpBody = try? JSONSerialization.data(withJSONObject: body)

        URLSession.shared.dataTask(with: request) { _, response, error in
            if let error = error {
                DispatchQueue.main.async { completion(.failure(error)) }
                return
            }
            guard let http = response as? HTTPURLResponse else {
                DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.ongeldigAntwoord)) }
                return
            }
            if http.statusCode == 403 {
                DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.tokenGeweigerd)) }
                return
            }
            // 400 = de server neemt deze positie nooit aan (bv. ouder dan 7 dagen): afgehandeld, niet blijven proberen.
            guard (200...299).contains(http.statusCode) || http.statusCode == 400 else {
                DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.server("status \(http.statusCode)"))) }
                return
            }
            DispatchQueue.main.async { completion(.success(())) }
        }.resume()
    }

    /// POST /api/mobiel/naam {token, naam}: wijzigt de naam waaronder deze tracker op de kaart staat.
    static func wijzigNaam(token: String, naam: String, completion: @escaping (Result<Void, Error>) -> Void) {
        var request = URLRequest(url: basisURL.appendingPathComponent("/api/mobiel/naam"))
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try? JSONSerialization.data(withJSONObject: ["token": token, "naam": naam])

        URLSession.shared.dataTask(with: request) { _, response, error in
            let status = (response as? HTTPURLResponse)?.statusCode ?? 0
            let resultaat: Result<Void, Error>
            if let error = error {
                resultaat = .failure(error)
            } else if (200...299).contains(status) {
                resultaat = .success(())
            } else {
                resultaat = .failure(status == 403 ? AlltrexxAPIError.tokenGeweigerd : AlltrexxAPIError.server("status \(status)"))
            }
            DispatchQueue.main.async { completion(resultaat) }
        }.resume()
    }

    /// Verwijdert alle trackers van dit toestel met hun posities op de server.
    /// `true` als de server alles heeft bevestigd; opnieuw proberen kan altijd.
    static func verwijderTrackers(tokens: Set<String>, completion: @escaping (Bool) -> Void) {
        let groep = DispatchGroup()
        var alles = true
        for token in tokens {
            groep.enter()
            verwijderTracker(token: token) { result in  // komt terug op de main queue
                if case .failure = result { alles = false }
                groep.leave()
            }
        }
        groep.notify(queue: .main) { completion(alles) }
    }

    /// POST /api/mobiel/verwijder {token}: wist deze tracker en zijn posities.
    /// 403 betekent dat de server de sleutel niet (meer) kent: al weg.
    static func verwijderTracker(token: String, completion: @escaping (Result<Void, Error>) -> Void) {
        var request = URLRequest(url: basisURL.appendingPathComponent("/api/mobiel/verwijder"))
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try? JSONSerialization.data(withJSONObject: ["token": token])

        URLSession.shared.dataTask(with: request) { _, response, error in
            if let error = error {
                DispatchQueue.main.async { completion(.failure(error)) }
                return
            }
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) || http.statusCode == 403 else {
                DispatchQueue.main.async { completion(.failure(AlltrexxAPIError.server("verwijderen niet beschikbaar"))) }
                return
            }
            DispatchQueue.main.async { completion(.success(())) }
        }.resume()
    }
}
