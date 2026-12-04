import CoreNFC
import FamilyControls
import Foundation
import GeryonCore
import Observation
import UIKit

/// Everywhere the app can be. Home is in the light; the rest are pushed on top of it.
enum Screen: Hashable {
    /// The cross, what is up just now, and the tag button. Before setup is done, the setup.
    case home
    /// The way down from the wood, circle by circle, to what is held. Only an unlock tag opens it.
    case descent
    /// Say the prayer to let the held thing `id` up for `minutes`.
    case pray(id: String, minutes: Int)
    /// What guards the phone, and the two tags.
    case wards
    /// What is held below, and in what order.
    case held
    /// Waiting for a tag to be held to the phone, to make it the tag with this id.
    case writeTag(String)
}

/// The steps of setting geryon up, in order.
enum SetupStep: Int, CaseIterable {
    case welcome, screenTime, choose, tags, castDown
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
    /// Bumped whenever the store changes, so views that read the state are redrawn.
    private(set) var revision = 0
    /// Wall-clock time, ticking every second, for countdowns.
    private(set) var now = nowMillis()

    var stack: [Screen] = [.home]
    var top: Screen { stack.last ?? .home }
    /// The light has already covered the circle by the time the prayer comes: cut straight to it.
    private(set) var lastMoveCuts = false

    /// How long the unlock tag that opened the way down lets things up for, while it is open.
    var tagMinutes: Int?
    /// How far the wheel of the descent has been turned, in degrees. Kept while the prayer is said.
    var descentTurn = 0.0

    /// A restore tag was just tapped, or setup has cast everything down: show it until dismissed.
    var restored = false
    /// What was up when everything was last cast down: it goes down red.
    private(set) var castUp: Set<String> = []
    /// What the last tag did, shown under the pit for a moment.
    private(set) var notice: Notice?

    /// On the write screen: the tag was written.
    private(set) var written = false
    /// On the write screen: why the last try failed.
    private(set) var writeError: String?

    /// Screen Time permission, and what is held below.
    private(set) var screenTimeApproved = false
    private(set) var held = Held()
    /// Why Screen Time was last refused.
    private(set) var screenTimeError: String?
    /// Whether the filtering DNS is saved and switched on.
    private(set) var dnsStatus: FilteredDNS.Status = .missing
    /// Why the filtering DNS couldn't be saved, for the wards page.
    private(set) var dnsError: String?

    let nfcAvailable = NFCNDEFReaderSession.readingAvailable
    /// The tags written from this phone, so setup and the wards can say so.
    private(set) var writtenTags: Set<String> {
        didSet { UserDefaults.standard.set(Array(writtenTags), forKey: "tags.written") }
    }

