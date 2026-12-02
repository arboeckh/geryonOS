import FamilyControls
import GeryonCore
import SwiftUI
import UIKit

/// The only page besides the pit: what is guarding the phone, and the two tags. Nothing here
/// decides what is blocked; that is fixed.
struct WardsScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                PageHeader(title: "Wards", onBack: { model.back() })
                Spacer().frame(height: 18)

                if model.state.basePaused {
                    Entry(title: "The block is paused", about: "Nothing but the always-locked is being held.", standing: false, action: "Resume") {
                        model.resumeBase()
                    }
                    FadingRule()
                }

                Entry(
                    title: "Screen Time",
                    about: model.screenTimeApproved
                        ? "Standing. geryon may hold apps and sites behind its shield."
                        : model.screenTimeError ?? "Down. geryon needs Screen Time to lock anything.",
                    standing: model.screenTimeApproved,
                    action: model.screenTimeApproved ? nil : "Raise"
                ) { Task { await model.raiseScreenTime() } }
                FadingRule()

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
                if model.screenTimeApproved && !model.notificationsAllowed {
                    Entry(
                        title: "Notifications are off",
                        about: "The shield's “Pray to unlock” can't call geryon up without them.",
                        standing: false,
                        action: "Allow"
                    ) { Task { await model.allowNotifications() } }
                }
                FadingRule()

                Entry(
                    title: "Website blocker",
                    about: model.screenTimeApproved
                        ? "Standing. Keeps adult sites, and the sites of locked apps, out of Safari."
                        : "Down. It is part of Screen Time.",
                    standing: model.screenTimeApproved,
                    action: nil
                ) {}
                FadingRule()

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
                FadingRule()

                Entry(
                    title: "Tag reader",
                    about: model.nfcAvailable
                        ? "Standing. Tap “Read a tag” under the pit, then hold a tag to the top of the phone."
                        : "This phone can't read tags.",
                    standing: model.nfcAvailable,
                    action: model.nfcAvailable ? "Read" : nil
                ) {
                    model.back()
                    model.readTag()
                }

                Spacer().frame(height: 30)
                Text("Tags").engraved(.titleLarge).frame(maxWidth: .infinity)
                OrnamentRule().frame(maxWidth: 200).padding(.top, 4).padding(.bottom, 10)
                Entry(title: "Unlock tag", about: "Calls up the circle, to raise one app by the prayer.", standing: nil, action: "Write") {
                    model.startWriting(Defaults.grantTagId)
                }
                FadingRule()
                Entry(title: "Restore tag", about: "Breaks the circle. Everything is cast down and locked again.", standing: nil, action: "Write") {
                    model.startWriting(Defaults.restoreTagId)
                }
                Spacer().frame(height: 24)
                Text("Any NFC tag will do. Writing one replaces whatever it held, and the same tag works on Android.")
                    .engraved(.bodySmall, italic: true, color: Engraved.faded)
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
                Spacer().frame(height: 24)
            }
            .padding(.horizontal, 24)
        }
        .paper()
    }
}

/// A line of the page: a mark (ink when `standing`, a red ring when not, none when nil), what it
/// is, and at most one thing to do about it.
private struct Entry: View {
    var title: String
    var about: String
    var standing: Bool?
    var action: String?
    var onAction: () -> Void

