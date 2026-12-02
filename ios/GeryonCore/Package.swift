// swift-tools-version:5.9
import PackageDescription

// The rule engine and other pure logic, shared by the app and its Screen Time extensions.
// Nothing here imports UIKit or the Screen Time frameworks, so `swift test` runs it on the Mac.
let package = Package(
    name: "GeryonCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "GeryonCore", targets: ["GeryonCore"])],
    targets: [
        .target(name: "GeryonCore", resources: [.copy("catalog.json")]),
        .testTarget(name: "GeryonCoreTests", dependencies: ["GeryonCore"]),
    ]
)
