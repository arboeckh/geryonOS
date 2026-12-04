import GeryonCore
import SwiftUI
import UIKit

enum HomeMetrics {
    /// The room at the top of the pages below the light, where the cross stays.
    static let layerHeader: CGFloat = 196
}

/// The home page, read from top to bottom, as on Android (ui/HomeScreen.kt). At the top, the cross
/// in its light, the hour and the three that belong there. A swipe up brings the first tier: what
/// a phone is for. Another brings the threshold, where the Jesus Prayer opens the second: mail,
/// the store and whatever else is reached for out of boredom. The cross stays over all of it,
/// and the page grows dimmer the further down. What is held is not here at all, except while a
/// prayer has it up.
///
/// iOS keeps its own home screen, so this is geryon's first page rather than the phone's, and
/// its tiers hold the apps iOS lets it open by address.
struct HomeScreen: View {
    @Bindable var model: AppModel

    /// Where the pages are, in pages from the light: 0, 1, 2 and everything between while moving.
    @State private var at: Double
    @State private var dragFrom: Double?
    @State private var query = ""
    @FocusState private var focused: Bool
    @State private var opened: Double
    @State private var doors: [HomeDoor] = []
    @State private var first: Set<String> = []

    init(model: AppModel) {
        self.model = model
        _at = State(initialValue: Double(model.layer))
        _opened = State(initialValue: model.secondOpen ? 1 : 0)
    }

    private var searching: Bool { model.secondOpen && model.layer == HomeLayer.secondTier && (focused || !query.isEmpty) }

    var body: some View {
        GeometryReader { geo in
            let h = geo.size.height + geo.safeAreaInsets.top + geo.safeAreaInsets.bottom
            let insets = geo.safeAreaInsets
            ZStack(alignment: .top) {
                // One sky and one cross behind every page: they change as the page is drawn down.
                HomeBackdrop(at: at, opened: opened, crossSeen: searching ? 0 : 1, top: insets.top, foot: insets.bottom)
                    .animation(.easeInOut(duration: 0.2), value: searching)

                ForEach(0..<HomeLayer.count, id: \.self) { page in
                    let away = abs(Double(page) - at)
                    pageView(page)
                        .padding(.top, insets.top)
                        .padding(.bottom, insets.bottom)
                        .frame(width: geo.size.width, height: h)
                        // A page fades as it leaves, so that it doesn't drag its apps across the cross.
                        .opacity(min(max(1 - away * 1.5, 0), 1))
                        .offset(y: (Double(page) - at) * h)
                        .allowsHitTesting(away < 0.5)
                }
            }
            .frame(width: geo.size.width, height: h)
            .contentShape(Rectangle())
            .simultaneousGesture(drag(height: h))
            .ignoresSafeArea()
        }
        .ignoresSafeArea(.keyboard)
        .onAppear(perform: loadDoors)
        .onChange(of: model.resumeCount) { loadDoors() }
        .onChange(of: model.secondOpen) { _, open in
            withAnimation(.easeInOut(duration: 0.9)) { opened = open ? 1 : 0 }
        }
    }

    private func loadDoors() {
        doors = HomeDoor.present()
        first = HomePrefs.resolve(doors)
    }

    // MARK: Moving between the layers

