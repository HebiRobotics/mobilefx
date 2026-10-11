// Snippet for an iOS host, not compiled here: creates the isolate of a native-image built framework
// and hands over the app's directories. Add the import of that framework's module (its generated
// header declares the functions) and call it once on the main thread.
import Foundation
import UIKit

func startMobilePlatform() -> OpaquePointer? {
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
