import GeryonCore
import SwiftUI

/// geryon's one page. The iPhone keeps its own home screen and its own apps; geryon is only
/// where the tags are read and what they lead to. So: the cross in its light, what a prayer has
/// let up just now (each ringed by its time), and the tag button, since an iPhone reads a tag
/// only when asked. The wards are behind the shield.
struct HomeScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        let risen = model.risen
        VStack(spacing: 0) {
            HStack {
                Spacer()
                let attention = model.wardsDown
                RoundButton(glyph: Glyphs.wards, label: attention ? "Wards, needs attention" : "Wards",
                            tint: Daybreak.muted.opacity(0.8)) { model.push(.wards) }
                    .overlay(alignment: .topTrailing) {
                        if attention { Circle().fill(Daybreak.alarm).frame(width: 8, height: 8).padding(12).allowsHitTesting(false) }
                    }
            }
            .padding(.horizontal, 4)

            Spacer(minLength: 8)
            Glory(disc: risen.isEmpty ? 170 : 140, height: risen.isEmpty ? 300 : 240)
                .animation(.easeInOut(duration: 0.6), value: risen.isEmpty)
            Spacer(minLength: 8)

            Group {
                if risen.isEmpty {
                    Text(heldLine)
                        .font(DayType.serif(19))
                        .foregroundStyle(Daybreak.muted)
                        .multilineTextAlignment(.center)
                } else {
                    VStack(spacing: 14) {
                        Text("Let up for a while").font(DayType.small).foregroundStyle(Daybreak.muted)
                        HStack(spacing: 18) {
                            ForEach(risen) { tile in
                                RisenTile(tile: tile, now: model.now) { model.endGrant(tile.id) }
                            }
                        }
                    }
                }
            }
            .frame(minHeight: 120)
            .padding(.horizontal, 24)

            Spacer(minLength: 8)

            if let notice = model.notice?.text {
                Text(notice)
                    .font(DayType.body)
                    .foregroundStyle(Daybreak.ink)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 18).padding(.vertical, 10)
                    .background(.white, in: Capsule())
                    .padding(.horizontal, 24).padding(.bottom, 14)
                    .transition(.opacity)
            }

            if model.nfcAvailable {
                DayButton(title: "Read a tag", glyph: Glyphs.tag, prominent: true) { model.readTag() }
                    .padding(.horizontal, 28)
            } else {
                Text("This phone can't read tags.")
                    .font(DayType.small)
                    .foregroundStyle(Daybreak.muted)
                    .frame(minHeight: 56)
            }
            Spacer().frame(height: 20)
        }
        .animation(.easeInOut(duration: 0.4), value: model.notice?.text)
        .animation(.easeInOut(duration: 0.5), value: risen.map(\.id))
        .background(Daybreak.morning.ignoresSafeArea())
    }

    private var heldLine: String {
        switch model.held.things.count {
        case 0: "Nothing is held below yet."
        case 1: "One app is held below."
        case let n: "\(n) apps are held below."
        }
    }
}

/// Something a prayer has let up: its icon in a ring that runs down with its time, and the time
/// left under it. Held down, it can be cast down again at once.
private struct RisenTile: View {
    var tile: HeldTile
    var now: Millis
    var onCastDown: () -> Void

    var body: some View {
        let left = formatRemaining((tile.until ?? now) - now)
        VStack(spacing: 8) {
            ZStack {
                Circle().fill(.white)
                Circle().strokeBorder(Daybreak.gold.opacity(0.2), lineWidth: 2.5)
                Circle().trim(from: 0, to: tile.left(now))
                    .stroke(Daybreak.gold, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .padding(1.25)
                HeldIcon(thing: tile.thing, size: 40)
            }
            .frame(width: 68, height: 68)
            .shadow(color: Color(hex: 0x785510, alpha: 0.18), radius: 4, y: 2)
            Text(left).font(DayType.small.monospacedDigit()).foregroundStyle(Daybreak.bronze)
        }
        .contextMenu {
            Button("Cast it down now", role: .destructive, action: onCastDown)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(spokenName(tile.thing) ?? "An app") is up, \(left) left")
        .accessibilityAction(named: "Cast it down now", onCastDown)
    }
}