    private func drag(height: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 14)
            .onChanged { value in
                // Only up and down move the pages.
                guard dragFrom != nil || abs(value.translation.height) > abs(value.translation.width) else { return }
                if dragFrom == nil {
                    dragFrom = at
                    focused = false
                }
                var next = dragFrom! - value.translation.height / height
                // Past the ends it gives, but not much.
                if next < 0 { next /= 4 }
                let last = Double(HomeLayer.count - 1)
                if next > last { next = last + (next - last) / 4 }
                at = next
            }
            .onEnded { value in
                guard let from = dragFrom else { return }
                dragFrom = nil
                // A finger going up is a negative velocity, and goes further down the layers.
                let to = pageAfter(at, velocity: -value.velocity.height, flick: 400)
                go(to: min(max(to, Int(from.rounded(.down)) - 1), Int(from.rounded(.up)) + 1))
            }
    }

    private func go(to page: Int) {
        let page = min(max(page, 0), HomeLayer.count - 1)
        if page != model.layer { Haptics.tick() }
        withAnimation(.spring(response: 0.42, dampingFraction: 0.92)) {
            at = Double(page)
        } completion: {
            model.restAt(page)
        }
        if page != HomeLayer.secondTier { focused = false }
    }

    // MARK: The pages

    @ViewBuilder
    private func pageView(_ page: Int) -> some View {
        switch page {
        case HomeLayer.light:
            LightPage(model: model, onDown: { go(to: HomeLayer.firstTier) })
        case HomeLayer.firstTier:
            FirstPage(
                doors: doors.filter { first.contains($0.id) },
                risen: model.risen,
                now: model.now,
                onOpen: open,
                onMove: { move($0, up: false) },
                onOpenRisen: { model.openTarget($0) },
                onDown: { go(to: HomeLayer.secondTier) }
            )
        default:
            ZStack {
                if model.secondOpen {
                    SecondPage(
                        doors: doors.filter { !first.contains($0.id) },
                        query: $query,
                        focused: $focused,
                        searching: searching,
                        onOpen: open,
                        onMove: { move($0, up: true) }
                    )
                    .transition(.opacity.animation(.easeInOut(duration: 0.7)))
                } else {
                    ZStack(alignment: .topLeading) {
                        PrayerGate(active: !model.secondOpen && model.layer == HomeLayer.secondTier) { model.openSecondTier() }
                        RoundButton(glyph: Glyphs.close, label: "Back up", tint: Daybreak.duskInk) { go(to: HomeLayer.firstTier) }
                            .padding(4)
                    }
                    .transition(.opacity.animation(.easeInOut(duration: 0.7)))
                }
            }
        }
    }

    private func open(_ door: HomeDoor) {
        UIApplication.shared.open(door.url) { opened in
            if !opened { model.report("iOS wouldn't open \(door.name).") }
        }
    }

    private func move(_ door: HomeDoor, up: Bool) {
        var ids = HomePrefs.firstTier ?? Array(first)
        if up { if !ids.contains(door.id) { ids.append(door.id) } } else { ids.removeAll { $0 == door.id } }
        HomePrefs.firstTier = ids
        withAnimation { first = Set(ids) }
    }
}

// MARK: - The sky and the cross

private struct Sky {
    var top, middle, foot: RGBA
    static let morning = Sky(top: RGBA(0xFDFBF6), middle: RGBA(0xFAF5E8), foot: RGBA(0xF8F0DE))
    static let day = Sky(top: RGBA(0xFBF6EA), middle: RGBA(0xFBF6EA), foot: RGBA(0xF7EFDC))
    static let threshold = Sky(top: RGBA(0xBDA578), middle: RGBA(0x937B52), foot: RGBA(0x6E5B3D))
    static let evening = Sky(top: RGBA(0xD2BF99), middle: RGBA(0xBCA57B), foot: RGBA(0xAA936A))

    static func between(_ a: Sky, _ b: Sky, _ f: Double) -> Sky {
        Sky(top: a.top.mix(b.top, f), middle: a.middle.mix(b.middle, f), foot: a.foot.mix(b.foot, f))
    }
}

/// Where the cross stands: its middle, below the status bar, and the width of its circle.
private struct Stand {
    var y, disc: CGFloat
    var light: Light
    static func between(_ a: Stand, _ b: Stand, _ f: Double) -> Stand {
        Stand(y: mix(a.y, b.y, f), disc: mix(a.disc, b.disc, f), light: .between(a.light, b.light, f))
    }
}

/// The page itself and the cross on it, wherever between the layers the pages have got to.
/// Animatable, so the sky and the cross follow the pages as they spring to rest.
private struct HomeBackdrop: View, Animatable {
    var at: Double
    var opened: Double
    var crossSeen: Double
    var top: CGFloat
    var foot: CGFloat

