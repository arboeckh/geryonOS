import CoreNFC
import FamilyControls
import Foundation
import GeryonCore
import Observation
import UIKit

/// Everywhere the app can be. Home is in the light; the rest are pushed on top of it.
enum Screen: Hashable {
    /// The light and the two tiers below it; where the app opens.
    case home
    /// The way down from the wood, circle by circle, to what is held. Only an unlock tag opens it.
    case descent
    /// Say the prayer to open `targetId` for `minutes`.
    case pray(targetId: String, minutes: Int)
    /// What guards the phone, and the two tags.
    case wards
    /// Which apps on this phone each target is.
    case apps
    /// Waiting for a tag to be held to the phone, to make it the tag with this id.
    case writeTag(String)
}

/// The unlock tag that called up the circle: it limits what is offered and for how long.
struct TagGrant: Equatable {
    var name: String
    var options: [Target]
    var minutes: Int
}

struct Notice: Equatable {
    var text: String
    var at = Date()
}

/// UI state and everything the screens act on: where we are, what the last tag did, the block
/// store, and the Screen Time and NFC around it. One per app, on the main actor.
@MainActor
@Observable
final class AppModel {
    static let shared = AppModel()

    let store: BlockStore
    /// Bumped whenever the store changes, so views that read the policy are redrawn.
    private(set) var revision = 0
    /// Wall-clock time, ticking every second, for countdowns.
    private(set) var now = nowMillis()

    var stack: [Screen] = [.home]
    var top: Screen { stack.last ?? .home }
    /// The light has already covered the circle by the time the prayer comes: cut straight to it.
    private(set) var lastMoveCuts = false

    var tagGrant: TagGrant?
    /// How far the wheel of the descent has been turned, in degrees. Kept while the prayer is said.
    var descentTurn = 0.0

    /// How far down the home screen is: see `HomeLayer`.
    private(set) var layer = HomeLayer.light
    /// The prayer has been said and the second tier is open, until home is come back to the light.
    private(set) var secondOpen = false
    /// Goes up each time the home screen is put back in the light, so that its pages start afresh.
    private(set) var homecomings = 0
    /// Bumped each time the app comes back to the front, so the home screen looks again at what is installed.
    private(set) var resumeCount = 0
    /// A restore tag was just tapped: show the circle breaking until this is dismissed.
    var restored = false
    /// What the last tag did, shown under the pit for a moment.
    private(set) var notice: Notice?

    /// On the write screen: the tag was written.
    private(set) var written = false
    /// On the write screen: why the last try failed.
    private(set) var writeError: String?

    /// Screen Time permission, and the apps picked for each target.
    private(set) var screenTimeApproved = false
    private(set) var appChoices: [String: FamilyActivitySelection] = [:]
    /// Why Screen Time was last refused, for the wards page.
    private(set) var screenTimeError: String?
    /// Whether the filtering DNS is saved and switched on.
    private(set) var dnsStatus: FilteredDNS.Status = .missing
    /// Why the filtering DNS couldn't be saved, for the wards page.
    private(set) var dnsError: String?

    let nfcAvailable = NFCNDEFReaderSession.readingAvailable
    private let tags = TagSession()

    /// The length the prayer opens things for, remembered.
    var minutes: Int {
        didSet { UserDefaults.standard.set(minutes, forKey: "prayer.minutes") }
    }

    private var ticker: Timer?

