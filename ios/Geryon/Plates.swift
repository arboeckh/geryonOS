import SwiftUI
import UIKit

/// A pushed page's heading: back on the left, small capitals in the middle, the ornament under.
struct PageHeader: View {
    var title: String
    var onBack: () -> Void
    var color: Color = Engraved.ink

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                Text(title)
                    .engraved(.titleLarge, color: color)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 56)
                HStack {
                    Button(action: onBack) {
                        Image(systemName: "arrow.left")
                            .font(.system(size: 20, weight: .regular))
                            .foregroundStyle(color)
                            .frame(width: 48, height: 48)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("Back")
                    Spacer()
                }
            }
            .frame(minHeight: 60)
            OrnamentRule(color: color).frame(maxWidth: 260)
        }
    }
}

/// The main thing to do: a block of ink with a hairline struck round it, which gives a little
/// under the thumb.
struct InkButton: View {
    var text: String
    var color: Color = Engraved.ink
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(text)
                .engraved(.labelLarge, color: Engraved.bone)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, minHeight: 54)
                .padding(.horizontal, 22)
                .background {
                    ZStack {
                        Rectangle().fill(color)
                        Rectangle().strokeBorder(Engraved.bone.opacity(0.55), lineWidth: 0.75).padding(4)
                    }
                }
        }
        .buttonStyle(PressStyle(scale: 0.97))
    }
}

/// A lesser action: just the words, in small capitals.
struct QuietButton: View {
    var text: String
    var color: Color = Engraved.faded
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(text)
                .engraved(.labelMedium, color: color)
                .frame(minHeight: 48)
                .padding(.horizontal, 16)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// Gives a little under the thumb, with no highlight.
struct PressStyle: ButtonStyle {
    var scale: CGFloat = 0.86
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? scale : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.55), value: configuration.isPressed)
    }
}

/// What the hand feels.
enum Haptics {
    static func tick() { UIImpactFeedbackGenerator(style: .light).impactOccurred(intensity: 0.6) }
    static func click() { UIImpactFeedbackGenerator(style: .medium).impactOccurred() }
    static func confirm() { UINotificationFeedbackGenerator().notificationOccurred(.success) }
}
