// swift-tools-version:5.9
import PackageDescription

// The iOS host of a JavaFX application in a native-image built framework, linked into the app.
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
