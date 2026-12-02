import Foundation
import NetworkExtension

/// System-wide encrypted DNS through Cloudflare for Families, so every app's lookups are
/// filtered: adult and malware sites are refused, and Google, Bing and DuckDuckGo only serve
/// SafeSearch results. The same resolver Android's DNS VPN forwards to.
///
/// An app can only save the setting; the user switches it on under Settings › General ›
/// VPN & Device Management › DNS, and can switch it off there too.
enum FilteredDNS {
    static let serverURL = URL(string: "https://family.cloudflare-dns.com/dns-query")!
    static let servers = ["1.1.1.3", "1.0.0.3", "2606:4700:4700::1113", "2606:4700:4700::1003"]

    enum Status: Equatable {
        /// geryon's setting isn't saved yet.
        case missing
        /// Saved, but not the DNS iOS is using.
        case off
        case on
    }

    static func status() async -> Status {
        let manager = NEDNSSettingsManager.shared()
        do { try await manager.loadFromPreferences() } catch { return .missing }
        guard manager.dnsSettings != nil else { return .missing }
        return manager.isEnabled ? .on : .off
    }

    /// Saves geryon's DNS setting, replacing any older version of it, and returns the status.
    static func install() async throws -> Status {
        let manager = NEDNSSettingsManager.shared()
        try await manager.loadFromPreferences()
        let settings = NEDNSOverHTTPSSettings(servers: servers)
        settings.serverURL = serverURL
        manager.dnsSettings = settings
        manager.localizedDescription = "geryon"
        try await manager.saveToPreferences()
        try await manager.loadFromPreferences()
        return manager.isEnabled ? .on : .off
    }
}
