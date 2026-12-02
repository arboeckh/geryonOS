import GeryonCore
import SwiftUI
import UIKit
import UserNotifications

@main
struct GeryonApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            GeryonRoot(model: .shared)
                // The page is light whatever the system theme.
                .preferredColorScheme(.light)
                .onOpenURL { AppModel.shared.open($0) }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { AppModel.shared.onActive() }
        }
    }
}

/// Only here for the shield's "Pray to unlock" notification, which opens the prayer when tapped.
final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        guard let link = response.notification.request.content.userInfo["url"] as? String, let url = URL(string: link) else { return }
        await MainActor.run { AppModel.shared.open(url) }
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner]
    }
}

/// The whole app: the pit, the prayer said over it, the wards, and the scene a restore tag plays over them.
struct GeryonRoot: View {
    @Bindable var model: AppModel

    var body: some View {
        ZStack {
            Engraved.paper.ignoresSafeArea()
            screen(model.top)
                .id(key(model.top))
                .transition(.opacity)

            if model.restored {
                RestoredScreen(targets: model.policy.index.grantableTargets()) {
                    withAnimation(.easeOut(duration: 0.32)) { model.restored = false }
                }
                .ignoresSafeArea()
                .transition(.opacity)
            }
        }
        .animation(model.lastMoveCuts ? nil : .easeInOut(duration: 0.32), value: key(model.top))
    }

    /// Screens of the same kind are one screen to the transition.
    private func key(_ s: Screen) -> String {
        switch s {
        case .pit: "pit"
        case .pray: "pray"
        case .wards: "wards"
        case .apps: "apps"
        case .writeTag: "write"
        }
    }

    @ViewBuilder
    private func screen(_ s: Screen) -> some View {
        switch s {
        case .pit:
            pit
        case let .pray(targetId, minutes):
            if let target = model.policy.index.targets[targetId] {
                PrayerScreen(
                    target: target,
                    minutes: minutes,
                    onPrayed: { model.grant(target.id, minutes: minutes) },
                    onOpenTarget: {
                        model.back()
                        if let domain = target.domains.first, let url = URL(string: "https://\(domain)") {
                            // Opens the app itself when it is installed (universal links), else the site.
                            UIApplication.shared.open(url)
                        }
                    },
                    onClose: { model.back() }
                )
                .id(s)
            } else {
                Color.clear.onAppear { model.back() }
            }
        case .wards:
            WardsScreen(model: model)
        case .apps:
            AppsScreen(model: model)
        case let .writeTag(id):
            WriteTagScreen(
                tagName: Defaults.tagNames[id] ?? "tag",
                nfcAvailable: model.nfcAvailable,
                written: model.written,
                error: model.writeError,
                onRetry: { model.retryWriting() },
                onBack: { model.back() }
            )
        }
    }

    private var pit: some View {
        let policy = model.policy
        let state = model.state
        let tag = model.tagGrant
        let all = policy.index.grantableTargets()
        let offered = tag.map { Set($0.options.map(\.id)) }
        let tiles = all.filter { offered?.contains($0.id) ?? true }.map { target in
            LockTile(
                target: target,
                decision: policy.decide(target: target, now: model.now),
                grantStarted: state.grants.first { $0.targetId == target.id }?.startedAt
            )
        }
        let chosen = tag?.minutes ?? model.minutes
        return UnlockScreen(
            tiles: tiles,
            minutes: chosen,
            now: model.now,
            onMinutes: { m in
                if tag != nil { model.tagGrant?.minutes = m } else { model.minutes = m }
            },
            onPray: { model.pray($0.id, minutes: chosen) },
            onLockAgain: { model.endGrant($0.id) },
            onWards: { model.push(.wards) },
            onReadTag: model.nfcAvailable ? { model.readTag() } : nil,
            summons: model.summons,
            wardsDown: model.wardsDown,
            notice: model.notice?.text,
            // Only worth saying when the tag holds some of them back.
            tagName: tiles.count < all.count ? tag?.name : nil,
            onShowAll: { model.tagGrant = nil }
        )
    }
}
