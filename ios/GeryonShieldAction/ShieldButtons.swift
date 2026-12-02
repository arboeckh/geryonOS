import GeryonCore
import ManagedSettings
import UserNotifications

/// The shield's buttons. An extension can't open geryon itself, so "Pray to unlock" leaves a
/// notification that opens the prayer for that app when tapped.
final class ShieldButtons: ShieldActionDelegate {
    override func handle(action: ShieldAction, for application: ApplicationToken, completionHandler: @escaping (ShieldActionResponse) -> Void) {
        guard action == .primaryButtonPressed, let id = AppChoices.target(for: application) else { return completionHandler(.close) }
        summon(id, then: completionHandler)
    }

    override func handle(action: ShieldAction, for webDomain: WebDomainToken, completionHandler: @escaping (ShieldActionResponse) -> Void) {
        completionHandler(.close)
    }

    override func handle(action: ShieldAction, for category: ActivityCategoryToken, completionHandler: @escaping (ShieldActionResponse) -> Void) {
        completionHandler(.close)
    }

    private func summon(_ targetId: String, then done: @escaping (ShieldActionResponse) -> Void) {
        guard let target = Catalog.bundled.targets.first(where: { $0.id == targetId }), CatalogIndex(.bundled).isGrantable(targetId) else {
            return done(.close)
        }
        let content = UNMutableNotificationContent()
        content.title = "Pray to unlock \(target.name)"
        content.body = "Tap, and say the prayer."
        content.userInfo = ["url": "geryon://pray/\(targetId)"]
        let request = UNNotificationRequest(identifier: "pray", content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request) { _ in done(.close) }
    }
}