    /// Setup has been gone through to the end.
    private(set) var setUp: Bool {
        didSet { UserDefaults.standard.set(setUp, forKey: "setup.done") }
    }
    /// Where setup has got to; kept here so it survives writing a tag in the middle of it.
    var setupStep = SetupStep.welcome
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
        writtenTags = Set(UserDefaults.standard.stringArray(forKey: "tags.written") ?? [])
        setUp = UserDefaults.standard.bool(forKey: "setup.done")
        held = Held.load()
        store.onChange = { [weak self] in self?.storeChanged() }
        tags.onRead = { [weak self] id in
            // iOS's sheet lingers over the app with its tick for a moment: what the tag opens
            // waits until it has gone, so that it is seen from the start.
            Task { @MainActor in
                await TagSession.sheetGone()
                self?.onTagRead(id)
            }
        }
        tags.onWritten = { [weak self] result in self?.onTagWritten(result) }
        ticker = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.tick() }
        }
        refreshPermissions()
    }

    var state: BlockState {
        _ = revision
        return store.state
    }

    /// Something that should be guarding the phone isn't: without Screen Time, or with nothing
    /// held, the circles are only drawn.
    var wardsDown: Bool { !screenTimeApproved || held.things.isEmpty }

    /// Every held thing, where it is held, and whether it is up.
    var tiles: [HeldTile] {
        let grants = state.grants.filter { $0.until > now }
        let circles = Descent.placement(count: held.things.count)
        return zip(held.things, circles).map { thing, circle in
            let grant = grants.first { $0.targetId == thing.id }
            return HeldTile(thing: thing, circle: circle, started: grant?.startedAt, until: grant?.until)
        }
    }

    /// The held ones that are up just now, soonest to fall first.
    var risen: [HeldTile] {
        tiles.filter(\.risen).sorted { ($0.until ?? 0) < ($1.until ?? 0) }
    }

    // MARK: Lifecycle

    func onActive() {
        store.reload()
        held = Held.load()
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

    /// Puts the shields over what is held and not up, and sets the timers that bring them back.
    func enforce() {
        Shields.apply(held, state: store.state)
        GrantTimers.schedule(store.state)
    }

    func refreshPermissions() {
        #if targetEnvironment(simulator)
        // The simulator can't grant Screen Time: asking for it is taken as a yes, so the rest can be seen.
        screenTimeApproved = UserDefaults.standard.bool(forKey: "simulator.screen-time")
        #else
        screenTimeApproved = AuthorizationCenter.shared.authorizationStatus == .approved
        #endif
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

    /// Opens the prayer for a held thing, replacing one that is already up.
    func pray(_ id: String, minutes: Int) {
        let screen = Screen.pray(id: id, minutes: minutes)
        let fromDescent = top == .descent
        if case .pray = top { stack[stack.count - 1] = screen } else { push(screen) }
        lastMoveCuts = fromDescent
    }

    /// Something else has the screen. The way down doesn't stay open: it takes another tap of the tag.
    func onLeftForeground() {
        stack.removeAll { s in
            if case .pray = s { return true }
            return s == .descent
        }
        if stack.isEmpty { stack = [.home] }
        tagMinutes = nil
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
        // Until setup is done, a tag only shows that it was read.
        guard setUp else { return report("That tag works once setup is done.") }
        let up = Set(risen.map(\.id))
        switch store.onTagScanned(id) {
        case .unbound:
            report("That tag does nothing yet. Write it again in the wards.")
        case let .applied(_, binding, message):
            if case .lockdown = binding.action {
                tagMinutes = nil
                castUp = up
                home()
                restored = true
            } else {
                report(message)
            }
        case let .pickGrant(_, _, _, minutes):
            tagMinutes = minutes
            restored = false
            home()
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
            if case .writeTag(let id) = top { writtenTags.insert(id) }
        case .failure(let e):
            writeError = (e as? TagSession.Failure)?.message ?? "Couldn't write the tag: \(e.localizedDescription). Hold it still and try again."
        }
    }

    // MARK: Grants

    /// After the prayer.
    func grant(_ id: String, minutes: Int) {
        tagMinutes = nil
        store.grantHeld(id, minutes: minutes)
    }

    /// Casts something that is up back down before its time.
    func endGrant(_ id: String) { store.endGrant(id) }

    // MARK: Screen Time

    func raiseScreenTime() async {
        #if targetEnvironment(simulator)
        UserDefaults.standard.set(true, forKey: "simulator.screen-time")
        #else
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
            screenTimeError = nil
        } catch {
            screenTimeError = "Screen Time wasn't allowed: \(error.localizedDescription)"
        }
        #endif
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

    /// The picker has closed on `selection`: that is what is held now.
    func choose(_ selection: FamilyActivitySelection) {
        held.choose(selection)
        held.save()
        enforce()
    }

    /// Stand-ins for the simulator, where nothing can be picked: the catalogue's apps.
    func chooseStandIns() {
        held.things = Catalog.bundled.targets.map { HeldThing(standIn: $0.id) }
        held.save()
        enforce()
    }

    /// The user dragged things into a new order, worst last.
    func reorder(from: IndexSet, to: Int) {
        held.things.move(fromOffsets: from, toOffset: to)
        held.save()
    }

    // MARK: Setup

    func setupNext() {
        if let next = SetupStep(rawValue: setupStep.rawValue + 1) { setupStep = next }
    }

    func setupBack() {
        if let back = SetupStep(rawValue: setupStep.rawValue - 1) { setupStep = back }
    }

    /// The end of setup: everything is cast down, and home is what is under it.
    func finishSetup() {
        setUp = true
        castUp = Set(risen.map(\.id))
        _ = store.onTagScanned(Defaults.restoreTagId)
        home()
        restored = true
    }

    /// Goes through setup again from the start, keeping what is already done.
    func setUpAgain() {
        setupStep = .welcome
        setUp = false
        home()
    }
}
