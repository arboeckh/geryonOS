import FamilyControls
import GeryonCore
import SwiftUI
import UIKit

/// What is held, the two tags, and what guards the phone. Everything here was first done in
/// setup; this is where it is changed.
struct WardsScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                DayHeader(title: "Wards", onBack: { model.back() })

                Heading(text: "Held below")
                DayCard {
                    Button { model.push(.held) } label: {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack {
                                Text(model.held.things.isEmpty ? "Nothing yet" : model.held.things.count == 1 ? "1 app" : "\(model.held.things.count) apps")
                                    .font(DayType.title).foregroundStyle(model.held.things.isEmpty ? Daybreak.alarm : Daybreak.ink)
                                Spacer()
                                Text(model.held.things.isEmpty ? "Choose" : "Change").font(DayType.label).foregroundStyle(Daybreak.bronze)
                            }
                            if !model.held.things.isEmpty {
                                HStack(spacing: 8) {
                                    ForEach(model.held.things.prefix(7)) { HeldIcon(thing: $0, size: 30) }
                                    if model.held.things.count > 7 {
                                        Text("+\(model.held.things.count - 7)").font(DayType.small).foregroundStyle(Daybreak.muted)
                                    }
                                }
                            }
                        }
                        .padding(.horizontal, 18)
                        .padding(.vertical, 12)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }

                Heading(text: "Tags")
                DayCard {
                    TagRow(name: "Unlock tag", about: "Opens the way down, to let one app up by the prayer", written: model.writtenTags.contains(Defaults.grantTagId)) {
                        model.startWriting(Defaults.grantTagId)
                    }
                    Divider().padding(.leading, 18)
                    TagRow(name: "Restore tag", about: "Casts everything down again", written: model.writtenTags.contains(Defaults.restoreTagId)) {
                        model.startWriting(Defaults.restoreTagId)
                    }
                    Divider().padding(.leading, 18)
                    KeyRow(set: model.keySet) {
                        if model.keySet { model.startReleasingKey() } else { model.startSettingKey() }
                    }
                }
                Note(text: model.nfcAvailable
                    ? "Any NFC tag will do. Writing one replaces whatever it held, and the same tag works on Android."
                    : "This phone can't read or write tags.")

                Heading(text: "Guards")
                DayCard {
                    Entry(
                        title: "Screen Time",
                        about: model.screenTimeApproved
                            ? "Standing. Keeps what is held shut, and adult sites out of Safari."
                            : model.screenTimeError ?? "Down. Without it nothing is held.",
                        standing: model.screenTimeApproved,
                        action: model.screenTimeApproved ? nil : "Allow"
                    ) { Task { await model.raiseScreenTime() } }

                    Entry(
                        title: "Filtered DNS",
                        about: model.dnsError ?? {
                            switch model.dnsStatus {
                            case .on: "Standing. Every app's lookups pass through a family filter, and searches only show safe results."
                            case .off: "Set, but not switched on. In Settings, under General › VPN & Device Management › DNS, choose geryon."
                            case .missing: "Optional. Filters adult sites in every app, not only Safari. After setting it, choose geryon in Settings, under General › VPN & Device Management › DNS."
                            }
                        }(),
                        standing: model.dnsStatus == .missing ? nil : model.dnsStatus == .on,
                        action: model.dnsStatus == .missing ? "Set" : nil
                    ) { Task { await model.raiseDNS() } }
                }

                Heading(text: "Lock screen")
                DayCard { LockScreenEntry() }
                Note(text: "iOS doesn't let an app set the wallpaper. Save the picture, then open it in Photos and choose Share › Use as Wallpaper.")

                QuietDayButton(title: "Go through setup again") { model.setUpAgain() }
                    .padding(.top, 18)
                    .padding(.bottom, 24)
            }
            .padding(.horizontal, 20)
        }
        .background(Daybreak.morning.ignoresSafeArea())
    }
}

/// The hardware key's line in the tags card, shaped like a tag's: optional until set, then only
/// the key itself can release it.
private struct KeyRow: View {
    var set: Bool
    var onAction: () -> Void

