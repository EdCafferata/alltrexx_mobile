import CoreLocation
import UIKit

/// Wordt door `LocatieManager` op de hoogte gehouden van elke nieuwe locatie,
/// los van hoe vaak dat daadwerkelijk naar de server wordt verstuurd.
protocol LocatieWaarnemer: AnyObject {
    func locatieBijgewerkt(_ locatie: CLLocation)
    /// De toestemming voor locatie is gewijzigd (of bleek bij het starten geweigerd).
    func locatieToestemmingGewijzigd()
}

/// Uitleg en doorverwijzing als de gebruiker locatie heeft geweigerd.
enum LocatieToestemming {
    static var uitleg: String {
        String(localized: "Alltrexx Mobile heeft je locatie nodig om je positie live te delen. Geef toestemming in Instellingen.")
    }

    static func openInstellingen() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }
}
