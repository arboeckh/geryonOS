import GeryonCore
import SwiftUI
import UIKit

/// An app the home screen can open. iOS never tells an app what else is installed, nor lets it
/// start one by name, so these are the apps that answer to a known address: the phone's own,
/// and the messengers, which are only shown when iOS says they are there.
struct HomeDoor: Identifiable {
    enum Kind { case basic, messenger, errand }

    let id: String
    let name: String
    let glyph: Glyph
    let url: URL
    let kind: Kind

    init(_ id: String, _ name: String, _ glyph: Glyph, _ url: String, _ kind: Kind) {
        self.id = id
        self.name = name
        self.glyph = glyph
        self.url = URL(string: url)!
        self.kind = kind
    }

    /// Every door there could be, in the order they stand. A messenger's scheme must also be
    /// listed under LSApplicationQueriesSchemes in project.yml, or iOS says it isn't there.
    static let all: [HomeDoor] = [
        HomeDoor("phone", "Phone", Glyphs.phone, "mobilephone://", .basic),
        HomeDoor("messages", "Messages", Glyphs.messages, "sms://", .basic),
        HomeDoor("calendar", "Calendar", Glyphs.calendar, "calshow://", .basic),
        HomeDoor("photos", "Photos", Glyphs.photos, "photos-redirect://", .basic),
        HomeDoor("maps", "Maps", Glyphs.maps, "maps://", .basic),
        HomeDoor("clock", "Clock", Glyphs.clock, "clock-alarm://", .basic),
        HomeDoor("whatsapp", "WhatsApp", Glyphs.messages, "whatsapp://", .messenger),
        HomeDoor("signal", "Signal", Glyphs.messages, "sgnl://", .messenger),
        HomeDoor("telegram", "Telegram", Glyphs.messages, "tg://", .messenger),
        HomeDoor("messenger", "Messenger", Glyphs.messages, "fb-messenger://", .messenger),
        HomeDoor("mail", "Mail", Glyphs.mail, "message://", .errand),
        HomeDoor("safari", "Safari", Glyphs.browser, "x-safari-https://duckduckgo.com", .errand),
        HomeDoor("appstore", "App Store", Glyphs.store, "itms-apps://", .errand),
        HomeDoor("notes", "Notes", Glyphs.notes, "mobilenotes://", .errand),
        HomeDoor("music", "Music", Glyphs.music, "music://", .errand),
        HomeDoor("files", "Files", Glyphs.files, "shareddocuments://", .errand),
    ]

    /// The doors this phone has: all its own, and the messengers that are installed.
    @MainActor static func present() -> [HomeDoor] {
        all.filter { $0.kind != .messenger || UIApplication.shared.canOpenURL($0.url) }
    }
}

/// Which doors are in the first tier. Nil until the user, or the first visit, has chosen.
enum HomePrefs {
    private static let key = "home.first-tier"

    static var firstTier: [String]? {
        get { UserDefaults.standard.stringArray(forKey: key) }
        set { UserDefaults.standard.set(newValue, forKey: key) }
    }

    /// The first tier, chosen now if it hasn't been: the basics and the messengers, never errands.
    @MainActor static func resolve(_ doors: [HomeDoor]) -> Set<String> {
        if let chosen = firstTier { return Set(chosen) }
        let start = startingFirstTier(
            basics: doors.filter { $0.kind == .basic }.map(\.id),
            messengers: doors.filter { $0.kind == .messenger }.map(\.id),
            errands: Set(doors.filter { $0.kind == .errand }.map(\.id))
        )
        firstTier = start
        return Set(start)
    }
}
