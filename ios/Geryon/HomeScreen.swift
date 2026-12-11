import GeryonCore
import SwiftUI

/// geryon's one page. The iPhone keeps its own home screen and its own apps; geryon is only
/// where the tags are read and what they lead to. So: the hour, the cross on the stone, what a
/// prayer has let up just now (each ringed by its time), the three places, and the tag button,
/// since an iPhone reads a tag only when asked. The wards are behind the shield.
struct HomeScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        let risen = model.risen
        HomeFrame {
            HomeTop(attention: model.wardsDown) { model.push(.wards) }
        } cross: {
            Cross(disc: HomeRooms.disc)
        } middle: {
            Group {
                if risen.isEmpty {
                    Text(heldLine)
                        .font(DayType.light(19))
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
            .padding(.horizontal, 24)
        } foot: {
            if model.nfcAvailable {
                DayButton(title: "Read a tag", glyph: Glyphs.tag, prominent: true) { model.readTag() }
                    .padding(.horizontal, 28)
            } else {
                Text("This phone can't read tags.")
                    .font(DayType.small)
                    .foregroundStyle(Daybreak.muted)
            }
        }
        // What the last tag did, for a moment, over the bottom of the cross's room: the cross
        // doesn't move for it.
        .overlay(alignment: .bottom) {
            if let notice = model.notice?.text {
                Text(notice)
                    .font(DayType.sans(14))
                    .foregroundStyle(Daybreak.ink)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 18).padding(.vertical, 10)
                    .background(Color(hex: 0xF8F5EF), in: Capsule())
                    .overlay(Capsule().strokeBorder(Daybreak.hairline, lineWidth: 1))
                    .padding(.horizontal, 24)
                    .padding(.bottom, HomeRooms.belowCross + 8)
                    .transition(.opacity)
            }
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

/// The heights of home's rooms, top to bottom. The cross has whatever is left between them.
enum HomeRooms {
    /// How wide the cross is drawn at most; less if its room is short.
    static let disc: CGFloat = 240
    static let top: CGFloat = 104
    static let middle: CGFloat = 124
    static let places: CGFloat = 112
    static let foot: CGFloat = 56
    static let footAbove: CGFloat = 12
    static let footBelow: CGFloat = 20
    /// From the bottom of the cross's room to the bottom of the page.
    static var belowCross: CGFloat { middle + places + footAbove + foot + footBelow }
}

/// Home's frame: the hour at the top, the cross in all the room that is left, then what is up,
/// the three places and the tag button, each in a room of its own height. The restore clears
/// into the same frame, so the cross comes to rest where it stands on home.
struct HomeFrame<Top: View, CrossView: View, Middle: View, Places: View, Foot: View>: View {
    var top: Top
    var cross: CrossView
    var middle: Middle
    var places: Places
    var foot: Foot

    init(
        @ViewBuilder top: () -> Top,
        @ViewBuilder cross: () -> CrossView,
        @ViewBuilder middle: () -> Middle,
        @ViewBuilder places: () -> Places,
        @ViewBuilder foot: () -> Foot
    ) {
        self.top = top()
        self.cross = cross()
        self.middle = middle()
        self.places = places()
        self.foot = foot()
    }

    var body: some View {
        VStack(spacing: 0) {
            top.frame(maxWidth: .infinity).frame(height: HomeRooms.top, alignment: .top)
            cross.frame(maxWidth: .infinity, maxHeight: .infinity)
            middle.frame(maxWidth: .infinity).frame(height: HomeRooms.middle)
            places.frame(maxWidth: .infinity).frame(height: HomeRooms.places)
            foot.frame(maxWidth: .infinity).frame(height: HomeRooms.foot)
                .padding(.top, HomeRooms.footAbove)
                .padding(.bottom, HomeRooms.footBelow)
        }
    }
}

extension HomeFrame where Places == PlacesRow {
    /// Home's own, with the three places.
    init(
        @ViewBuilder top: () -> Top,
        @ViewBuilder cross: () -> CrossView,
        @ViewBuilder middle: () -> Middle,
        @ViewBuilder foot: () -> Foot
    ) {
        self.init(top: top, cross: cross, middle: middle, places: { PlacesRow() }, foot: foot)
    }
}

/// The top of home: the hour and the day, with the wards' shield beside them.
struct HomeTop: View {
    var attention = false
    var onWards: () -> Void

    var body: some View {
        ZStack(alignment: .topTrailing) {
            TimelineView(.everyMinute) { timeline in
                VStack(spacing: 2) {
                    Text(Self.hour.string(from: timeline.date))
                        .font(DayType.hour)
                        .foregroundStyle(Daybreak.ink)
                        .monospacedDigit()
                    Text(Self.day.string(from: timeline.date))
                        .font(DayType.sans(14))
                        .foregroundStyle(Daybreak.muted)
                }
                .frame(maxWidth: .infinity)
                .padding(.top, 18)
            }
            RoundButton(glyph: Glyphs.wards, label: attention ? "Wards, needs attention" : "Wards",
                        tint: Daybreak.muted.opacity(0.75), action: onWards)
                .overlay(alignment: .topTrailing) {
                    if attention { Circle().fill(Daybreak.alarm).frame(width: 8, height: 8).padding(12).allowsHitTesting(false) }
                }
                .padding(.trailing, 4)
        }
    }

    /// The hour with no AM or PM, in 12 or 24 hours as the phone keeps them.
    private static let hour: DateFormatter = {
        let f = DateFormatter()
        let twelve = DateFormatter.dateFormat(fromTemplate: "j", options: 0, locale: .current)?.contains("a") ?? false
        f.dateFormat = twelve ? "h:mm" : "H:mm"
        return f
    }()

    private static let day: DateFormatter = {
        let f = DateFormatter()
        f.setLocalizedDateFormatFromTemplate("EEEEdMMMM")
        return f
    }()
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
                Circle().fill(Daybreak.well).padding(2)
                Circle().trim(from: 0, to: tile.left(now))
                    .stroke(Daybreak.gold, style: StrokeStyle(lineWidth: 2, lineCap: .round))
                    .rotationEffect(.degrees(-90))
                    .padding(1)
                HeldIcon(thing: tile.thing, size: 40)
            }
            .frame(width: 64, height: 64)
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