    var body: some View {
        let row = HStack(spacing: 14) {
            if let standing {
                Canvas { context, size in
                    let r = min(size.width, size.height) / 2
                    let c = CGPoint(x: size.width / 2, y: size.height / 2)
                    func disc(_ radius: CGFloat) -> Path { Path(ellipseIn: CGRect(x: c.x - radius, y: c.y - radius, width: radius * 2, height: radius * 2)) }
                    if standing {
                        context.fill(disc(r * 0.5), with: .color(Engraved.ink))
                        context.stroke(disc(r - 0.5), with: .color(Engraved.ink), lineWidth: 1)
                    } else {
                        context.stroke(disc(r - 1), with: .color(Engraved.red), lineWidth: 1.75)
                    }
                }
                .frame(width: 14, height: 14)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).engraved(.titleMedium, color: standing == false ? Engraved.red : Engraved.ink)
                Text(about).engraved(.bodySmall, italic: true, color: Engraved.faded)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let action { Text(action).engraved(.labelMedium, color: Engraved.red) }
        }
        .padding(.vertical, 14)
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
                PageHeader(title: "The apps", onBack: { model.back() })
                Text("Show geryon which app on this phone each of these is. It can't see your apps by itself.")
                    .engraved(.bodySmall, italic: true, color: Engraved.faded)
                    .multilineTextAlignment(.center)
                    .padding(.vertical, 14)
                ForEach(model.policy.index.grantableTargets()) { target in
                    let picked = model.appChoices[target.id]
                    Button {
                        selection = picked ?? FamilyActivitySelection()
                        picking = target
                    } label: {
                        HStack(spacing: 14) {
                            TargetIcon(target: target, size: 34, dimmed: picked == nil)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(target.name).engraved(.titleMedium)
                                if let picked {
                                    HStack(spacing: 6) {
                                        ForEach(Array(picked.applicationTokens.prefix(4)), id: \.self) { token in
                                            Label(token).labelStyle(.iconOnly).frame(width: 18, height: 18)
                                        }
                                        Text(count(picked)).engraved(.bodySmall, italic: true, color: Engraved.faded)
                                    }
                                } else {
                                    Text("Not pointed out").engraved(.bodySmall, italic: true, color: Engraved.red)
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                            Text(picked == nil ? "Choose" : "Change").engraved(.labelMedium, color: Engraved.red)
                        }
                        .padding(.vertical, 12)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    FadingRule()
                }
                Spacer().frame(height: 24)
            }
            .padding(.horizontal, 24)
        }
        .paper()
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
/// held there is written as `tagName`; then the rings close on a red seal and the page goes back.
struct WriteTagScreen: View {
    var tagName: String
    var nfcAvailable: Bool
    var written: Bool
    var error: String?
    var onRetry: () -> Void
    var onBack: () -> Void

    @State private var start = Date()

    var body: some View {
        VStack(spacing: 0) {
            PageHeader(title: tagName.prefix(1).uppercased() + tagName.dropFirst(), onBack: onBack)
            Spacer()
            TimelineView(.animation) { timeline in
                let t = timeline.date.timeIntervalSince(start)
                Canvas { context, size in
                    let r = min(size.width, size.height) / 2
                    let c = CGPoint(x: size.width / 2, y: size.height / 2)
                    func disc(_ radius: CGFloat) -> Path { Path(ellipseIn: CGRect(x: c.x - radius, y: c.y - radius, width: radius * 2, height: radius * 2)) }
                    let seal = written ? 1.0 : 0.0
                    // Rings going out from the phone, one after another, thinning as they go.
                    if nfcAvailable && !written {
                        for i in 0..<4 {
                            let p = (t / 2.6 + Double(i) / 4).truncatingRemainder(dividingBy: 1)
                            context.stroke(disc(r * mix(0.24, 1, easeOut(p, 2))), with: .color(Engraved.ink.opacity(0.75 * (1 - p))), lineWidth: mix(2, 0.5, p))
                        }
                    }
                    context.stroke(disc(r * 0.24), with: .color(Engraved.ink), lineWidth: 2)
                    context.stroke(disc(r * 0.2), with: .color(Engraved.ink.opacity(0.55)), lineWidth: 0.75)
                    if written {
                        context.fill(disc(r * 0.24), with: .color(Engraved.red))
                        drawRays(context, origin: c, inner: r * 0.3, outer: r * 0.95, color: Engraved.ink.opacity(0.6 * seal), count: 48)
                    }
                    drawLozenge(context, at: c, half: 4, color: written ? Engraved.bone : Engraved.ink)
                }
            }
            .frame(width: 240, height: 240)
            .animation(.easeInOut(duration: 0.6), value: written)
            Spacer().frame(height: 28)
            Text(written ? "It is written." : nfcAvailable ? "Hold a tag to the top of the phone" : "This phone can't write tags")
                .engraved(.headlineSmall, color: nfcAvailable ? Engraved.ink : Engraved.red)
                .multilineTextAlignment(.center)
            Spacer().frame(height: 8)
            Text(error ?? (written ? "This is now the \(tagName)." : "It becomes the \(tagName). Whatever it held is replaced."))
                .engraved(.bodyMedium, italic: true, color: error != nil ? Engraved.red : Engraved.faded)
                .multilineTextAlignment(.center)
            if nfcAvailable && !written { QuietButton(text: error == nil ? "Start again" : "Try again", color: Engraved.red, action: onRetry) }
            Spacer()
            Spacer()
        }
        .padding(.horizontal, 24)
        .paper()
        .onChange(of: written) { _, isWritten in
            guard isWritten else { return }
            Haptics.confirm()
            Task {
                try? await Task.sleep(for: .milliseconds(1_700))
                onBack()
            }
        }
    }
}
