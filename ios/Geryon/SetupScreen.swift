import FamilyControls
import GeryonCore
import SwiftUI

/// Setting geryon up: five short pages, one thing to do on each, in the order it has to happen.
///
/// 1. What geryon is, in a sentence.
/// 2. Allow Screen Time (iOS asks).
/// 3. Pick what to hold, in one go, in Screen Time's own picker. Nothing to label or match up:
///    each pick is held as it is, in a circle by where it stands in the list.
/// 4. Write the two tags (or leave it for later).
/// 5. Cast them down, which plays the restore and lands on the home page.
///
/// What is already done shows as done, so going through it again only takes a few taps.
struct SetupScreen: View {
    @Bindable var model: AppModel
    @State private var picking = false
    @State private var selection = FamilyActivitySelection()
    @State private var asking = false

    var body: some View {
        let step = model.setupStep
        VStack(spacing: 0) {
            HStack {
                if step != .welcome {
                    RoundButton(glyph: Glyphs.back, label: "Back") { withAnimation { model.setupBack() } }
                } else {
                    Spacer().frame(width: 56, height: 56)
                }
                Spacer()
                StepDots(step: step)
                Spacer()
                Spacer().frame(width: 56, height: 56)
            }
            .padding(.horizontal, 4)

            page(step)
                .id(step)
                .transition(.asymmetric(insertion: .opacity.combined(with: .offset(x: 24)), removal: .opacity))
                .frame(maxWidth: .infinity, maxHeight: .infinity)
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
        .onChange(of: model.screenTimeApproved) { _, approved in
            // Allowed from the system's sheet: on to the next thing.
            if approved, asking, model.setupStep == .screenTime { withAnimation { model.setupNext() } }
            asking = false
        }
    }

    @ViewBuilder
    private func page(_ step: SetupStep) -> some View {
        switch step {
        case .welcome:
            Page(
                title: "geryon",
                text: "Choose the apps that take your time. geryon holds them below, in the circles of hell, and only your tag and the Jesus Prayer let one up for a while."
            ) {
                Glory(disc: 160, height: 300)
            } actions: {
                DayButton(title: "Begin", prominent: true) { next() }
            }

        case .screenTime:
            Page(
                title: "Let geryon hold apps",
                text: "geryon keeps apps shut through Screen Time. iOS will ask you to allow it. Nothing about your apps leaves this phone."
            ) {
                Mark(glyph: Glyphs.wards, done: model.screenTimeApproved)
            } actions: {
                if let error = model.screenTimeError, !model.screenTimeApproved {
                    Text(error).font(DayType.small).foregroundStyle(Daybreak.alarm).multilineTextAlignment(.center).padding(.bottom, 12)
                }
                if model.screenTimeApproved {
                    Done(text: "Screen Time is allowed")
                    DayButton(title: "Continue", prominent: true) { next() }
                } else {
                    DayButton(title: "Allow Screen Time", prominent: true) {
                        asking = true
                        Task { await model.raiseScreenTime() }
                    }
                }
            }

        case .choose:
            let things = model.held.things
            Page(
                title: "What should be held below?",
                text: things.isEmpty
                    ? "Pick the apps that pull at you, in Screen Time's list. You can take a whole category at once. There is nothing to label: each one you pick gets a circle of its own."
                    : "Each of these now has a circle of its own. You can put the worst deepest later, in the wards."
            ) {
                if things.isEmpty {
                    Mark(glyph: Glyphs.down, done: false)
                } else {
                    HeldGrid(things: things)
                }
            } actions: {
                if things.isEmpty {
                    DayButton(title: "Choose apps", prominent: true, action: choose)
                } else {
                    DayButton(title: "Continue", prominent: true) { next() }
                    QuietDayButton(title: "Change what is held", action: choose)
                }
            }

        case .tags:
            let both = model.writtenTags.isSuperset(of: [Defaults.grantTagId, Defaults.restoreTagId])
            Page(
                title: "Your two tags",
                text: "Any NFC sticker or card will do. Keep the unlock tag somewhere you have to get up and go to. The restore tag casts everything back down."
            ) {
                if model.nfcAvailable {
                    DayCard {
                        TagRow(name: "Unlock tag", about: "Opens the way down", written: model.writtenTags.contains(Defaults.grantTagId)) {
                            model.startWriting(Defaults.grantTagId)
                        }
                        Divider().padding(.leading, 18)
                        TagRow(name: "Restore tag", about: "Casts everything down", written: model.writtenTags.contains(Defaults.restoreTagId)) {
                            model.startWriting(Defaults.restoreTagId)
                        }
                    }
                } else {
                    Mark(glyph: Glyphs.tag, done: false)
                }
            } actions: {
                if !model.nfcAvailable {
                    Text("This phone can't write tags. Tags written by geryon on another phone, iPhone or Android, work here too.")
                        .font(DayType.small).foregroundStyle(Daybreak.muted).multilineTextAlignment(.center).padding(.bottom, 12)
                }
                DayButton(title: "Continue", prominent: both || !model.nfcAvailable) { next() }
                if !both && model.nfcAvailable {
                    Text("You can write them later, in the wards.").font(DayType.small).foregroundStyle(Daybreak.muted).padding(.top, 10)
                }
            }

        case .castDown:
            Page(
                title: "Cast them down",
                text: "Each goes to its own circle. From now on, only the unlock tag and the prayer let one up, and only for a while."
            ) {
                HeldGrid(things: model.held.things)
            } actions: {
                DayButton(title: "Cast them down", prominent: true) { model.finishSetup() }
            }
        }
    }

    private func next() { withAnimation(.easeInOut(duration: 0.35)) { model.setupNext() } }

    private func choose() {
        #if targetEnvironment(simulator)
        // The simulator has no apps to pick: stand-ins from the catalogue show what it would look like.
        model.chooseStandIns()
        #else
        selection = model.held.selection
        picking = true
        #endif
    }
}

/// One page of setup: a picture, a title, a few words, and what to do, at the bottom.
private struct Page<Picture: View, Actions: View>: View {
    var title: String
    var text: String
    @ViewBuilder var picture: Picture
    @ViewBuilder var actions: Actions

