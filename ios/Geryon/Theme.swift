import SwiftUI

/// The look of the whole app: a page of engravings. Black ink on old paper, with red rubrics.
/// The same colours and type as Android's ui/Theme.kt.
enum Engraved {
    static let paper = Color(hex: 0xDDD6C6)
    /// A slightly worn patch of the page.
    static let worn = Color(hex: 0xD3CBB8)
    static let ink = Color(hex: 0x17130F)
    static let faded = Color(hex: 0x4A4238)
    static let red = Color(hex: 0x8C1710)
    static let bone = Color(hex: 0xF5EFE0)
    /// The bottom of the pit.
    static let pitch = Color(hex: 0x070605)

    /// IM Fell English: type cut in the 1670s.
    static let roman = "IM_FELL_English_Roman"
    static let italic = "IM_FELL_English_Italic"
    static let smallCaps = "IM_FELL_English_SC"
}

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: alpha
        )
    }
}

/// The type scale. Fell runs small, so everything sits a size or two above the system's.
enum TextStyle {
    case displaySmall, headlineMedium, headlineSmall, titleLarge, titleMedium, titleSmall
    case bodyLarge, bodyMedium, bodySmall, labelLarge, labelMedium, labelSmall
    /// The prayer itself.
    case prayer

    var size: CGFloat {
        switch self {
        case .displaySmall: 38
        case .headlineMedium: 30
        case .headlineSmall: 26
        case .titleLarge: 26
        case .titleMedium: 22
        case .titleSmall: 20
        case .bodyLarge: 19
        case .bodyMedium: 17
        case .bodySmall: 15
        case .labelLarge: 18
        case .labelMedium: 15
        case .labelSmall: 13
        case .prayer: 38
        }
    }

    /// Small capitals, letterspaced as a printer would set them.
    var isCaps: Bool {
        switch self {
        case .displaySmall, .titleLarge, .labelLarge, .labelMedium, .labelSmall: true
        default: false
        }
    }

    var lineSpacing: CGFloat {
        switch self {
        case .prayer: 10
        case .headlineMedium, .headlineSmall, .titleMedium, .titleSmall, .bodyLarge, .bodyMedium, .bodySmall: 4
        default: 2
        }
    }

    func font(italic: Bool = false) -> Font {
        let name = isCaps ? Engraved.smallCaps : (italic ? Engraved.italic : Engraved.roman)
        return .custom(name, size: size)
    }
}

extension View {
    /// Sets the text in one of the page's styles.
    func engraved(_ style: TextStyle, italic: Bool = false, color: Color = Engraved.ink) -> some View {
        font(style.font(italic: italic))
            .tracking(style.isCaps ? style.size * 0.07 : 0)
            .lineSpacing(style.lineSpacing)
            .foregroundStyle(color)
    }
}
