import SwiftUI

/// What a hardware key screen is for.
enum KeyPurpose {
    case set, release, open
}

/// The hardware key, its PIN typed first: to make it the one needed, to stop needing it (only the
/// key that was set can), or to open the way down. An iPhone reads NFC only in its own sheet, which
/// covers the keyboard, so the PIN is typed here and the sheet opens after, from the button.
struct HardwareKeyScreen: View {
    var purpose: KeyPurpose
    /// Setting: the first tap made the credential, and the key is to be held once more to check it.
    var confirming: Bool
    @Binding var pin: String
    var nfcAvailable: Bool
    var done: Bool
    var error: String?
    var onHold: () -> Void
    var onBack: () -> Void

    @FocusState private var typing: Bool
    @State private var start = Date()
    @State private var lit: Double = 0

    var body: some View {
        // While checking, the PIN typed for the first tap is still there; ask again only if it was spent.
        let asksPin = !done && !(confirming && !pin.isEmpty)
        // While the keyboard is up there is less room: the rings make way for the words and the field.
        let ring: CGFloat = typing ? 110 : 240
        VStack(spacing: 0) {
            DayHeader(title: "Hardware key", onBack: onBack)
            Spacer(minLength: 8)
            ZStack {
                TimelineView(.animation) { timeline in
                    let t = timeline.date.timeIntervalSince(start)
                    Canvas { context, size in
                        guard nfcAvailable else { return }
                        let r = min(size.width, size.height) / 2
                        let c = CGPoint(x: size.width / 2, y: size.height / 2)
                        for i in 0..<4 {
                            let p = (t / 2.6 + Double(i) / 4).truncatingRemainder(dividingBy: 1)
                            let rad = r * mix(0.3, 1, easeOut(p, 2))
                            let circle = Path(ellipseIn: CGRect(x: c.x - rad, y: c.y - rad, width: rad * 2, height: rad * 2))
                            context.stroke(circle, with: .color(Daybreak.gold.opacity(0.8 * (1 - p) * (1 - lit))), lineWidth: mix(2, 0.5, p))
                        }
                    }
                }
                Cross(disc: (84 + 36 * lit) * ring / 240)
            }
            .frame(width: ring, height: ring)
            .animation(.easeInOut(duration: 0.25), value: typing)
            Spacer().frame(height: 24)
            Text(heading)
                .font(DayType.headline)
                .foregroundStyle(nfcAvailable ? Daybreak.ink : Daybreak.alarm)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            Spacer().frame(height: 8)
            Text(error ?? about)
                .font(DayType.body)
                .foregroundStyle(error != nil ? Daybreak.alarm : Daybreak.muted)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)

            if nfcAvailable && !done {
                if asksPin {
                    SecureField("", text: $pin, prompt: Text("The key's PIN").foregroundStyle(Daybreak.muted))
                        .font(DayType.sans(17, .medium))
                        .foregroundStyle(Daybreak.ink)
                        .multilineTextAlignment(.center)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .submitLabel(.done)
                        .focused($typing)
                        .onSubmit { typing = false }
                        .onChange(of: pin) { _, typed in if typed.count > 63 { pin = String(typed.prefix(63)) } }
                        .frame(maxWidth: 280, minHeight: 52)
                        .padding(.horizontal, 20)
                        .background(Daybreak.card, in: Capsule())
                        .overlay(Capsule().strokeBorder(Daybreak.hairline, lineWidth: 1))
                        .accessibilityLabel("The key's PIN")
                        .padding(.top, 20)
                }
                DayButton(title: confirming ? "Hold it once more" : "Hold the key to the phone", glyph: Glyphs.tag, prominent: true) {
                    typing = false
                    onHold()
                }
                .frame(maxWidth: 320)
                .padding(.top, 16)
            }
            Spacer()
            Spacer()
        }
        .padding(.horizontal, 20)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Daybreak.morning.ignoresSafeArea())
        .onChange(of: done) { _, isDone in
            guard isDone else { return }
            withAnimation(.easeInOut(duration: 0.6)) { lit = 1 }
            Haptics.confirm()
            Task {
                try? await Task.sleep(for: .milliseconds(1_700))
                onBack()
            }
        }
    }

    private var heading: String {
        if done { return purpose == .release ? "The key is released." : "The key is set." }
        if !nfcAvailable { return "This phone can't read a hardware key" }
        if confirming { return "Hold the key to the phone once more" }
        return purpose == .open ? "Hold the key to the phone again" : "Type its PIN, then hold the key"
    }

    private var about: String {
        switch purpose {
        case .set:
            if done { return "Only this key, with its PIN, opens the way down now." }
            if confirming { return "To see it answer with its PIN. Only then is it set." }
            return "From then on only this key, with its PIN, opens the way down, not the unlock tag, and only it can undo that."
        case .release:
            if done { return "The unlock tag opens the way down again." }
            return "Only the key that was set, with its PIN, can stop it being needed."
        case .open:
            return "Type its PIN first. Then the way down opens."
        }
    }
}