    var body: some View {
        VStack(spacing: 0) {
            Spacer(minLength: 0)
            picture.frame(maxWidth: .infinity)
            Spacer(minLength: 16)
            Text(title)
                .font(DayType.serif(30))
                .foregroundStyle(Daybreak.ink)
                .multilineTextAlignment(.center)
            Text(text)
                .font(DayType.body)
                .foregroundStyle(Daybreak.muted)
                .multilineTextAlignment(.center)
                .lineSpacing(3)
                .padding(.top, 12)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 24)
            VStack(spacing: 0) { actions }
        }
        .padding(.horizontal, 28)
        .padding(.bottom, 20)
    }
}

/// Where setup has got to: a dot for each step, the current one long and gold.
private struct StepDots: View {
    var step: SetupStep
    var body: some View {
        HStack(spacing: 6) {
            ForEach(SetupStep.allCases, id: \.self) { s in
                Capsule()
                    .fill(s == step ? Daybreak.gold : Daybreak.gold.opacity(s.rawValue < step.rawValue ? 0.55 : 0.2))
                    .frame(width: s == step ? 22 : 7, height: 7)
            }
        }
        .animation(.spring(response: 0.4, dampingFraction: 0.8), value: step)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Step \(step.rawValue + 1) of \(SetupStep.allCases.count)")
    }
}

/// A page's picture when it has nothing better: one symbol on a tile, ringed in gold when done.
private struct Mark: View {
    var glyph: Glyph
    var done: Bool
    var body: some View {
        RoundedRectangle(cornerRadius: 34, style: .continuous)
            .fill(LinearGradient(colors: [.white, Color(hex: 0xFBF0D4)], startPoint: .top, endPoint: .bottom))
            .overlay(RoundedRectangle(cornerRadius: 34, style: .continuous).strokeBorder(Daybreak.gold.opacity(done ? 0.9 : 0.3), lineWidth: done ? 2 : 1))
            .overlay(GlyphView(glyph: glyph, size: 52, color: Color(hex: 0x6E4B0C)))
            .frame(width: 112, height: 112)
            .shadow(color: Color(hex: 0x825A0F, alpha: 0.22), radius: 10, y: 4)
            .animation(.easeInOut, value: done)
    }
}

/// What has been picked, as their icons.
struct HeldGrid: View {
    var things: [HeldThing]
    var limit = 15

    var body: some View {
        let shown = things.prefix(limit)
        VStack(spacing: 12) {
            LazyVGrid(columns: Array(repeating: GridItem(.fixed(48), spacing: 14), count: 5), spacing: 14) {
                ForEach(shown) { thing in HeldIcon(thing: thing, size: 44) }
            }
            Text(things.count == 1 ? "1 held" : things.count > limit ? "\(things.count) held, \(things.count - limit) more not shown" : "\(things.count) held")
                .font(DayType.small)
                .foregroundStyle(Daybreak.muted)
        }
    }
}

/// A tick and a few words: this is done.
private struct Done: View {
    var text: String
    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "checkmark").font(.system(size: 14, weight: .semibold)).foregroundStyle(Daybreak.gold)
            Text(text).font(DayType.small).foregroundStyle(Daybreak.muted)
        }
        .padding(.bottom, 14)
    }
}

/// A lesser daybreak action: words only.
struct QuietDayButton: View {
    var title: String
    var action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(title).font(DayType.label).foregroundStyle(Daybreak.bronze)
                .frame(maxWidth: .infinity, minHeight: 48)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .padding(.top, 6)
    }
}

/// A tag: what it does, and either Write or a tick for written (tapping writes it again).
struct TagRow: View {
    var name: String
    var about: String
    var written: Bool
    var onWrite: () -> Void

    var body: some View {
        Button(action: onWrite) {
            HStack(spacing: 14) {
                GlyphView(glyph: Glyphs.tag, size: 24, color: Daybreak.bronze)
                VStack(alignment: .leading, spacing: 2) {
                    Text(name).font(DayType.title).foregroundStyle(Daybreak.ink)
                    Text(about).font(DayType.small).foregroundStyle(Daybreak.muted)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if written {
                    HStack(spacing: 6) {
                        Image(systemName: "checkmark").font(.system(size: 13, weight: .semibold)).foregroundStyle(Daybreak.gold)
                        Text("Written").font(DayType.label).foregroundStyle(Daybreak.muted)
                    }
                } else {
                    Text("Write").font(DayType.label).foregroundStyle(Daybreak.bronze)
                }
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 14)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityHint(written ? "Written. Write it again" : "Write it")
    }
}
