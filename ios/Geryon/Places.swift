import SwiftUI

/// One of the three places at home. On Android each opens the first of its Catholic apps on the
/// phone, else its site (ui/Places.kt). An iPhone app can't see which other apps are installed
/// unless it names their URL schemes ahead of time, so here each opens its site, in Safari.
struct Place: Identifiable {
    var name: String
    var glyph: Glyph
    var site: URL
    var id: String { name }
}

enum Places {
    static let dailyPrayer = Place(name: "Daily Prayer", glyph: Glyphs.candle, site: URL(string: "https://universalis.com/")!)
    static let churchFathers = Place(name: "Church Fathers", glyph: Glyphs.father, site: URL(string: "https://www.newadvent.org/fathers/")!)
    static let bible = Place(name: "Bible", glyph: Glyphs.bible, site: URL(string: "https://bible.usccb.org/")!)

    static let all = [dailyPrayer, churchFathers, bible]
}

/// The three places in a row: each its symbol in a hairline circle, its name under it.
struct PlacesRow: View {
    @Environment(\.openURL) private var openURL

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Places.all) { place in
                Button {
                    Haptics.tick()
                    openURL(place.site)
                } label: {
                    VStack(spacing: 8) {
                        RingedGlyph(glyph: place.glyph)
                        Text(place.name)
                            .font(DayType.sans(13.5))
                            .foregroundStyle(Daybreak.quiet)
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                    }
                    .frame(maxWidth: .infinity)
                    .contentShape(Rectangle())
                }
                .buttonStyle(PressStyle(scale: 0.9))
                .accessibilityLabel(place.name)
                .accessibilityHint("Opens \(place.site.host() ?? "its website")")
            }
        }
        .padding(.horizontal, 18)
    }
}
