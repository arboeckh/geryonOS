import FamilyControls
import GeryonCore
import SwiftUI
import UIKit

/// What is guarding the phone, and the two tags. Nothing here decides what is blocked; that is
/// fixed.
struct WardsScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                DayHeader(title: "Wards", onBack: { model.back() })

                DayCard {
                    if model.state.basePaused {
                        Entry(title: "The block is paused", about: "Nothing but the always-locked is being held.", standing: false, action: "Resume") {
                            model.resumeBase()
                        }
                    }

                    Entry(
                        title: "Screen Time",
                        about: model.screenTimeApproved
                            ? "Standing. geryon may hold apps and sites behind its shield."
                            : model.screenTimeError ?? "Down. geryon needs Screen Time to lock anything.",
                        standing: model.screenTimeApproved,
                        action: model.screenTimeApproved ? nil : "Raise"
                    ) { Task { await model.raiseScreenTime() } }

                    let chosen = model.appChoices.count
                    let all = model.policy.index.grantableTargets().count
                    Entry(
                        title: "App blocker",
                        about: chosen == 0
                            ? "Down. iOS only tells geryon about apps you point out: show it which ones they are."
                            : "Standing over \(chosen) of \(all). Shields them the moment they open.",
                        standing: model.screenTimeApproved && chosen > 0,
                        action: model.screenTimeApproved ? "Choose" : nil
                    ) { model.push(.apps) }

                    Entry(
                        title: "Website blocker",
                        about: model.screenTimeApproved
                            ? "Standing. Keeps adult sites, and the sites of locked apps, out of Safari."
                            : "Down. It is part of Screen Time.",
                        standing: model.screenTimeApproved,
                        action: nil
                    ) {}

                    Entry(
                        title: "Filtered DNS",
                        about: model.dnsError ?? {
                            switch model.dnsStatus {
                            case .on: "Standing. Every app's lookups pass through a family filter: adult sites are refused, and Google, Bing and DuckDuckGo only show safe results."
                            case .off: "Set, but not switched on. In Settings, under General › VPN & Device Management › DNS, choose geryon."
                            case .missing: "Down. Raise it, then choose geryon in Settings, under General › VPN & Device Management › DNS."
                            }
                        }(),
                        standing: model.dnsStatus == .on,
                        action: model.dnsStatus == .missing ? "Raise" : nil
                    ) { Task { await model.raiseDNS() } }

                    Entry(
                        title: "Tag reader",
                        about: model.nfcAvailable
                            ? "Standing. Tap the tag symbol at the top of the first page, then hold a tag to the top of the phone."
                            : "This phone can't read tags.",
                        standing: model.nfcAvailable,
                        action: model.nfcAvailable ? "Read" : nil
                    ) {
                        model.back()
                        model.readTag()
                    }

                    Entry(
                        title: "Home screen",
                        about: "iOS keeps its own home screen. Put geryon in the dock to come here first.",
                        standing: nil,
                        action: nil
                    ) {}
                }

                Text("Tags")
                    .font(DayType.headline)
                    .foregroundStyle(Daybreak.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.leading, 6)
                    .padding(.top, 24)
                    .padding(.bottom, 10)
                DayCard {
                    Entry(title: "Unlock tag", about: "Opens the way down, to raise one app by the prayer.", standing: nil, action: "Write") {
                        model.startWriting(Defaults.grantTagId)
                    }
                    Entry(title: "Restore tag", about: "Casts everything down and locks it again.", standing: nil, action: "Write") {
                        model.startWriting(Defaults.restoreTagId)
                    }
                }
                Text("Any NFC tag will do. Writing one replaces whatever it held, and the same tag works on Android.")
                    .font(DayType.small)
                    .foregroundStyle(Daybreak.muted)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 20)
            }
            .padding(.horizontal, 20)
        }
        .background(Daybreak.morning.ignoresSafeArea())
    }
}

/// A line of a card: a mark (gold when `standing`, a ring of warning when not, none when nil), what
/// it is, and at most one thing to do about it.
private struct Entry: View {
    var title: String
    var about: String
    var standing: Bool?
    var action: String?
    var onAction: () -> Void