    var body: some View {
        Button(action: onAction) {
            HStack(spacing: 14) {
                GlyphView(glyph: Glyphs.key, size: 24, color: Daybreak.bronze)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Hardware key").font(DayType.title).foregroundStyle(Daybreak.ink)
                    Text(set
                        ? "Set. Only it, with its PIN, opens the way down, not the unlock tag, and only it can stop being needed."
                        : "Optional. A security key with a PIN, such as a YubiKey, that once set opens the way down in place of the unlock tag.")
                        .font(DayType.small).foregroundStyle(Daybreak.muted)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if set {
                    VStack(alignment: .trailing, spacing: 2) {
                        HStack(spacing: 6) {
                            Image(systemName: "checkmark").font(.system(size: 13, weight: .semibold)).foregroundStyle(Daybreak.gold)
                            Text("Set").font(DayType.label).foregroundStyle(Daybreak.muted)
                        }
                        Text("Release").font(DayType.label).foregroundStyle(Daybreak.bronze)
                    }
                } else {
                    Text("Set").font(DayType.label).foregroundStyle(Daybreak.bronze)
                }
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 14)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityHint(set ? "Set. Release it with the key" : "Set a key")
    }
}

private struct Heading: View {
    var text: String
    var body: some View {
        Text(text)
            .font(DayType.headline)
            .foregroundStyle(Daybreak.ink)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, 6)
            .padding(.top, 18)
            .padding(.bottom, 10)
    }
}

private struct Note: View {
    var text: String
    var body: some View {
        Text(text)
            .font(DayType.small)
            .foregroundStyle(Daybreak.muted)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 12)
            .padding(.top, 10)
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

/// The stone and the cross for the lock screen: a small copy of the picture, and a way to save it.
private struct LockScreenEntry: View {
    @State private var picture: UIImage?

    var body: some View {
        Group {
            if let picture {
                let image = Image(uiImage: picture)
                ShareLink(item: image, preview: SharePreview("The stone and the cross", image: image)) {
                    row(thumbnail: image)
                }
                .buttonStyle(.plain)
                .accessibilityHint("Save the picture")
            } else {
                row(thumbnail: nil)
            }
        }
        .task { if picture == nil { picture = LockScreenPicture.render() } }
    }

    private func row(thumbnail: Image?) -> some View {
        HStack(spacing: 14) {
            ZStack {
                RoundedRectangle(cornerRadius: 6, style: .continuous).fill(Daybreak.page)
                thumbnail?.resizable().scaledToFit()
            }
            .frame(width: 38, height: 82)
            .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 6, style: .continuous).strokeBorder(Daybreak.hairline, lineWidth: 1))
            .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 2) {
                Text("Stone and the cross").font(DayType.title).foregroundStyle(Daybreak.ink)
                Text("As at home, the size of this screen.").font(DayType.small).foregroundStyle(Daybreak.muted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Text("Save").font(DayType.label).foregroundStyle(Daybreak.bronze)
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 12)
        .contentShape(Rectangle())
    }
}

/// What is held below, worst last: the order is the way down, so dragging one lower puts it in
/// a deeper circle, and the wheel has further to turn to reach it. Picking is done in Screen
/// Time's own list, all at once.
struct HeldScreen: View {
    @Bindable var model: AppModel
    @State private var picking = false
    @State private var selection = FamilyActivitySelection()

    var body: some View {
        VStack(spacing: 0) {
            DayHeader(title: "Held below", onBack: { model.back() }).padding(.horizontal, 20)
            Text("The lower in the list, the deeper it is held, and the further the wheel turns to reach it. Drag to reorder.")
                .font(DayType.small)
                .foregroundStyle(Daybreak.muted)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 28)
                .padding(.bottom, 10)

            List {
                ForEach(model.tiles) { tile in
                    HStack(spacing: 14) {
                        HeldIcon(thing: tile.thing, size: 34)
                        HeldName(thing: tile.thing)
                            .lineLimit(1)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        VStack(alignment: .trailing, spacing: 1) {
                            Text(tile.circle.title).font(DayType.small).foregroundStyle(Daybreak.ink)
                            Text("Circle \(tile.circle.numeral)").font(.system(size: 11)).foregroundStyle(Daybreak.muted)
                        }
                    }
                    .padding(.vertical, 4)
                    .listRowBackground(Daybreak.card)
                }
                .onMove { model.reorder(from: $0, to: $1) }
            }
            .listStyle(.insetGrouped)
            .scrollContentBackground(.hidden)
            .environment(\.editMode, .constant(.active))
            .animation(.default, value: model.held.things.map(\.id))

            DayButton(title: model.held.things.isEmpty ? "Choose apps" : "Choose what is held", prominent: model.held.things.isEmpty, action: choose)
                .padding(.horizontal, 28)
                .padding(.vertical, 16)
        }
        .background(Daybreak.morning.ignoresSafeArea())
        .familyActivityPicker(
            headerText: "What should be held below?",
            footerText: "Pick apps, or a whole category. Each is held in a circle of its own.",
            isPresented: $picking,
            selection: $selection
        )
        .onChange(of: picking) { _, open in
            if !open { model.choose(selection) }
        }
    }

    private func choose() {
        #if targetEnvironment(simulator)
        model.chooseStandIns()
        #else
        selection = model.held.selection
        picking = true
        #endif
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
                Cross(disc: 84 + 36 * lit)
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
