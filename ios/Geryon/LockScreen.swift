import SwiftUI
import UIKit

/// The stone and the cross as a picture the size of this phone's screen, for its lock screen.
/// Android sets it as the wallpaper itself (ui/Wallpaper.kt); iOS doesn't let an app do that, so
/// the wards page offers it to save, and it is set from Photos.
enum LockScreenPicture {
    /// The picture, at the screen's own pixels.
    @MainActor
    static func render() -> UIImage? {
        let screen = UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.screen }.first
        let size = screen?.bounds.size ?? CGSize(width: 393, height: 852)
        let renderer = ImageRenderer(content: Drawing().frame(width: size.width, height: size.height))
        renderer.scale = screen?.scale ?? 3
        renderer.isOpaque = true
        return renderer.uiImage
    }

    /// The stone, with the cross in the middle: below the lock screen's clock, above its buttons.
    private struct Drawing: View {
        var body: some View {
            Canvas { context, size in
                context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(Daybreak.page))
                let disc = min(size.width * 0.5, 210)
                drawCross(context, at: CGPoint(x: size.width / 2, y: size.height * 0.49), disc: disc)
            }
        }
    }
}
