import UIKit

/// Eerste scherm van de app: kies wat voor tracker dit toestel is
/// (persoon, boot, fiets, auto, trein, vliegtuig) — zelfde typen als op de
/// webkaart van Alltrexx Live. Elke categorie vraagt om een eigen naam (met de
/// laatst gebruikte naam als voorstel) en de actief gekozen categorie wordt
/// gemarkeerd. Na keuze wordt er een gratis inlogsleutel aangemaakt bij de
/// server en lokaal bewaard.
final class TypeSelectieViewController: UIViewController {

    private let logoImageView: UIImageView = {
        let imageView = UIImageView(image: UIImage(named: "AlltrexxLogo"))
        imageView.contentMode = .scaleAspectFit
        imageView.layer.cornerRadius = 20
        imageView.layer.cornerCurve = .continuous
        imageView.layer.masksToBounds = true
        imageView.translatesAutoresizingMaskIntoConstraints = false
        return imageView
    }()

    /// Volle-breedte wrapper zodat het logo gecentreerd blijft binnen de stack,
    /// ook al heeft de stack (voor titel/knoppen) fill-alignment nodig.
    private let logoWrapper: UIView = {
        let view = UIView()
        return view
    }()

    private let titelLabel: UILabel = {
        let label = UILabel()
        label.text = "Alltrexx Mobile"
        let basis = UIFont.systemFont(ofSize: 30, weight: .heavy)
        label.font = basis.fontDescriptor.withDesign(.rounded).map { UIFont(descriptor: $0, size: 30) } ?? basis
        label.textAlignment = .center
        return label
    }()

    private let toelichtingLabel: UILabel = {
        let label = UILabel()
        label.text = String(localized: "Wat wil je volgen met dit toestel?")
        label.font = .systemFont(ofSize: 17, weight: .regular)
        label.textColor = .secondaryLabel
        label.textAlignment = .center
        label.numberOfLines = 0
        return label
    }()

