import GeryonCore
import SwiftUI
import UIKit

@main
struct GeryonApp: App {
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            GeryonRoot(model: .shared)
                .onOpenURL { AppModel.shared.open($0) }
        }
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .active: AppModel.shared.onActive()
            // Leaving geryon closes the way down and the second tier.
            case .background: AppModel.shared.onLeftForeground()
            default: break
            }
        }
    }
}

/// The whole app: the home screen in the light with its tiers below, the way down a tag opens and
/// the prayer said there, the wards, and the scene a restore tag plays over them all.
struct GeryonRoot: View {
    @Bindable var model: AppModel

    var body: some View {
        ZStack {
            Daybreak.page.ignoresSafeArea()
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
        // The pages are light whatever the system theme; below, they are dark.
        .preferredColorScheme(model.top == .descent ? .dark : .light)
    }

    /// Screens of the same kind are one screen to the transition.
    private func key(_ s: Screen) -> String {
        switch s {
        case .home: "home"
        case .descent: "descent"
        case .pray: "pray"
        case .wards: "wards"
        case .apps: "apps"
        case .writeTag: "write"
        }
    }

    @ViewBuilder
    private func screen(_ s: Screen) -> some View {
        switch s {
        case .home:
            HomeScreen(model: model).id(model.homecomings)
        case .descent:
            descent
        case let .pray(targetId, minutes):
            if let target = model.policy.index.targets[targetId] {
                PrayerScreen(
                    target: target,
                    minutes: minutes,
                    onPrayed: { model.grant(target.id, minutes: minutes) },
                    onOpenTarget: {
                        model.back()
                        model.openTarget(target)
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

    private var descent: some View {
        let policy = model.policy
        let state = model.state
        // The tag says what it offers, and for how long to begin with.
        let tag = model.tagGrant
        let offered = tag.map { Set($0.options.map(\.id)) }
        let tiles = policy.index.grantableTargets().filter { offered?.contains($0.id) ?? true }.map { target in
            LockTile(
                target: target,
                decision: policy.decide(target: target, now: model.now),
                grantStarted: state.grants.first { $0.targetId == target.id }?.startedAt
            )
        }
        let chosen = tag?.minutes ?? model.minutes
        return DescentScreen(
            tiles: tiles,
            turn: $model.descentTurn,
            minutes: chosen,
            now: model.now,
            onMinutes: { m in
                if tag != nil { model.tagGrant?.minutes = m } else { model.minutes = m }
            },
            onPray: { model.pray($0.id, minutes: chosen) },
            onLockAgain: { model.endGrant($0.id) },
            onLeave: { model.back() }
        )
    }
}