    var animatableData: AnimatablePair<Double, AnimatablePair<Double, Double>> {
        get { AnimatablePair(at, AnimatablePair(opened, crossSeen)) }
        set {
            at = newValue.first
            opened = newValue.second.first
            crossSeen = newValue.second.second
        }
    }

    @State private var start = Date()

    var body: some View {
        let place = min(max(at, 0), 2)
        TimelineView(.animation) { timeline in
            Canvas { context, size in
                let sky = place <= 1 ? Sky.between(.morning, .day, place)
                    : Sky.between(.day, .between(.threshold, .evening, opened), place - 1)
                context.fill(Path(CGRect(origin: .zero, size: size)), with: .linearGradient(
                    Gradient(stops: [.init(color: sky.top.color, location: 0), .init(color: sky.middle.color, location: 0.5), .init(color: sky.foot.color, location: 1)]),
                    startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height)
                ))

                guard crossSeen > 0 else { return }
                let room = size.height - top - foot
                // At home it has the room between the hour and the three apps.
                let free = room - 112 - 184
                let home = Stand(y: 112 + free * 0.46, disc: min(184, free * 0.5, size.width * 0.47), light: .day)
                let first = Stand(y: 100, disc: 100, light: .day)
                let gate = Stand(y: 108, disc: 104, light: .dusk)
                let second = Stand(y: 100, disc: 90, light: .dusk)
                let stand = place <= 1 ? Stand.between(home, first, place) : .between(first, .between(gate, second, opened), place - 1)
                var c = context
                c.opacity = crossSeen
                drawSunCross(c, at: CGPoint(x: size.width / 2, y: top + stand.y), disc: stand.disc, light: stand.light,
                             t: elapsedMs(since: start, at: timeline.date))
            }
        }
        .accessibilityLabel("Cross")
    }
}

// MARK: - The light

private struct LightPage: View {
    @Bindable var model: AppModel
    var onDown: () -> Void

    var body: some View {
        let date = Date(timeIntervalSince1970: Double(model.now) / 1000)
        ZStack(alignment: .top) {
            VStack(spacing: 0) {
                Spacer().frame(height: 18)
                Text(hourFormat.string(from: date))
                    .font(.system(size: 52, weight: .light))
                    .foregroundStyle(Color(hex: 0x3A2C12))
                Text(dayFormat.string(from: date)).font(DayType.body).foregroundStyle(Daybreak.muted)
                Spacer()
                if let notice = model.notice?.text {
                    Text(notice)
                        .font(DayType.body)
                        .foregroundStyle(Daybreak.ink)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 18).padding(.vertical, 10)
                        .background(.white, in: Capsule())
                        .padding(.horizontal, 24).padding(.vertical, 10)
                        .transition(.opacity)
                }
                HStack {
                    // Places kept for what is to come.
                    Sacred(glyph: Glyphs.candle, name: "Daily Prayer")
                    Spacer(minLength: 0)
                    Sacred(glyph: Glyphs.father, name: "Church Fathers")
                    Spacer(minLength: 0)
                    Sacred(glyph: Glyphs.bible, name: "Bible")
                }
                .padding(.horizontal, 18)
                Spacer().frame(height: 12)
                RoundButton(glyph: Glyphs.down, label: "Go down", tint: Color(hex: 0x8C7548), action: onDown)
                Spacer().frame(height: 6)
            }
            .animation(.easeInOut(duration: 0.4), value: model.notice?.text)

            HStack {
                // The iPhone reads a tag only when asked.
                if model.nfcAvailable {
                    RoundButton(glyph: Glyphs.tag, label: "Read a tag", tint: Daybreak.muted.opacity(0.75)) { model.readTag() }
                }
                Spacer()
                let attention = model.wardsDown
                RoundButton(glyph: Glyphs.wards, label: attention ? "Wards and tags, needs attention" : "Wards and tags",
                            tint: Daybreak.muted.opacity(0.75)) { model.push(.wards) }
                    .overlay(alignment: .topTrailing) {
                        if attention { Circle().fill(Daybreak.alarm).frame(width: 8, height: 8).padding(12).allowsHitTesting(false) }
                    }
            }
            .padding(4)
        }
    }

    private var hourFormat: DateFormatter {
        let f = DateFormatter()
        let twentyFour = !(DateFormatter.dateFormat(fromTemplate: "j", options: 0, locale: .current) ?? "").contains("a")
        f.dateFormat = twentyFour ? "H:mm" : "h:mm"
        return f
    }

    private var dayFormat: DateFormatter {
        let f = DateFormatter()
        f.dateFormat = "EEEE, d MMMM"
        return f
    }
}

