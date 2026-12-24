import UIKit

/// Runs a JavaFX application as the whole app. The application is in a framework built by native-image. The main.swift
/// of the app is
///
///     import MobileFxHost
///     MobileFxHost.run(application: "com.example.MyApp")
///
/// The Info.plist of the app needs the scene manifest from Info.plist.sample, with one scene and the delegate
/// MobileFxHost.SceneDelegate. UIKit restores a scene from this manifest, not from the app delegate. Don't set
/// INFOPLIST_KEY_UIApplicationSceneManifest_Generation, because it would replace the manifest. The host refuses
/// a second window.
///
/// The host forwards what the app receives from the system:
/// - files of the document types in the Info.plist, to the file open listeners of MobilePlatform
/// - URLs with the custom schemes of the app and universal links of its associated domains, to the URL open
///   listeners of MobilePlatform
/// - remote notifications, to MobilePush
///
/// The host finds the entry points by name in the embedded frameworks, so it works with every image that
/// contains mobilefx-host.
public enum MobileFxHost {

    /// - Parameter application: dotted name of the main class in the image
    public static func run(application: String) -> Never {
        applicationClass = application
        let delegate: AnyClass = handlesRemoteNotifications() ? RemoteNotificationAppDelegate.self : AppDelegate.self
        exit(UIApplicationMain(CommandLine.argc, CommandLine.unsafeArgv, nil, NSStringFromClass(delegate)))
    }

    fileprivate static var applicationClass = ""
    fileprivate static var launched = false
    fileprivate static weak var scene: UIScene? // the scene that JavaFX runs in

    // The image starts with the app. A launch into the background also starts it, even if no scene connects.
    fileprivate static func start() {
        let startPlatform: IsolateThread = symbol("mobile_platform_start")
        if startPlatform() == nil {
            fatalError("MobileFxHost: could not start the image, the log has why")
        }
    }

    // Glass creates its window in the first connected scene, so JavaFX runs in that scene. If the scene is gone before
    // JavaFX launches, the next scene is used.
    fileprivate static func useSceneIfFirst(_ connecting: UIScene) {
        if scene != nil || launched {
            return
        }
        scene = connecting
    }

    // JavaFX starts to draw when it launches, and iOS only allows that in the foreground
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

    // Files that another app opened with this app. The file open listeners of MobilePlatform get them as copies.
    fileprivate static func forwardOpenUrlContexts(_ contexts: Set<UIOpenURLContext>) {
        if contexts.isEmpty {
            return
        }
        let openUrlContexts: OpenUrlContexts = symbol("mobile_platform_handle_open_url_contexts")
        openUrlContexts(contexts as NSSet)
    }

    // A universal link, which goes to the URL open listeners of MobilePlatform like the URL of a custom scheme
    fileprivate static func forwardUniversalLink(_ activity: NSUserActivity) {
        guard activity.activityType == NSUserActivityTypeBrowsingWeb, let url = activity.webpageURL else {
            return
        }
        let openUrl: OpenUrl = symbol("mobile_platform_handle_open_url")
        openUrl(url as NSURL, false)
    }

    // The next three methods pass the remote notifications of the app delegate to MobilePush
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

    // Only an image with MobilePush handles remote notifications. This is fixed when the image is linked, so it can be
    // queried before UIApplicationMain.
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

// Only for apps with MobilePush. If a delegate has these methods, UIKit warns at every launch about a missing
// remote-notification background mode.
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
        // Glass puts its window into the scene of the first window that it finds. Without any window, the Glass window
        // is not part of a scene and stays invisible.
        if MobileFxHost.scene == nil, let windowScene = scene as? UIWindowScene {
            let window = UIWindow(windowScene: windowScene)
            window.rootViewController = UIViewController()
            window.makeKeyAndVisible()
            self.window = window
        }
        MobileFxHost.useSceneIfFirst(scene)
        // Glass only creates one window, so any other scene would stay black. This happens for New Window on an iPad,
        // or for a scene that connects after the first one is gone.
        if MobileFxHost.scene !== scene {
            UIApplication.shared.requestSceneSessionDestruction(session, options: nil)
            return
        }
        MobileFxHost.forwardOpenUrlContexts(options.urlContexts)
        options.userActivities.forEach(MobileFxHost.forwardUniversalLink)
    }

    func sceneWillEnterForeground(_ scene: UIScene) {
        if MobileFxHost.scene === scene {
            MobileFxHost.launch()
        }
    }

    func scene(_ scene: UIScene, openURLContexts contexts: Set<UIOpenURLContext>) {
        MobileFxHost.forwardOpenUrlContexts(contexts)
    }

    func scene(_ scene: UIScene, continue userActivity: NSUserActivity) {
        MobileFxHost.forwardUniversalLink(userActivity)
    }

}
