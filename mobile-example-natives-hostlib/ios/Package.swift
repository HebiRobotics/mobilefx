// swift-tools-version:5.9
import PackageDescription

// The iOS natives of HostLibStub as a framework the app embeds, which the image loads at run time.
// mobile-example-hello/ios/build-xcframework.sh copies jni.h and jni_md.h from the JDK into Sources/mobile_stub_hostlib/jni.
let package = Package(
    name: "mobile_stub_hostlib",
    platforms: [.iOS(.v15)],
    products: [
        .library(name: "mobile_stub_hostlib", type: .dynamic, targets: ["mobile_stub_hostlib"]),
    ],
    targets: [
        .target(
            name: "mobile_stub_hostlib",
            linkerSettings: [.linkedFramework("UIKit")]
        ),
    ]
)