private struct Sacred: View {
    var glyph: Glyph
    var name: String

    var body: some View {
        Button { Haptics.tick() } label: {
            VStack(spacing: 0) {
                RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .fill(LinearGradient(colors: [.white, Color(hex: 0xFBF0D4)], startPoint: .top, endPoint: .bottom))
                    .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(Daybreak.gold.opacity(0.3), lineWidth: 1))
                    .overlay(GlyphView(glyph: glyph, size: 38, color: Color(hex: 0x6E4B0C)))
                    .frame(width: 76, height: 76)
                    .shadow(color: Color(hex: 0x825A0F, alpha: 0.25), radius: 6, y: 2)
                TileLabel(name: name, color: Daybreak.ink)
            }
            .frame(width: 108)
        }
        .buttonStyle(PressStyle(scale: 0.9))
        .accessibilityHint("Not yet")
    }
}

private struct TileLabel: View {
    var name: String
    var color: Color
    var body: some View {
        Text(name)
            .font(.system(size: 13.5))
            .foregroundStyle(color)
            .lineLimit(1)
            .truncationMode(.tail)
            .padding(.top, 8)
            .padding(.horizontal, 2)
    }
}

// MARK: - The tiers

/// What an app's tile is made of on one of the two tiers.
private struct Face {
    var fill, edge, symbol, label: Color
    var lift: CGFloat
    static let day = Face(fill: .white, edge: Color(hex: 0x967028, alpha: 0.17), symbol: Daybreak.bronze, label: Daybreak.ink, lift: 3)
    static let evening = Face(fill: Color(hex: 0xFFF9EB, alpha: 0.42), edge: Color(hex: 0xFFFAEB, alpha: 0.45), symbol: Daybreak.duskBronze, label: Daybreak.duskInk, lift: 0)
}

/// One app: its symbol on a tile, its name under it. Held down, it can be moved a tier.
private struct DoorTile: View {
    var door: HomeDoor
    var face: Face
    var move: String
    var onOpen: () -> Void
    var onMove: () -> Void

    var body: some View {
        Button(action: onOpen) {
            VStack(spacing: 0) {
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .fill(face.fill)
                    .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).strokeBorder(face.edge, lineWidth: 1))
                    .overlay(GlyphView(glyph: door.glyph, size: 31, color: face.symbol))
                    .frame(width: 68, height: 68)
                    .shadow(color: Color(hex: 0x785510, alpha: face.lift > 0 ? 0.2 : 0), radius: face.lift, y: face.lift / 2)
                TileLabel(name: door.name, color: face.label)
            }
            .frame(maxWidth: .infinity)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressStyle(scale: 0.9))
        .contextMenu {
            Button(move, action: onMove)
        }
        .accessibilityLabel(door.name)
    }
}

private let grid = [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())]

