import GeryonCore
import ManagedSettings
import ManagedSettingsUI
import UIKit

/// What a blocked app looks like: the daybreak page, with the cross in its light, the app's
/// name, and one button that just leaves. There is no prayer from here; only the NFC tag unlocks.
final class ShieldLook: ShieldConfigurationDataSource {
    private let page = UIColor(red: 0xFB / 255, green: 0xF6 / 255, blue: 0xEA / 255, alpha: 1)
    private let ink = UIColor(red: 0x2A / 255, green: 0x1F / 255, blue: 0x0E / 255, alpha: 1)
    private let muted = UIColor(red: 0x6E / 255, green: 0x5F / 255, blue: 0x42 / 255, alpha: 1)

    override func configuration(shielding application: Application) -> ShieldConfiguration {
        let id = application.token.flatMap { AppChoices.target(for: $0) }
        let name = id.flatMap { id in Catalog.bundled.targets.first { $0.id == id }?.name }
            ?? application.localizedDisplayName ?? "This app"
        return look(name: name, always: false)
    }

    override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        configuration(shielding: application)
    }

    override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        let target = webDomain.domain.flatMap { AppChoices.target(forDomain: $0) }
        let grantable = target.map { CatalogIndex(.bundled).isGrantable($0.id) } ?? false
        return look(name: target?.name ?? webDomain.domain ?? "This site", always: !grantable)
    }

    override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
        configuration(shielding: webDomain)
    }

    private func look(name: String, always: Bool) -> ShieldConfiguration {
        ShieldConfiguration(
            backgroundBlurStyle: .extraLight,
            backgroundColor: page,
            icon: UIImage(named: "ShieldMark"),
            title: .init(text: name, color: ink),
            subtitle: .init(text: always ? "is always held." : "is held below.", color: muted),
            primaryButtonLabel: .init(text: "Leave it", color: ink),
            primaryButtonBackgroundColor: .white,
            secondaryButtonLabel: nil
        )
    }
}
