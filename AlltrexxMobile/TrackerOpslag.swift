import Foundation
import Security

/// Sleutels horen niet in UserDefaults: daar staan ze leesbaar in en gaan ze mee in reservekopieën.
/// `ThisDeviceOnly` houdt ze op dit toestel; `AfterFirstUnlock` omdat tracking ook met vergrendeld scherm doorloopt.
/// Waarden van oudere app-versies verhuizen bij het lezen (zie `verhuisSleutels`). Weigert de Keychain,
/// dan blijft de waarde in UserDefaults staan: een sleutel kwijtraken is erger.
private enum SleutelKluis {
    private static func zoek(_ key: String) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: "info.cafferata.alltrexx.sleutels",
         kSecAttrAccount as String: key]
    }

    static func lees<Waarde: Codable>(_ key: String) -> Waarde? {
        if let oud = UserDefaults.standard.object(forKey: key) as? Waarde {
            bewaar(oud, key)
            return oud
        }
        var vraag = zoek(key)
        vraag[kSecReturnData as String] = true
        var antwoord: CFTypeRef?
        guard SecItemCopyMatching(vraag as CFDictionary, &antwoord) == errSecSuccess,
              let data = antwoord as? Data else { return nil }
        return try? JSONDecoder().decode(Waarde.self, from: data)
    }

    static func bewaar<Waarde: Codable>(_ waarde: Waarde, _ key: String) {
        guard let data = try? JSONEncoder().encode(waarde) else { return }
        let inhoud: [String: Any] = [kSecValueData as String: data,
                                     kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        var status = SecItemUpdate(zoek(key) as CFDictionary, inhoud as CFDictionary)
        if status == errSecItemNotFound {
            status = SecItemAdd(zoek(key).merging(inhoud) { $1 } as CFDictionary, nil)
        }
        if status == errSecSuccess {
            UserDefaults.standard.removeObject(forKey: key)
        } else {
            UserDefaults.standard.set(waarde, forKey: key)
        }
    }

    static func wis(_ key: String) {
        SecItemDelete(zoek(key) as CFDictionary)
        UserDefaults.standard.removeObject(forKey: key)
    }
}

/// Bewaart de gegevens van de eigen tracker lokaal op het toestel; de sleutels zelf in de Keychain.
enum TrackerOpslag {
    private static let tokenKey = "alltrexx-token"
    private static let typeKey = "alltrexx-type"
    private static let trackingActiefKey = "alltrexx-tracking-actief"
    private static let naamPerTypeKey = "alltrexx-naam-per-type"
    private static let trackerIdKey = "alltrexx-tracker-id"
    private static let onboardingGezienKey = "alltrexx-onboarding-gezien"
    private static let tokenPerTypeKey = "alltrexx-token-per-type"
    private static let trackerIdPerTypeKey = "alltrexx-tracker-id-per-type"

    /// Bij het starten: sleutels van oudere app-versies meteen naar de Keychain (lezen verhuist ze).
    static func verhuisSleutels() {
        _ = token
        let _: [String: String]? = SleutelKluis.lees(tokenPerTypeKey)
    }

    static var token: String? {
        get { SleutelKluis.lees(tokenKey) }
        set {
            if let newValue { SleutelKluis.bewaar(newValue, tokenKey) } else { SleutelKluis.wis(tokenKey) }
        }
    }

    static var type: TrackerType? {
        get { UserDefaults.standard.string(forKey: typeKey).flatMap(TrackerType.init(rawValue:)) }
        set { UserDefaults.standard.set(newValue?.rawValue, forKey: typeKey) }
    }

    /// Het numerieke tracker-id van de server (uit de sleutel-aanvraag), zodat we
    /// later naar precies deze tracker op alltrexx.live kunnen verwijzen.
    static var trackerId: Int? {
        get {
            let waarde = UserDefaults.standard.integer(forKey: trackerIdKey)
            return waarde > 0 ? waarde : nil
        }
        set { UserDefaults.standard.set(newValue ?? 0, forKey: trackerIdKey) }
    }