/// The first tier, simply there. What a prayer has let up out of the pit stands here for its time.
private struct FirstPage: View {
    var doors: [HomeDoor]
    var risen: [LockTile]
    var now: Millis
    var onOpen: (HomeDoor) -> Void
    var onMove: (HomeDoor) -> Void
    var onOpenRisen: (Target) -> Void
    var onDown: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            Spacer().frame(height: HomeMetrics.layerHeader)
            LazyVGrid(columns: grid, spacing: 14) {
                ForEach(doors) { door in
                    DoorTile(door: door, face: .day, move: "Move further down", onOpen: { onOpen(door) }, onMove: { onMove(door) })
                }
                ForEach(risen) { tile in
                    RisenTile(tile: tile, now: now) { onOpenRisen(tile.target) }
                }
            }
            .padding(.horizontal, 18)
            .padding(.top, 8)
            Spacer(minLength: 0)
            RoundButton(glyph: Glyphs.down, label: "Go further down", tint: Color(hex: 0x8C7548), action: onDown)
            Spacer().frame(height: 6)
        }
    }
}

/// A held app that is up: its tile, ringed by the time it has left.
private struct RisenTile: View {
    var tile: LockTile
    var now: Millis
    var onOpen: () -> Void

    var body: some View {
        let until = tile.decision.until ?? now
        let total = max(until - (tile.grantStarted ?? now), 1)
        let left = min(max(Double(until - now) / Double(total), 0), 1)
        Button(action: onOpen) {
            VStack(spacing: 0) {
                ZStack {
                    Circle().fill(.white).padding(2.5)
                    Circle().trim(from: 0, to: left)
                        .stroke(Daybreak.gold, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                        .padding(1.25)
                    TargetIcon(target: tile.target, size: 40)
                }
                .frame(width: 68, height: 68)
                TileLabel(name: formatRemaining(until - now), color: Daybreak.bronze)
            }
            .frame(maxWidth: .infinity)
        }
        .buttonStyle(PressStyle(scale: 0.9))
        .accessibilityLabel("Open \(tile.target.name), \(formatRemaining(until - now)) left")
    }
}

/// The second tier, once prayed for: everything else, with a line to find it by.
private struct SecondPage: View {
    var doors: [HomeDoor]
    @Binding var query: String
    var focused: FocusState<Bool>.Binding
    var searching: Bool
    var onOpen: (HomeDoor) -> Void
    var onMove: (HomeDoor) -> Void

    var body: some View {
        let shown = searchByName(doors, query) { $0.name }
        VStack(spacing: 0) {
            Spacer().frame(height: searching ? 12 : HomeMetrics.layerHeader)
            HStack(spacing: 12) {
                GlyphView(glyph: Glyphs.search, size: 22, color: Daybreak.duskBronze)
                TextField("", text: $query, prompt: Text("Search").foregroundStyle(Daybreak.duskInk.opacity(0.5)))
                    .font(.system(size: 17))
                    .foregroundStyle(Daybreak.duskInk)
                    .tint(Daybreak.duskInk)
                    .textInputAutocapitalization(.words)
                    .autocorrectionDisabled()
                    .submitLabel(.go)
                    .focused(focused)
                    .onSubmit { shown.first.map(onOpen) }
                    .accessibilityLabel("Search apps by name")
                if !query.isEmpty {
                    Button { query = "" } label: { GlyphView(glyph: Glyphs.close, size: 18, color: Daybreak.duskBronze) }
                        .accessibilityLabel("Clear")
                }
            }
            .padding(.horizontal, 16)
            .frame(minHeight: 48)
            .background(Face.evening.fill, in: Capsule())
            .overlay(Capsule().strokeBorder(Face.evening.edge, lineWidth: 1))
            .frame(maxWidth: 320)
            .padding(.horizontal, 36)

            LazyVGrid(columns: grid, spacing: 18) {
                ForEach(shown) { door in
                    DoorTile(door: door, face: .evening, move: "Move up", onOpen: { onOpen(door) }, onMove: { onMove(door) })
                }
            }
            .padding(.horizontal, 18)
            .padding(.top, 16)
            Spacer(minLength: 0)
        }
        .animation(.easeInOut(duration: 0.25), value: searching)
    }
}
