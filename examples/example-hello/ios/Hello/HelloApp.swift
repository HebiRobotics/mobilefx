import SwiftUI
import Hello

// Shows what the Java code in Hello.framework reports about itself and the phone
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

// Read once and also printed, so devicectl --console shows it for a phone
private let text: String = {
    let text = hello()
    print(text)
    fflush(stdout)
    return text
}()

// One isolate for the life of the app, created on the main thread by the first call
private let started: Bool = {
    mobile_platform_add_start_param("-Dhello.host=HelloApp")
    return mobile_platform_start() != nil
}()

// mobile_platform_thread() returns the handle of the calling thread
private func hello() -> String {
    guard started else {
        return "the isolate did not start"
    }
    let thread = mobile_platform_thread()
    guard let string = hello_string(thread) else {
        return "hello_string returned nothing"
    }
    defer { hello_free(thread, string) }
    return String(cString: string) + "\nhost threads \(countCallers())"
}

// Calls the library from four more threads. The count includes the calling thread.
private func countCallers() -> Int32 {
    let done = DispatchGroup()
    for _ in 1...4 {
        done.enter()
        Thread.detachNewThread {
            hello_count_callers(mobile_platform_thread())
            done.leave()
        }
    }
    done.wait()
    return hello_count_callers(mobile_platform_thread())
}
