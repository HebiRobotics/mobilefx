// swift-tools-version:5.9
import PackageDescription

// The iOS host for a JavaFX application in a framework built by native-image. It is linked into the app.
let package = Package(
    name: "MobileFxHost",
    platforms: [.iOS(.v15)],
    products: [
        .library(name: "MobileFxHost", targets: ["MobileFxHost"]),
    ],
    targets: [
        .target(name: "MobileFxHost"),
    ]
)