    private lazy var activityIndicator: UIActivityIndicatorView = {
        let indicator = UIActivityIndicatorView(style: .medium)
        indicator.hidesWhenStopped = true
        return indicator
    }()

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground
        bouwLayout()
    }

    private func bouwLayout() {
        let knoppenStack = UIStackView(arrangedSubviews: TrackerType.allCases.map(maakTypeKnop))
        knoppenStack.axis = .vertical
        knoppenStack.spacing = 12
        knoppenStack.distribution = .fillEqually

        logoWrapper.addSubview(logoImageView)
        NSLayoutConstraint.activate([
            logoImageView.widthAnchor.constraint(equalToConstant: 88),
            logoImageView.heightAnchor.constraint(equalToConstant: 88),
            logoImageView.topAnchor.constraint(equalTo: logoWrapper.topAnchor),
            logoImageView.bottomAnchor.constraint(equalTo: logoWrapper.bottomAnchor),
            logoImageView.centerXAnchor.constraint(equalTo: logoWrapper.centerXAnchor),
        ])

        let hoofdStack = UIStackView(arrangedSubviews: [logoWrapper, titelLabel, toelichtingLabel, knoppenStack, activityIndicator])
        hoofdStack.axis = .vertical
        hoofdStack.spacing = 12
        hoofdStack.setCustomSpacing(20, after: logoWrapper)
        hoofdStack.setCustomSpacing(40, after: toelichtingLabel)
        hoofdStack.translatesAutoresizingMaskIntoConstraints = false

        view.addSubview(hoofdStack)
        NSLayoutConstraint.activate([
            hoofdStack.leadingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.leadingAnchor, constant: 24),
            hoofdStack.trailingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.trailingAnchor, constant: -24),
            hoofdStack.centerYAnchor.constraint(equalTo: view.safeAreaLayoutGuide.centerYAnchor),
        ])
    }

    private func maakTypeKnop(voor type: TrackerType) -> UIButton {
        let isActief = TrackerOpslag.heeftSleutel && TrackerOpslag.type == type
        let naam = TrackerOpslag.laatsteNaam(voor: type)

        var config = UIButton.Configuration.filled()
        config.title = isActief ? "\(type.emoji)  \(type.label)  ✓" : "\(type.emoji)  \(type.label)"
        config.subtitle = naam
        config.baseBackgroundColor = isActief ? .systemGreen : .secondarySystemBackground
        config.baseForegroundColor = isActief ? .white : .label
        config.cornerStyle = .large
        config.contentInsets = NSDirectionalEdgeInsets(top: 12, leading: 16, bottom: 12, trailing: 16)

        let button = UIButton(configuration: config)
        button.titleLabel?.font = .systemFont(ofSize: 18, weight: .medium)
        button.heightAnchor.constraint(greaterThanOrEqualToConstant: 56).isActive = true
        button.addAction(UIAction { [weak self] _ in self?.vraagNaamEnKies(type) }, for: .touchUpInside)
        return button
    }

    private func vraagNaamEnKies(_ type: TrackerType) {
        let voorstel = TrackerOpslag.laatsteNaam(voor: type) ?? UIDevice.current.name

        let alert = UIAlertController(
            title: "\(type.emoji) \(type.label)",
            message: String(localized: "Onder welke naam wil je dit toestel laten zien op Alltrexx Live?"),
            preferredStyle: .alert
        )
        alert.addTextField { textField in
            textField.text = voorstel
            textField.placeholder = String(localized: "Naam")
        }
        alert.addAction(UIAlertAction(title: String(localized: "Annuleren"), style: .cancel))
        alert.addAction(UIAlertAction(title: String(localized: "Kiezen"), style: .default) { [weak self, weak alert] _ in
            let naam = alert?.textFields?.first?.text?.trimmingCharacters(in: .whitespacesAndNewlines)
            self?.kiesType(type, naam: (naam?.isEmpty == false) ? naam! : voorstel)
        })
        present(alert, animated: true)
    }

    private func kiesType(_ type: TrackerType, naam: String) {
        // Bestaat er al een sleutel voor dit type? Hergebruik 'm i.p.v. een nieuwe aan te vragen.
        if let bestaand = TrackerOpslag.sleutelVoor(type) {
            guard naam != TrackerOpslag.laatsteNaam(voor: type) else {
                activeer(type, naam: naam, token: bestaand.token, trackerId: bestaand.trackerId)
                return
            }
            activityIndicator.startAnimating()
            AlltrexxAPI.wijzigNaam(token: bestaand.token, naam: naam) { [weak self] result in
                guard let self = self else { return }
                self.activityIndicator.stopAnimating()
                switch result {
                case .success:
                    self.activeer(type, naam: naam, token: bestaand.token, trackerId: bestaand.trackerId)
                case .failure(let error):
                    self.toonMelding(titel: String(localized: "Mislukt"), tekst: error.localizedDescription)
                }
            }
            return
        }

        activityIndicator.startAnimating()

        AlltrexxAPI.maakSleutel(naam: naam, type: type) { [weak self] result in
            guard let self = self else { return }
            self.activityIndicator.stopAnimating()

            switch result {
            case .success(let sleutel):
                TrackerOpslag.bewaarSleutel(token: sleutel.token, trackerId: sleutel.id, voor: type)
                self.activeer(type, naam: naam, token: sleutel.token, trackerId: sleutel.id)
            case .failure(let error):
                self.toonMelding(titel: String(localized: "Mislukt"), tekst: String(localized: "Kon geen sleutel aanmaken: \(error.localizedDescription)"))
            }
        }
    }

    private func activeer(_ type: TrackerType, naam: String, token: String, trackerId: Int) {
        TrackerOpslag.token = token
        TrackerOpslag.trackerId = trackerId > 0 ? trackerId : nil
        TrackerOpslag.type = type
        TrackerOpslag.trackingActief = true
        TrackerOpslag.bewaarNaam(naam, voor: type)
        view.window?.rootViewController = HoofdTabBarController()
        LocatieManager.shared.start()
    }

    private func toonMelding(titel: String, tekst: String) {
        let alert = UIAlertController(title: titel, message: tekst, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "OK", style: .default))
        present(alert, animated: true)
    }
}