    var body: some View {
        let row = HStack(spacing: 14) {
            if let standing {
                Group {
                    if standing {
                        Circle().fill(Daybreak.gold)
                    } else {
                        Circle().strokeBorder(Daybreak.alarm, lineWidth: 2)
                    }
                }
                .frame(width: 12, height: 12)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(DayType.title).foregroundStyle(standing == false ? Daybreak.alarm : Daybreak.ink)
                Text(about).font(DayType.small).foregroundStyle(Daybreak.muted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let action { Text(action).font(DayType.label).foregroundStyle(Daybreak.bronze) }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 12)
        .contentShape(Rectangle())

        if let action {
            Button(action: onAction) { row }.buttonStyle(.plain).accessibilityHint(action)
        } else {
            row.accessibilityElement(children: .combine)
        }
    }
}

/// Which apps on this phone each target is. iOS hands out an opaque token for each app the user
/// picks, and never says which is which, so each target's apps are picked here once.
struct AppsScreen: View {
    @Bindable var model: AppModel
    @State private var picking: Target?
    @State private var selection = FamilyActivitySelection()

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                DayHeader(title: "The apps", onBack: { model.back() })
                Text("Show geryon which app on this phone each of these is. It can't see your apps by itself.")
                    .font(DayType.small)
                    .foregroundStyle(Daybreak.muted)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 6)
                    .padding(.bottom, 14)
                DayCard {
                ForEach(model.policy.index.grantableTargets()) { target in
                    let picked = model.appChoices[target.id]
                    Button {
                        selection = picked ?? FamilyActivitySelection()
                        picking = target
                    } label: {
                        HStack(spacing: 14) {
                            TargetIcon(target: target, size: 34, dimmed: picked == nil)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(target.name).font(DayType.title).foregroundStyle(Daybreak.ink)
                                if let picked {
                                    HStack(spacing: 6) {
                                        ForEach(Array(picked.applicationTokens.prefix(4)), id: \.self) { token in
                                            Label(token).labelStyle(.iconOnly).frame(width: 18, height: 18)
                                        }
                                        Text(count(picked)).font(DayType.small).foregroundStyle(Daybreak.muted)
                                    }
                                } else {
                                    Text("Not pointed out").font(DayType.small).foregroundStyle(Daybreak.alarm)
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            Text(picked == nil ? "Choose" : "Change").font(DayType.label).foregroundStyle(Daybreak.bronze)
                        }
                        .padding(.horizontal, 18)
                        .padding(.vertical, 12)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
                }
                Spacer().frame(height: 24)
            }
            .padding(.horizontal, 20)
        }
        .background(Daybreak.morning.ignoresSafeArea())
        .familyActivityPicker(
            headerText: picking.map { "Which is \($0.name)?" },
            footerText: "Pick its app. Its website is held by itself.",
            isPresented: Binding(get: { picking != nil }, set: { if !$0 { save() } }),
            selection: $selection
        )
    }

    private func save() {
        if let target = picking { model.choose(selection, for: target.id) }
        picking = nil
    }

    private func count(_ s: FamilyActivitySelection) -> String {
        let n = s.applicationTokens.count + s.webDomainTokens.count + s.categoryTokens.count
        return n == 1 ? "1 chosen" : "\(n) chosen"
    }
}

/// Waiting for a tag to be held to the phone (iOS shows its own sheet over this page). Whatever is
/// held there is written as `tagName`; then the cross lights and the page goes back by itself.
struct WriteTagScreen: View {
    var tagName: String
    var nfcAvailable: Bool
    var written: Bool
    var error: String?
    var onRetry: () -> Void
    var onBack: () -> Void

    @State private var start = Date()
    @State private var lit: Double = 0

    var body: some View {
        VStack(spacing: 0) {
            DayHeader(title: tagName.prefix(1).uppercased() + tagName.dropFirst(), onBack: onBack)
            Spacer()
            ZStack {
                // Rings going out from the phone, one after another, thinning as they go.
                TimelineView(.animation) { timeline in
                    let t = timeline.date.timeIntervalSince(start)
                    Canvas { context, size in
                        guard nfcAvailable else { return }
                        let r = min(size.width, size.height) / 2
                        let c = CGPoint(x: size.width / 2, y: size.height / 2)
                        for i in 0..<4 {
                            let p = (t / 2.6 + Double(i) / 4).truncatingRemainder(dividingBy: 1)
                            let rad = r * mix(0.3, 1, easeOut(p, 2))
                            let ring = Path(ellipseIn: CGRect(x: c.x - rad, y: c.y - rad, width: rad * 2, height: rad * 2))
                            context.stroke(ring, with: .color(Daybreak.gold.opacity(0.8 * (1 - p) * (1 - lit))), lineWidth: mix(2, 0.5, p))
                        }
                    }
                }
                SunCross(disc: 84 + 36 * lit, light: .day)
            }
            .frame(width: 260, height: 260)
            Spacer().frame(height: 28)
            Text(written ? "It is written." : nfcAvailable ? "Hold a tag to the top of the phone" : "This phone can't write tags")
                .font(DayType.headline)
                .foregroundStyle(nfcAvailable ? Daybreak.ink : Daybreak.alarm)
                .multilineTextAlignment(.center)
            Spacer().frame(height: 8)
            Text(error ?? (written ? "This is now the \(tagName)." : "It becomes the \(tagName). Whatever it held is replaced."))
                .font(DayType.body)
                .foregroundStyle(error != nil ? Daybreak.alarm : Daybreak.muted)
                .multilineTextAlignment(.center)
            if nfcAvailable && !written {
                Button(action: onRetry) {
                    Text(error == nil ? "Start again" : "Try again")
                        .font(DayType.label)
                        .foregroundStyle(Daybreak.bronze)
                        .padding(.horizontal, 20)
                        .padding(.vertical, 14)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .padding(.top, 8)
            }
            Spacer()
            Spacer()
        }
        .padding(.horizontal, 20)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Daybreak.morning.ignoresSafeArea())
        .onChange(of: written) { _, isWritten in
            guard isWritten else { return }
            withAnimation(.easeInOut(duration: 0.6)) { lit = 1 }
            Haptics.confirm()
            Task {
                try? await Task.sleep(for: .milliseconds(1_700))
                onBack()
            }
        }
    }
}
