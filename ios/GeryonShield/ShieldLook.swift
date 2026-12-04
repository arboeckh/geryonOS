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
        look(name: application.localizedDisplayName ?? "This app")
    }

    override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        look(name: application.localizedDisplayName ?? category.localizedDisplayName ?? "This app")
    }

    override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        look(name: webDomain.domain ?? "This site")
    }

    override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
        configuration(shielding: webDomain)
    }

    private func look(name: String) -> ShieldConfiguration {
        ShieldConfiguration(
            backgroundBlurStyle: .extraLight,
            backgroundColor: page,
            icon: UIImage(named: "ShieldMark"),
            title: .init(text: name, color: ink),
            subtitle: .init(text: "is held below. Only its tag and the prayer let it up.", color: muted),
            primaryButtonLabel: .init(text: "Leave it", color: ink),
            primaryButtonBackgroundColor: .white,
            secondaryButtonLabel: nil
        )
    }
}
