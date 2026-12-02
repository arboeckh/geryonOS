import GeryonCore
import ManagedSettings
import ManagedSettingsUI
import UIKit

/// What a blocked app looks like: geryon's page, saying the app is held below.
final class ShieldLook: ShieldConfigurationDataSource {
    private let paper = UIColor(red: 0xDD / 255, green: 0xD6 / 255, blue: 0xC6 / 255, alpha: 1)
    private let ink = UIColor(red: 0x17 / 255, green: 0x13 / 255, blue: 0x0F / 255, alpha: 1)
    private let faded = UIColor(red: 0x4A / 255, green: 0x42 / 255, blue: 0x38 / 255, alpha: 1)
    private let red = UIColor(red: 0x8C / 255, green: 0x17 / 255, blue: 0x10 / 255, alpha: 1)
    private let bone = UIColor(red: 0xF5 / 255, green: 0xEF / 255, blue: 0xE0 / 255, alpha: 1)

    override func configuration(shielding application: Application) -> ShieldConfiguration {
        let id = application.token.flatMap { AppChoices.target(for: $0) }
        let name = id.flatMap { id in Catalog.bundled.targets.first { $0.id == id }?.name }
            ?? application.localizedDisplayName ?? "This app"
        return look(name: name, canPray: true)
    }

    override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        configuration(shielding: application)
    }

    override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        let target = webDomain.domain.flatMap { AppChoices.target(forDomain: $0) }
        let grantable = target.map { CatalogIndex(.bundled).isGrantable($0.id) } ?? false
        return look(name: target?.name ?? webDomain.domain ?? "This site", canPray: grantable)
    }

    override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
        configuration(shielding: webDomain)
    }

    private func look(name: String, canPray: Bool) -> ShieldConfiguration {
        ShieldConfiguration(
            backgroundBlurStyle: .light,
            backgroundColor: paper,
            icon: UIImage(named: "ShieldMark"),
            title: .init(text: "\(name)\nis held below.", color: ink),
            subtitle: .init(text: canPray ? "Say the prayer, and it may rise for a while." : "It is always blocked.", color: faded),
            primaryButtonLabel: .init(text: canPray ? "Pray to unlock" : "Leave it", color: bone),
            primaryButtonBackgroundColor: canPray ? ink : faded,
            secondaryButtonLabel: canPray ? .init(text: "Leave it", color: red) : nil
        )
    }
}
