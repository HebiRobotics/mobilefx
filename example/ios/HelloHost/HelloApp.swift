import SwiftUI
import Hello

// Shows what the Java code in Hello.xcframework reports about itself and the phone
@main
struct HelloApp: App {
    var body: some Scene {
        WindowGroup {
            ScrollView {
                Text(text)
                    .font(.body.monospaced())
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding()
            }
        }
    }
}

// Asked once and also printed, which is what devicectl --console shows of a phone
private let text: String = {
    let text = hello()
    print(text)
    fflush(stdout)
    return text
}()

// One isolate for the life of the app, created on the first call
private let thread = startMobilePlatform()

private func hello() -> String {
    guard let thread else {
        return "the isolate did not start"
    }
    guard let string = hello_string(thread) else {
        return "hello_string returned nothing"
    }
    defer { hello_free(thread, string) }
    return String(cString: string)
}

// mobile-platform/ios/MobileHost.swift
private func startMobilePlatform() -> OpaquePointer? {
    var thread: OpaquePointer?
    var code = graal_create_isolate(nil, nil, &thread)
    if code != 0 {
        // iOS caps a process's virtual address space unless the app has the extended addressing entitlement
        var params = graal_create_isolate_params_t()
        params.version = 5
        params.reserved_address_space_size = 2 << 30
        code = graal_create_isolate(&params, nil, &thread)
    }
    guard code == 0, let thread else {
        NSLog("graal_create_isolate failed with \(code)")
        return nil
    }

    let tmp = strdup(NSTemporaryDirectory())
    let files = strdup(NSSearchPathForDirectoriesInDomains(.libraryDirectory, .userDomainMask, true)[0])
    let cache = strdup(NSSearchPathForDirectoriesInDomains(.cachesDirectory, .userDomainMask, true)[0])
    let frameworks = strdup(Bundle.main.privateFrameworksPath ?? Bundle.main.bundlePath)
    mobile_platform_init(thread, tmp, files, cache, frameworks)
    [tmp, files, cache, frameworks].forEach { free($0) }

    // The ints of MobilePlatform in the image, on the main thread that owns the isolate thread
    let states: [(Notification.Name, Int32)] = [
        (UIApplication.didBecomeActiveNotification, 0),
        (UIApplication.willResignActiveNotification, 1),
        (UIApplication.didEnterBackgroundNotification, 2),
    ]
    for (name, state) in states {
        NotificationCenter.default.addObserver(forName: name, object: nil, queue: .main) { _ in
            mobile_platform_app_state(thread, state)
        }
    }
    return thread
}
