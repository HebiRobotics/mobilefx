import UIKit

/// Runs a JavaFX application of a native-image built framework as the whole app. The app's main.swift is
///
///     import MobileFxHost
///     MobileFxHost.run(application: "com.example.MyApplication")
///
/// and its Info.plist needs a scene manifest (INFOPLIST_KEY_UIApplicationSceneManifest_Generation = YES),
/// one scene, the host refuses a second window.
/// Files of the document types that the Info.plist lists go to the file open listeners of MobilePlatform,
/// URLs of its custom schemes and universal links of its associated domains to the URL open listeners.
/// The entry points are found by name in the frameworks the app embeds, so the host fits every image
/// that contains mobilefx-host.
public enum MobileFxHost {

    /// - Parameter application: dotted name of the javafx.application.Application subclass
    public static func run(application: String) -> Never {
        applicationClass = application
        exit(UIApplicationMain(CommandLine.argc, CommandLine.unsafeArgv, nil, NSStringFromClass(AppDelegate.self)))
    }

    fileprivate static var applicationClass = ""
    fileprivate static var started = false
    fileprivate static weak var scene: UIScene? // the one JavaFX started in

    // Glass creates its window in the first connected scene, so JavaFX starts once that exists
    fileprivate static func start(in connected: UIScene) {
        if started {
            return
        }
        started = true
        scene = connected

        let startPlatform: IsolateThread = symbol("mobile_platform_start")
        guard startPlatform() != nil else {
            NSLog("MobileFxHost: mobile_platform_start failed")
            return
        }

        // Application.launch blocks until the application exits, and JavaFX runs its code on the main thread
        let currentThread: IsolateThread = symbol("mobile_platform_thread")
        let launch: Launch = symbol("mobile_jfx_launch")
        let launcher = Thread {
            guard let thread = currentThread() else {
                return
            }
            let status = applicationClass.withCString { name in
                launch(thread, UnsafeMutablePointer(mutating: name))
            }
            if status != 0 {
                fatalError("MobileFxHost: could not launch the JavaFX application \(applicationClass), the log has why")
            }
        }
        launcher.name = "JavaFX launcher"
        launcher.stackSize = 8 << 20
        launcher.start()
    }

    // Files another app opened this one with, which MobilePlatform's file open listeners get as copies
    fileprivate static func opened(_ contexts: Set<UIOpenURLContext>) {
        if contexts.isEmpty {
            return
        }
        let openUrl: OpenUrl = symbol("mobile_platform_open_url")
        for context in contexts {
            openUrl(context.url as NSURL, context.options.openInPlace)
        }
    }

    // A universal link, which goes to the URL open listeners of MobilePlatform as a custom scheme's URL does
    fileprivate static func continued(_ activity: NSUserActivity) {
        guard activity.activityType == NSUserActivityTypeBrowsingWeb, let url = activity.webpageURL else {
            return
        }
        let openUrl: OpenUrl = symbol("mobile_platform_open_url")
        openUrl(url as NSURL, false)
    }

    // An entry point of the image, which is loaded with the app
    private static func symbol<T>(_ name: String) -> T {
        let rtldDefault = UnsafeMutableRawPointer(bitPattern: -2)
        guard let address = dlsym(rtldDefault, name) else {
            fatalError("MobileFxHost: no \(name) in the app, embed the framework of an image that contains mobilefx-host")
        }
        return unsafeBitCast(address, to: T.self)
    }

    private typealias IsolateThread = @convention(c) () -> OpaquePointer?
    private typealias Launch = @convention(c) (OpaquePointer?, UnsafeMutablePointer<CChar>?) -> Int32
    private typealias OpenUrl = @convention(c) (NSURL, Bool) -> Void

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
        MobileFxHost.start(in: scene)
        // Glass makes one window, another scene (an iPad's New Window, or one after the first is gone) would stay black
        if MobileFxHost.scene !== scene {
            UIApplication.shared.requestSceneSessionDestruction(session, options: nil)
            return
        }
        MobileFxHost.opened(options.urlContexts)
        options.userActivities.forEach(MobileFxHost.continued)
    }

    func scene(_ scene: UIScene, openURLContexts contexts: Set<UIOpenURLContext>) {
        MobileFxHost.opened(contexts)
    }

    func scene(_ scene: UIScene, continue userActivity: NSUserActivity) {
        MobileFxHost.continued(userActivity)
    }

}