    init() {
        store = BlockStore(files: AppGroup.files)
        let saved = UserDefaults.standard.integer(forKey: "prayer.minutes")
        minutes = saved > 0 ? saved : 10
        appChoices = AppChoices.load()
        store.onChange = { [weak self] in self?.storeChanged() }
        tags.onRead = { [weak self] id in self?.onTagRead(id) }
        tags.onWritten = { [weak self] result in self?.onTagWritten(result) }
        ticker = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.tick() }
        }
        refreshPermissions()
    }

    var policy: Policy {
        _ = revision
        return store.policy
    }

    var state: BlockState {
        _ = revision
        return store.state
    }

    /// Something that should be guarding the phone isn't: without Screen Time, or with no apps
    /// picked, the locks are only drawn on.
    var wardsDown: Bool { !screenTimeApproved || appChoices.isEmpty }

    // MARK: Lifecycle

    func onActive() {
        resumeCount += 1
        store.reload()
        appChoices = AppChoices.load()
        refreshPermissions()
    }

    private func tick() {
        now = nowMillis()
        store.prune()
        if let n = notice, Date().timeIntervalSince(n.at) > 6 { notice = nil }
    }

    private func storeChanged() {
        revision += 1
        enforce()
    }

    /// Puts the shields where the policy says, and sets the timers that bring them back.
    func enforce() {
        Shields.apply(store.policy)
        GrantTimers.schedule(store.state)
    }

    func refreshPermissions() {
        screenTimeApproved = AuthorizationCenter.shared.authorizationStatus == .approved
        Task { dnsStatus = await FilteredDNS.status() }
        enforce()
    }

    // MARK: Navigation

    func push(_ screen: Screen) {
        lastMoveCuts = false
        stack.append(screen)
    }

    func back() {
        lastMoveCuts = false
        if stack.count > 1 { stack.removeLast() }
    }

    func home() {
        lastMoveCuts = false
        stack = [.home]
    }

    /// Opens the prayer for a target, replacing one that is already up.
    func pray(_ targetId: String, minutes: Int) {
        let screen = Screen.pray(targetId: targetId, minutes: minutes)
        let fromDescent = top == .descent
        if case .pray = top { stack[stack.count - 1] = screen } else { push(screen) }
        lastMoveCuts = fromDescent
    }

    /// The home screen has come to rest on `page`. Back in the light, the second tier is shut again.
    func restAt(_ page: Int) {
        layer = page
        if page == HomeLayer.light { secondOpen = false }
    }

    /// The prayer at the threshold has been said.
    func openSecondTier() { secondOpen = true }

    private func toTheLight() {
        restAt(HomeLayer.light)
        homecomings += 1
    }

    /// Something else has the screen. Nothing below the light stays open: not the second tier,
    /// and not the way down, which takes another tap of the tag.
    func onLeftForeground() {
        stack.removeAll { s in
            if case .pray = s { return true }
            return s == .descent
        }
        if stack.isEmpty { stack = [.home] }
        tagGrant = nil
        if layer != HomeLayer.light || secondOpen { toTheLight() }
    }

    /// The held ones that are up just now, soonest to fall first.
    var risen: [LockTile] {
        let policy = self.policy
        let state = self.state
        return policy.index.grantableTargets()
            .map { t in LockTile(target: t, decision: policy.decide(target: t, now: now), grantStarted: state.grants.first { $0.targetId == t.id }?.startedAt) }
            .filter { $0.decision.layer == .grant }
            .sorted { ($0.decision.until ?? 0) < ($1.decision.until ?? 0) }
    }

    /// Opens what a target is: its app, when installed (universal links), else its site.
    func openTarget(_ target: Target) {
        if let domain = target.domains.first, let url = URL(string: "https://\(domain)") {
            UIApplication.shared.open(url)
        }
    }

    func report(_ text: String) { notice = Notice(text: text) }

    /// geryon://tag/<id>: a tag read in the background, or a Shortcut. Nothing else opens the way down.
    func open(_ url: URL) {
        if let id = geryonTagId(url) { onTagRead(id) }
    }

    // MARK: Tags

    func readTag() { tags.read() }

    /// A geryon tag id was read, however it arrived. Nil when the tag isn't a geryon tag.
    func onTagRead(_ id: String?) {
        guard let id else { return report("That is not a geryon tag.") }
        switch store.onTagScanned(id) {
        case .unbound:
            report("That tag does nothing yet. Write it again under Wards & tags.")
        case let .applied(_, binding, message):
            // Restoring the block also puts away an unlock tag's offer.
            if case .lockdown = binding.action {
                tagGrant = nil
                home()
                toTheLight()
                restored = true
            } else {
                report(message)
            }
        case let .pickGrant(_, binding, options, minutes):
            tagGrant = TagGrant(name: binding.name, options: options, minutes: minutes)
            restored = false
            home()
            toTheLight()
            // In at the wood, always from the top.
            descentTurn = 0
            push(.descent)
        }
    }

    func startWriting(_ tagId: String) {
        // The tag only holds an id; make sure that id means what the page says it does.
        if let binding = Defaults.presetBindings.first(where: { $0.tagId == tagId }) { store.bindTag(binding) }
        written = false
        writeError = nil
        push(.writeTag(tagId))
        tags.write(tagId)
    }

    func retryWriting() {
        guard case .writeTag(let id) = top else { return }
        writeError = nil
        tags.write(id)
    }

    private func onTagWritten(_ result: Result<Void, Error>) {
        guard case .writeTag = top else { return }
        switch result {
        case .success:
            writeError = nil
            written = true
        case .failure(let e):
            writeError = (e as? TagSession.Failure)?.message ?? "Couldn't write the tag: \(e.localizedDescription). Hold it still and try again."
        }
    }

    // MARK: Grants

    /// After the prayer. Returns why it couldn't be done, or nil.
    func grant(_ targetId: String, minutes: Int) -> String? {
        tagGrant = nil
        switch store.grant(targetId, minutes: minutes) {
        case .success: return nil
        case .failure(let e): return e.errorDescription
        }
    }

    func endGrant(_ targetId: String) { store.endGrant(targetId) }

    func resumeBase() {
        if store.state.basePaused { store.toggleProfile(store.config.baseProfileId) }
    }

    // MARK: Screen Time

    func raiseScreenTime() async {
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
            screenTimeError = nil
        } catch {
            screenTimeError = "Screen Time wasn't allowed: \(error.localizedDescription)"
        }
        refreshPermissions()
    }

    /// Saves the filtering DNS. The user still has to switch it on in Settings.
    func raiseDNS() async {
        do {
            dnsStatus = try await FilteredDNS.install()
            dnsError = nil
        } catch {
            dnsError = "The DNS couldn't be set: \(error.localizedDescription)"
        }
    }

    func choose(_ selection: FamilyActivitySelection, for targetId: String) {
        let empty = selection.applicationTokens.isEmpty && selection.webDomainTokens.isEmpty && selection.categoryTokens.isEmpty
        appChoices[targetId] = empty ? nil : selection
        AppChoices.save(appChoices)
        enforce()
    }
}
