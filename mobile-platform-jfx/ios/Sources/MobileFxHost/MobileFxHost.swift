import UIKit

/// Runs a JavaFX application of a native-image built framework as the whole app. The app's main.swift is
///
///     import MobileFxHost
///     MobileFxHost.run(application: "com.example.MyApplication")
///
/// and its Info.plist needs a scene manifest (INFOPLIST_KEY_UIApplicationSceneManifest_Generation = YES).
/// The entry points are found by name in the frameworks the app embeds, so the host fits every image
/// that contains mobile-platform-jfx.
public enum MobileFxHost {

    /// - Parameter application: dotted name of the javafx.application.Application subclass
    public static func run(application: String) -> Never {
        applicationClass = application
        exit(UIApplicationMain(CommandLine.argc, CommandLine.unsafeArgv, nil, NSStringFromClass(AppDelegate.self)))
    }

    fileprivate static var applicationClass = ""
    fileprivate static var started = false

    // Glass creates its window in the first connected scene, so JavaFX starts once that exists
    fileprivate static func start() {
        if started {
            return
        }
        started = true

        let createIsolate: CreateIsolate = symbol("graal_create_isolate")
        var isolate: OpaquePointer?
        var mainThread: OpaquePointer?
        let code = createIsolate(nil, &isolate, &mainThread)
        guard code == 0, let isolate, let mainThread else {
            NSLog("MobileFxHost: graal_create_isolate failed with \(code)")
            return
        }

        let initPlatform: InitPlatform = symbol("mobile_platform_init")
        let tmp = strdup(NSTemporaryDirectory())
        let files = strdup(NSSearchPathForDirectoriesInDomains(.libraryDirectory, .userDomainMask, true)[0])
        let cache = strdup(NSSearchPathForDirectoriesInDomains(.cachesDirectory, .userDomainMask, true)[0])
        let frameworks = strdup(Bundle.main.privateFrameworksPath ?? Bundle.main.bundlePath)
        initPlatform(mainThread, tmp, files, cache, frameworks)
        [tmp, files, cache, frameworks].forEach { free($0) }

        // The ints of MobilePlatform in the image, on the main thread that owns mainThread
        let appState: AppState = symbol("mobile_platform_app_state")
        let states: [(Notification.Name, Int32)] = [
            (UIApplication.didBecomeActiveNotification, 0),
            (UIApplication.willResignActiveNotification, 1),
            (UIApplication.didEnterBackgroundNotification, 2),
        ]
        for (name, state) in states {
            NotificationCenter.default.addObserver(forName: name, object: nil, queue: .main) { _ in
                appState(mainThread, state)
            }
        }

        // Application.launch blocks until the application exits, and JavaFX runs its code on the main thread
        let attachThread: AttachThread = symbol("graal_attach_thread")
        let launch: Launch = symbol("mobile_jfx_launch")
        let launcher = Thread {
            var thread: OpaquePointer?
            let code = attachThread(isolate, &thread)
            guard code == 0, let thread else {
                NSLog("MobileFxHost: graal_attach_thread failed with \(code)")
                return
            }
            applicationClass.withCString { name in
                launch(thread, UnsafeMutablePointer(mutating: name))
            }
        }
        launcher.name = "JavaFX launcher"
        launcher.stackSize = 8 << 20
        launcher.start()
    }

    // An entry point of the image, which is loaded with the app
    private static func symbol<T>(_ name: String) -> T {
        let rtldDefault = UnsafeMutableRawPointer(bitPattern: -2)
        guard let address = dlsym(rtldDefault, name) else {
            fatalError("MobileFxHost: no \(name) in the app, embed the framework of an image that contains mobile-platform-jfx")
        }
        return unsafeBitCast(address, to: T.self)
    }

    private typealias CreateIsolate = @convention(c) (UnsafeRawPointer?, UnsafeMutablePointer<OpaquePointer?>?, UnsafeMutablePointer<OpaquePointer?>?) -> Int32
    private typealias AttachThread = @convention(c) (OpaquePointer?, UnsafeMutablePointer<OpaquePointer?>?) -> Int32
    private typealias InitPlatform = @convention(c) (OpaquePointer?, UnsafeMutablePointer<CChar>?, UnsafeMutablePointer<CChar>?, UnsafeMutablePointer<CChar>?, UnsafeMutablePointer<CChar>?) -> Void
    private typealias AppState = @convention(c) (OpaquePointer?, Int32) -> Void
    private typealias Launch = @convention(c) (OpaquePointer?, UnsafeMutablePointer<CChar>?) -> Void

}

final class AppDelegate: UIResponder, UIApplicationDelegate {

    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession,
                     options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let configuration = UISceneConfiguration(name: nil, sessionRole: session.role)
        configuration.delegateClass = SceneDelegate.self
        return configuration
    }

}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {

    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        MobileFxHost.start()
    }

}
