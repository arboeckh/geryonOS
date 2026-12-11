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
            // Leaving geryon closes the way down.
            case .background: AppModel.shared.onLeftForeground()
            default: break
            }
        }
    }
}

/// The whole app: setup, then the home page in the light, the way down a tag opens and the
/// prayer said there, the wards, and the casting down a restore tag plays over them all.
struct GeryonRoot: View {
    @Bindable var model: AppModel

    var body: some View {
        ZStack {
            Daybreak.page.ignoresSafeArea()
            screen(model.top)
                .id(key(model.top))
                .transition(.opacity)

            if model.restored {
                RestoredScreen(tiles: model.tiles, wereUp: model.castUp) {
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
        case .held: "held"
        case .writeTag: "write"
        case .setKey, .releaseKey, .openWithKey: "key"
        }
    }

    @ViewBuilder
    private func screen(_ s: Screen) -> some View {
        switch s {
        case .home:
            if model.setUp { HomeScreen(model: model) } else { SetupScreen(model: model) }
        case .descent:
            descent
        case let .pray(id, minutes):
            if let tile = model.tiles.first(where: { $0.id == id }) {
                PrayerScreen(
                    thing: tile.thing,
                    minutes: minutes,
                    onPrayed: { model.grant(id, minutes: minutes) },
                    onClose: { model.back() }
                )
                .id(s)
            } else {
                Color.clear.onAppear { model.back() }
            }
        case .wards:
            WardsScreen(model: model)
        case .held:
            HeldScreen(model: model)
        case let .writeTag(id):
            WriteTagScreen(
                tagName: Defaults.tagNames[id] ?? "tag",
                nfcAvailable: model.nfcAvailable,
                written: model.written,
                error: model.writeError,
                onRetry: { model.retryWriting() },
                onBack: { model.back() }
            )
        case .setKey, .releaseKey, .openWithKey:
            HardwareKeyScreen(
                purpose: s == .releaseKey ? .release : s == .openWithKey ? .open : .set,
                confirming: s == .setKey && model.madeKey != nil,
                pin: $model.keyPin,
                nfcAvailable: model.keyReadingAvailable,
                done: model.keyDone,
                error: model.keyError,
                onHold: { model.holdKey() },
                onBack: { model.back() }
            )
            .onDisappear { model.leftKeyScreen() }
        }
    }

    private var descent: some View {
        // The tag says for how long to begin with.
        let tagged = model.tagMinutes
        let chosen = tagged ?? model.minutes
        return DescentScreen(
            tiles: model.tiles,
            turn: $model.descentTurn,
            minutes: chosen,
            now: model.now,
            onMinutes: { m in
                if tagged != nil { model.tagMinutes = m } else { model.minutes = m }
            },
            onPray: { model.pray($0.id, minutes: chosen) },
            onCastDown: { model.endGrant($0.id) },
            onLeave: { model.back() }
        )
    }
}
