import UIKit

/// Runs a JavaFX application of a native-image built framework as the whole app. The app's main.swift is
///
///     import MobileFxHost
///     MobileFxHost.run(application: "com.example.MyApp")
///
/// The app's Info.plist needs the scene manifest of Info.plist.sample, with one scene and the delegate
/// MobileFxHost.SceneDelegate. Leave out INFOPLIST_KEY_UIApplicationSceneManifest_Generation, which would
/// replace it. UIKit restores a scene from that entry, not from the app delegate. The host refuses a second
/// window.
///
/// Files of the document types listed in the Info.plist go to the file open listeners of MobilePlatform.
/// URLs of its custom schemes and universal links of its associated domains go to the URL open listeners,
/// and the app delegate's remote notifications go to MobilePush.
///
/// The host finds the entry points by name in the embedded frameworks, so it works with every image that
/// contains mobilefx-host.
public enum MobileFxHost {

    /// - Parameter application: dotted name of the app's main class in the image
    public static func run(application: String) -> Never {
        applicationClass = application
        let delegate: AnyClass = handlesRemoteNotifications() ? RemoteNotificationAppDelegate.self : AppDelegate.self
        exit(UIApplicationMain(CommandLine.argc, CommandLine.unsafeArgv, nil, NSStringFromClass(delegate)))
    }

    fileprivate static var applicationClass = ""
    fileprivate static var launched = false
    fileprivate static weak var scene: UIScene? // the one JavaFX runs in

    // The image starts with the app, also in a launch to the background, which connects no scene or a background one
    fileprivate static func start() {
        let startPlatform: IsolateThread = symbol("mobile_platform_start")
        if startPlatform() == nil {
            fatalError("MobileFxHost: could not start the image, the log has why")
        }
    }

    // Glass creates its window in the first connected scene, so JavaFX runs in that scene, or in the next one while it
    // has not launched
    fileprivate static func connect(_ connecting: UIScene) {
        if scene != nil || launched {
            return
        }
        scene = connecting
    }

    // JavaFX draws from its launch on, and iOS allows that only in the foreground
    fileprivate static func launch() {
        if launched {
            return
        }
        launched = true

        // Application.launch blocks until the application exits, and JavaFX runs its code on the main thread
        let currentThread: IsolateThread = symbol("mobile_platform_thread")
        let launch: Launch = symbol("mobilefx_host_launch")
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

    // Files that another app opened this one with. MobilePlatform's file open listeners get them as copies
    fileprivate static func opened(_ contexts: Set<UIOpenURLContext>) {
        if contexts.isEmpty {
            return
        }
        let openUrlContexts: OpenUrlContexts = symbol("mobile_platform_open_url_contexts")
        openUrlContexts(contexts as NSSet)
    }

    // A universal link, which goes to the URL open listeners of MobilePlatform like a custom scheme's URL
    fileprivate static func continued(_ activity: NSUserActivity) {
        guard activity.activityType == NSUserActivityTypeBrowsingWeb, let url = activity.webpageURL else {
            return
        }
        let openUrl: OpenUrl = symbol("mobile_platform_open_url")
        openUrl(url as NSURL, false)
    }

    // The app delegate's remote notifications, which go to MobilePush
    fileprivate static func registeredForRemoteNotifications(_ deviceToken: Data) {
        let registered: RemoteToken = symbol("mobile_platform_did_register_for_remote_notifications")
        registered(deviceToken as NSData)
    }

    fileprivate static func failedToRegisterForRemoteNotifications(_ error: Error) {
        let failed: RemoteError = symbol("mobile_platform_did_fail_to_register_for_remote_notifications")
        failed(error as NSError)
    }

    fileprivate static func receivedRemoteNotification(_ userInfo: [AnyHashable: Any]) {
        let received: RemoteMessage = symbol("mobile_platform_did_receive_remote_notification")
        received(userInfo as NSDictionary)
    }

    // Only an image with MobilePush takes them. This is known at link time, so it is queried before UIApplicationMain
    private static func handlesRemoteNotifications() -> Bool {
        let handles: RemoteHandled = symbol("mobile_platform_handles_remote_notifications")
        return handles()
    }

    // An entry point of the image, which is loaded with the app
    private static func symbol<T>(_ name: String) -> T {
        let rtldDefault = UnsafeMutableRawPointer(bitPattern: -2)
        guard let address = dlsym(rtldDefault, name) else {
            fatalError("MobileFxHost: no \(name) in the app, which embeds no framework of an image that contains mobilefx-host,"
                + " or one built with a mobilefx-platform older than this package")
        }
        return unsafeBitCast(address, to: T.self)
    }

    private typealias IsolateThread = @convention(c) () -> OpaquePointer?
    private typealias Launch = @convention(c) (OpaquePointer?, UnsafeMutablePointer<CChar>?) -> Int32
    private typealias OpenUrl = @convention(c) (NSURL, Bool) -> Void
    private typealias OpenUrlContexts = @convention(c) (NSSet) -> Void
    private typealias RemoteToken = @convention(c) (NSData) -> Void
    private typealias RemoteError = @convention(c) (NSError) -> Void
    private typealias RemoteMessage = @convention(c) (NSDictionary) -> Void
    private typealias RemoteHandled = @convention(c) () -> Bool

}

class AppDelegate: UIResponder, UIApplicationDelegate {

    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        MobileFxHost.start()
        return true
    }

}

// UIKit warns at every launch about a missing remote-notification background mode in a delegate with these methods
final class RemoteNotificationAppDelegate: AppDelegate {

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        MobileFxHost.registeredForRemoteNotifications(deviceToken)
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        MobileFxHost.failedToRegisterForRemoteNotifications(error)
    }

    // The image runs nothing in the background for a push message yet
    func application(_ application: UIApplication, didReceiveRemoteNotification userInfo: [AnyHashable: Any],
                     fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void) {
        MobileFxHost.receivedRemoteNotification(userInfo)
        completionHandler(.noData)
    }

}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {

    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        // Glass puts its window into the scene of the first window it finds. Without one it makes a window that no
        // scene shows
        if MobileFxHost.scene == nil, let windowScene = scene as? UIWindowScene {
            let window = UIWindow(windowScene: windowScene)
            window.rootViewController = UIViewController()
            window.makeKeyAndVisible()
            self.window = window
        }
        MobileFxHost.connect(scene)
        // Glass makes one window, so another scene (an iPad's New Window, or one after the first is gone) would stay
        // black
        if MobileFxHost.scene !== scene {
            UIApplication.shared.requestSceneSessionDestruction(session, options: nil)
            return
        }
        MobileFxHost.opened(options.urlContexts)
        options.userActivities.forEach(MobileFxHost.continued)
    }

    func sceneWillEnterForeground(_ scene: UIScene) {
        if MobileFxHost.scene === scene {
            MobileFxHost.launch()
        }
    }

    func scene(_ scene: UIScene, openURLContexts contexts: Set<UIOpenURLContext>) {
        MobileFxHost.opened(contexts)
    }

    func scene(_ scene: UIScene, continue userActivity: NSUserActivity) {
        MobileFxHost.continued(userActivity)
    }

}