    /// Of de gebruiker tracking heeft aangezet — bepaalt of `LocatieManager` bij
    /// app-start automatisch weer moet beginnen met positie-updates versturen.
    static var trackingActief: Bool {
        get { UserDefaults.standard.bool(forKey: trackingActiefKey) }
        set { UserDefaults.standard.set(newValue, forKey: trackingActiefKey) }
    }

    /// Of het eenmalige introscherm al is getoond. Wordt NIET gewist bij
    /// 'Verwijder mijn gegevens' — eenmaal gezien blijft gezien.
    static var onboardingGezien: Bool {
        get { UserDefaults.standard.bool(forKey: onboardingGezienKey) }
        set { UserDefaults.standard.set(newValue, forKey: onboardingGezienKey) }
    }

    /// Ook het type is nodig: na opnieuw installeren staat de sleutel nog in de Keychain, maar is de keuze weg.
    static var heeftSleutel: Bool { type != nil && token != nil }

    /// Onthoudt per categorie (persoon, boot, ...) de laatst gebruikte naam,
    /// zodat je die terugziet als je later nog eens dezelfde categorie kiest.
    static func laatsteNaam(voor type: TrackerType) -> String? {
        let dict = UserDefaults.standard.dictionary(forKey: naamPerTypeKey) as? [String: String] ?? [:]
        return dict[type.rawValue]
    }

    static func bewaarNaam(_ naam: String, voor type: TrackerType) {
        var dict = UserDefaults.standard.dictionary(forKey: naamPerTypeKey) as? [String: String] ?? [:]
        dict[type.rawValue] = naam
        UserDefaults.standard.set(dict, forKey: naamPerTypeKey)
    }

    /// Onthoudt per categorie de aangemaakte sleutel (token + tracker-id), zodat je bij
    /// het opnieuw kiezen van datzelfde type dezelfde tracker hergebruikt in plaats van
    /// telkens een nieuwe sleutel bij de server aan te vragen.
    static func sleutelVoor(_ type: TrackerType) -> (token: String, trackerId: Int)? {
        let tokens: [String: String] = SleutelKluis.lees(tokenPerTypeKey) ?? [:]
        guard let token = tokens[type.rawValue], !token.isEmpty else { return nil }
        let ids = UserDefaults.standard.dictionary(forKey: trackerIdPerTypeKey) as? [String: Int] ?? [:]
        return (token, ids[type.rawValue] ?? 0)
    }

    static func bewaarSleutel(token: String, trackerId: Int, voor type: TrackerType) {
        var tokens: [String: String] = SleutelKluis.lees(tokenPerTypeKey) ?? [:]
        tokens[type.rawValue] = token
        SleutelKluis.bewaar(tokens, tokenPerTypeKey)
        var ids = UserDefaults.standard.dictionary(forKey: trackerIdPerTypeKey) as? [String: Int] ?? [:]
        ids[type.rawValue] = trackerId
        UserDefaults.standard.set(ids, forKey: trackerIdPerTypeKey)
    }

    /// Alle sleutels van dit toestel (huidig + per type), om ze bij 'Verwijder mijn gegevens' op de server te wissen.
    static var alleTokens: Set<String> {
        let perType: [String: String] = SleutelKluis.lees(tokenPerTypeKey) ?? [:]
        return Set(perType.values).union([token].compactMap { $0 }).filter { !$0.isEmpty }
    }

    /// Wist alle lokaal bewaarde trackergegevens (voor 'Verwijder mijn gegevens').
    static func wisAlles() {
        let defaults = UserDefaults.standard
        [tokenKey, tokenPerTypeKey].forEach(SleutelKluis.wis)
        [typeKey, trackingActiefKey, naamPerTypeKey, trackerIdKey, trackerIdPerTypeKey].forEach {
            defaults.removeObject(forKey: $0)
        }
    }
}
