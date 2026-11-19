# graalvm-mobile-platform

An OS integration layer for Java code that GraalVM native-image builds into a shared library for Android and iOS. The library itself comes from jdk-mobile-libs, which supplies the JDK parts for both targets. This repository adds what an app needs next: a host that starts the library and tells it where it may write, and a way for optional modules to bring native code that talks to the operating system.

This is a try-out, not a release. It shows modules that bring native code for OS services, and that a JavaFX app is one more module on the same base. The first example has run on a Galaxy S20, the iOS simulator and an iPhone 14 Pro.

## What is in here

`mobile-platform` is the base every module needs. Its Java part holds the directories the host hands over, the app state, and the device with its screen, orientation and dark appearance, and it contains MobileLinkFeature, which compiles the native sources under `META-INF/mobile/native/` of every jar on the class path into the image, and MobilePackageFeature, which reads what a jar carries under `META-INF/mobile` and writes the Android library an app depends on. Its Android part is the class `MobileHost`, whose `start` loads the library, creates the isolate and passes the app's directories. An iOS host calls `mobile_platform_start()`, which does the same from inside the library.

`examples/example-hello` is a hello app on `mobile-platform`. Its own JNI glue in `examples/example-hello/src/main/resources/META-INF/mobile/native/android` goes into the image the same way as a module's natives.

`mobilefx-host` adds what a JavaFX app needs and a library without a user interface does not. Its Java part sets up glass for the phone and runs the `main` of the app's main class, the image's (`mainClass` next to `imageName` in its pom), which MobileLinkFeature keeps in the image for the host to launch by name. `MobileApplication` is the app on top of it, with the theme wired to the phone and `MobileFxLauncher.launch` as its main. Its Android part is the class `FxActivity`, which owns the surface JavaFX renders into and forwards touches. The base modules stay free of JavaFX. Two developer switches are read as system properties: `-Dmobilefx.frameCounter=true` turns on the frame counter of `MobileFx` before its first use, and `-Dmobilefx.screenReader=true` keeps the screen reader tree going without a reader, for an element check.

`examples/example-hellofx` is the smallest MobileFX app: one `MobileApplication` with a label and a button that counts its taps, in the theme of the phone it runs on, and the Android and iOS projects that host it.

`mobile-network` is the first module for an OS service. Its C and Objective-C sources are in the jar under `META-INF/mobile/native/`, and the app's library ends up containing them, compiled when the app builds its image. Everything else it needs is in its jar under `META-INF/mobile/<os>/`, described below: the class with the Android API calls, the permissions and an `Info.plist` entry. `MobileNetwork` takes and releases Android's WiFi multicast lock, without which some phones drop multicast and broadcast packets, and sets a UDP socket's receive buffer, which the JDK caps at 64 KB on iOS. For that buffer the iOS image reads the socket's descriptor from the JDK's own classes through a substitution. Where it finds none the JDK's buffer stays. The module enables the `http` and `https` URL protocols with reachability metadata that registers their handlers `sun.net.www.protocol.http.Handler` and `sun.net.www.protocol.https.Handler` for reflection, without which `HttpURLConnection` and JavaFX `Image(url)` fail on https with "URL protocol https is supported but not enabled", while `java.net.http.HttpClient` works anyway. An app without `mobile-network` registers the two handlers in its own metadata. The image holds the trust store of the JDK that built it, and the system's certificate store, with user-installed CAs, device management profiles and updates, is never consulted. The module brings the `INTERNET` and `CHANGE_WIFI_MULTICAST_STATE` permissions and the local network usage description.

`mobile-sensors` has the motion sensors: accelerometer, linear acceleration, gyroscope, magnetometer, orientation and pressure, each started with its own rate. The image pulls the samples from the OS in batches, so a sample allocates nothing and does not pass through Dalvik. An app that consumes them at a high rate starts the sensors with `MobileSensors.start(sensor, rateHz)` and reads the batches on its own thread with `MobileSensors.read(samples, timeoutNanos)` into a `SensorSamples` it keeps, which waits for the next ones the way the natives do. Otherwise `MobileSensors.start(sensor, rateHz, listener)` has a thread of the module call the listener with the values and the OS's timestamp. The natives have one queue, so the sensors run in one of the two ways at a time. On Android the natives read the NDK's sensor queue. On iOS CoreMotion's handlers write into a buffer that the thread reads, and one device motion update serves the accelerometer, linear acceleration, gyroscope and orientation, so those four share a rate. The pressure needs the Motion and Fitness permission there, which `requestPermission` asks for.

`examples/example-services` is a JavaFX app with a page per service module, built and hosted like `example-hellofx`. Its first page, Host, has a check for each call of `mobilefx-host` and of the base that needs a phone: touches, a permission, the keyboard, the safe area, the dark bars, the landscape lock, keeping the screen on, the battery, haptics and the files other apps open with it. Its Android app has no code of its own.

`mobilefx-controls` is a JavaFX library with the look and motion of both platforms, which also runs on the desktop JVM. `MobileTheme.install()` makes the iOS or Android stylesheet the user-agent stylesheet of the whole application, so plain JavaFX controls follow it without app code, and its appearance (system, light or dark) becomes each scene's color scheme, its animations (system, full, reduced, cross-fade or off) the scene's reduced motion. On the phones an app passes `MobileFx.darkProperty()` to `MobileTheme.Host.setSystemDark` and `MobileFx.reducedMotionProperty()` to `MobileTheme.Host.setSystemReducedMotion`, since glass reports no preferences there. Its own controls (shell with tabs, pages and sheets, top bar, rows, switch, pull to refresh, ...) and the motion engine come from Scope Mobile. Its [README](mobilefx-controls/README.md) lists every control with what differs between the two platforms and a few lines of its use. `mobilefx-styles` holds the SCSS of the two stylesheets on top of AtlantaFX, and `examples/example-sampler` shows every control in both themes, the same app on the phones and in a phone-sized window on the desktop. There it runs as `us.hebi.mobilefx.sampler.Sampler` from the IDE or with `java -cp` and the module's class path, since a main class that is not an `Application` starts with JavaFX on the class path, which makes JavaFX log "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch, expected and harmless, and `mvn -Pdesktop package -pl examples/example-sampler -am` builds it into an executable for the build host, `target/Sampler`, with JavaFX linked in by `jfx-static-feature`.

These three modules build against JavaFX 27 from Maven Central unless a target profile is active. The iOS theme uses the system font, which is SF on an iPhone. For the same look on a desktop without SF, point `-Dmobilefx.sampler.fonts` or `MOBILEFX_SAMPLER_FONTS` at a directory with `SF-Pro-Text-Regular.otf` and `SF-Pro-Text-Semibold.otf` from Apple's fonts (developer.apple.com/fonts, not redistributable), and the sampler and its snapshots use them. The Android theme uses Roboto, the system font on Android, and mobilefx-controls carries a copy (SIL Open Font License) that `MobileTheme` loads on an iPhone or a desktop.

The tests run on the desktop JVM, where JavaFX has no touch input and its stock skins take other branches than on a phone, for example for when a scroll bar shows. The touch profile runs the tests of mobilefx-controls a second time with the touch properties that `mobilefx-host` sets on the phones. It is off by default because it takes about as long again:

```
mvn verify -Ptouch -pl mobilefx-styles,examples/example-sampler -am
```

## App size and memory

A JavaFX app costs about this much more than the same one-screen app written natively, Compose on Android and UIKit on iOS. Both sides were signed release builds of a label above a button that counts taps, arm64 only, measured in November 2026 on a Galaxy S20 (Android 13) and an iPhone 14 Pro (iOS 27.2), with the JavaFX app built at `-Os`.

| | Android | iOS |
|---|---:|---:|
| Download (compressed app) | +14.7 MB | +13.0 MB |
| Installed | +41.0 MB | +34.2 MB |
| RAM 10 s after launch, at rest | +129 MiB (PSS) | +168 MiB (footprint) |

Nearly all of it is the native image with JavaFX linked in, 39.6 MB for Android and 34.2 MB for iOS uncompressed. On Android, shrinking the app's Java code with R8 as a Compose app does saves another 2 MB.

## Limitations

Some of what an app may expect is not part of this library, and a few things behave differently from a native app.

There is no image loader. JavaFX's `Image` loads a URL on a thread of its own with background loading, and a requested width and height decode a large photo at the size it is shown at, which keeps the memory down. On devices the supported image formats are the built-in JavaFX loaders (PNG, JPEG, GIF and BMP), and the ImageIO and AWT fallback of the desktop is not available. A cache, in memory or in `MobilePlatform.getCacheDirectory()`, is the app's.

Forms have no validation framework. `FormField` shows a problem below its field with `setProblem`, and the app checks the text in a listener of the field's text or when the form is sent, and sets or clears the problem from there.

Right-to-left languages have not been looked at. JavaFX mirrors a scene with the node orientation right to left, but the controls of `mobilefx-controls` have not been checked that way.

The bridge to the screen reader is not complete. VoiceOver and TalkBack read the controls of the scene and act on them (see the screen reader deviations below), but they cannot scroll a list or a scroll pane on to rows beyond the screen, and a list's row does not say its place in the list.

The app runs while it is on the screen. There is no background service or background fetch. iOS suspends the app soon after the user left it, and Android may stop it.

There is no web view, since JavaFX's web module is not built for the phones. `MobilePlatform.openUrl` opens a page in the browser instead.

The text follows the system's text size, Dynamic Type on iOS and the font scale on Android, as far as it takes a `TextRole`. The layouts are checked up to iOS's xxxLarge and Android's largest setting, where they make room for the text as Compose's do: the top app bar's title takes up to two lines, the navigation rail widens and a dialog's buttons stack; at iOS's larger accessibility sizes the text grows, but not every layout follows yet.

On Android, emoji and the characters that the app's font lacks, such as Chinese or Japanese, come from Android's own fonts. An emoji made of several, such as a family, a skin tone, a flag or a keycap, is one emoji from Android 12 on and shows its parts side by side on Android 9 to 11. Scripts that join or reorder their letters, such as Arabic, Hebrew, Thai or Devanagari, are laid out by Android's own shaper from Android 12 on. On Android 9 to 11 they are drawn a character at a time, in the right order but with their letters unjoined and marks that may sit off.

`TableView` keeps JavaFX's own skin. On a phone it moves with the stock pan of a touch screen, without the fling, the bounce and the stretch that lists and scroll panes have.

## Android

The library builds on a Linux x86_64 host with Oracle GraalVM 25.5 and the Android NDK r29. `ANDROID_HOME` is an Android SDK with at least one platform, and the modules' Android classes compile against the `android.jar` of its newest one when the image is built. Run Maven from the repository root:

```
export JAVA_HOME=/path/to/graalvm-25.5
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn package -Pandroid -pl examples/example-hello -am
```

The result is the image `examples/example-hello/target/Hello.so`, named by `app.name` in the app's pom, and next to it `examples/example-hello/target/hello.aar`, an ordinary Android library that contains the image as `libhello.so`, the Android classes of all modules on the class path, a manifest with their permissions and the name of the library, and a `proguard.txt` that keeps those classes in a build with R8, since native code finds them by name. An app depends on that one file and on nothing else from this repository:

```
dependencies {
    implementation(files("../../target/hello.aar"))
}
```

The app project, its manifest and its signing stay yours. `examples/example-hello/target/AndroidManifest.xml.sample` is a manifest with the launcher activity that fits the image, to copy once and edit from there. The activity calls `MobileHost.start(this)`, which finds the library name in the manifest of the library.

Open `examples/example-hello/android` in Android Studio, or build it from the command line. The Gradle projects are Android Studio's template with the `.aar` as their dependency and `minSdk` at `android.api` of the root pom:

```
cd examples/example-hello/android
./gradlew installDebug
```

## JavaFX

A JavaFX app depends on `mobilefx-host` and writes a `MobileApplication` whose `main` calls `MobileFxLauncher.launch`, or a plain `Application` whose `main` calls `launch`, with no entry points and no registration. The Android host is a manifest entry: `FxActivity` reads the name of the app's main class from a meta-data entry, starts the library and runs its `main` on a thread of its own. `examples/example-hellofx/android/app/src/main/AndroidManifest.xml` shows them.

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

Other hosts call `mobilefx_host_launch` with the class name after the start, on a thread of their own. The call blocks for the lifetime of the application and returns nonzero when the application could not be launched, which `FxActivity` and `MobileFxHost` turn into a crash naming the class.

JavaFX comes from Maven Central as on the desktop, and the images add `jfx-mobile-libs` and `jfx-static-feature` from the jfx-static-feature repository: the static JavaFX archives and the `javafx.graphics` classes that only the mobile builds contain. They complete the Linux jars of OpenJFX for Android and the macOS jars for iOS, so Android images are built on Linux and iOS images on a Mac.
`MobileFx` has what a JavaFX app binds to, as read-only properties that change on the FX thread: the app state, the dark appearance and the orientation from the base, the safe area insets and the software keyboard with the duration and curve the system moves it with. `ServicesApp` pads its page with the safe area. `FxActivity` draws below the system bars and a display cutout on every Android version, as Android does by itself since 15, so the scene has the whole screen on both systems and the insets say where the bars are. The bars are transparent and their icons are dark unless the system is set to its dark appearance. `setBackHandler` takes Android's system back on the FX thread, over `MobilePlatform.setBackHandler` of the base, which takes it on the platform's thread: the handler says whether the app went back itself, and otherwise the app goes to the background. `MobileApplication` sets its `back(root)` as the handler, and on the desktop Escape calls it unless a focused control took the key's press. The base's `MobilePlatform.setOrientationLock`, which keeps the app to portrait, a landscape side, both sides or every orientation, `setKeepScreenOn` and `setAppearance`, for an app with its own light or dark setting, do what they say on both systems. The host also keeps the finger behind each mouse event as the system sampled it: when it went down and when it lifted, and every sample of its last tenth of a second with its own time and its place in scene px. JavaFX's events have no time, whole px on Android and one place where the system took several, so the speed of a release comes from these samples, which `MobileApplication` hands to `MobileTheme.Host.setSystemTouch` of `mobilefx-controls`. On Android `FxActivity` covers the window with the window background of its theme until JavaFX rendered its first frame, so the launch does not pass through the black of an empty surface.

Both hosts pass on what opens the app. `MobilePlatform.addFileOpenListener` gets the files that another app hands over, and `MobilePlatform.addUrlOpenListener` the URLs of the app's custom schemes and its universal links or App Links, also the one the app was started with. Declaring them stays the app's: a scheme goes into `CFBundleURLTypes` of the `Info.plist`, or into an intent filter of `FxActivity` in the manifest with the action VIEW, the categories DEFAULT and BROWSABLE and a data element with the scheme. A web domain needs the associated domains entitlement on iOS and an intent filter with `autoVerify` plus the site's `assetlinks.json` on Android. `example-services` declares the scheme `hebiservices` both ways, the iOS one in a `Partial-Info.plist`. The other way round, `MobilePlatform.openUrl` opens a URL in the browser or in whichever app the system has for it.

Android 13 and later confirms a copy to the clipboard itself, a toast "Copied to clipboard." on a Samsung S20, and iOS shows nothing, so an app shows its own "Copied" message only on older Android versions and on iOS.

The software keyboard works on the node that takes text and has the focus the way it works on a native text field: the host gives it an editor with the node's text, selection and composed text (`FxActivity`'s input connection on Android, a `UITextInput` view in the image's natives on iOS), and every state the keyboard brings the editor to is applied to the node as input method events, as a desktop input method's are. So predictions, corrections of words that were there before and compositions work, composed text is underlined, and a caret that the user moves in JavaFX moves for the keyboard. JavaFX's text controls take part by themselves, also as the editor of an editable combo box, date picker or spinner. A node with its own text model takes part with an `EditableText` in its properties under `EditableText.class`, which tells the node's text and selection, applies the keyboard's edits and says when something else changed them, and `EditableText.of` makes one from a text control that the node shows. Any other node with input method requests gets what is typed, without the keyboard knowing the text around it. A password field gets the keyboard's password mode. `InputTraits.setKeyboard` of `mobilefx-controls` gives a node another of the system's keyboards, as the digits for the spinner of the Host page of `example-services`, or none for a node that the app has its own keys for. The keyboard comes up only for a tap on the node or a tap that moved the focus to it, for the Next return key's move to the next field and for `InputTraits.showKeyboard`, as on both platforms: a focus alone, the app's `requestFocus` or JavaFX's move to the first control once the focus owner left the scene, leaves it down. `MobileApplication` passes the host's show and hide of the keyboard and the node it is up for to `MobileTheme`. This replaces the key by key input of JavaFX's own mobile ports, which on iOS also limits the keyboard to ASCII: there glass's window no longer becomes the first responder. Nor does it give up the focus of the JavaFX window when the keyboard has gone, which closed the menu that a tap had opened while the keyboard was up.

A phone redraws a scrolled page every frame, and a few things in CSS and controls leave JavaFX's fast drawing path: corners with different radii, shapes and clips, effects and opacity among them. [docs/performance.md](docs/performance.md) lists them with what to use instead, and the sampler's `SlowPathsTest` fails when a page starts drawing one of them.

## Screen reader deviations from native

The screen reader bridge of `mobilefx-host` (`AccessibleTree` and `ScreenReader`) reads the controls of the scene as UIKit does on iOS and as Compose Material 3 does on Android. Where one behavior for both platforms was simpler, or the Views-era Android one was, it reads them differently:

- On Android a settings row that is not tappable and holds one switch or checkbox is one element, "Wi-Fi, switch, on", where Compose reads a `ListItem` with a bare `Switch` as two. A settings cell on iOS is one element, and so are Compose's toggleable `ListItem` and the Views `SwitchPreference`.
- A tappable row that also holds a switch does not expose the switch, on either platform.
- On iOS a `Spinner` is one adjustable element with its value, stepped by a swipe up or down, where `UIStepper` is two buttons, Increment and Decrement, without a value. Android has no stepper.
- On Android a `Pagination` is one adjustable element, "Page, 2 of 5", as `UIPageControl` is on iOS. Compose has no page dots. It is read through JavaFX's stock `PaginationSkin`, so a `Pagination` with another skin is not read.
- On Android the title of a `TopAppBar` is a heading, as the title of a `UINavigationBar` is on iOS. Compose marks no heading.
- On Android a wheel is a `NumberPicker`, "Hour, 9", as in the Views-era pickers, where Compose's wheel is a `SeekBar`, "Select hour, 9 o'clock".
- Tabs, segments and the rows of a list do not say their place, "Tab 2 of 3", on either platform yet. UIKit has no public way to say it for a flat element, and Android needs the list or group as a node of its own, which the bridge does not have yet.
- On Android a slider has the scroll steps and its value as the state description, without Compose's `ACTION_SET_PROGRESS` and range info.
- A snackbar announces its message, as a polite live region on Android and an announcement on iOS, without Compose's dismiss action and pane title "Alert". It goes away by itself and its action button can be reached.
- On Android the drag handle of a sheet is a button, "Expand sheet" below the largest detent and "Close sheet" there, where Compose's has expand, collapse and dismiss actions. On iOS it is UIKit's "Sheet grabber" with the detent as its value, "Half screen" or "Full screen", and a double tap does the same.
- A sheet on iOS has no full-screen "dismiss popup" elements, of which UIKit puts two around it. VoiceOver's two-finger scrub closes it, and a dismiss element before the sheet would be the first one a swipe reaches.
- On iOS the weekday headers of a calendar are seven elements, as in Compose, where `UICalendarView` has none and says the weekday only in the label of each day.
- The problem of a text field is read as the text after the field on both, where Compose puts it into the field's error, "Invalid input", and UIKit has none.
- A new sheet, dialog, menu or page says no title on iOS, as in UIKit, and VoiceOver goes to its first element. On Android TalkBack says its title, else Compose's pane title "Dialog", "Bottom Sheet", "Navigation menu" or "Pop-Up Window", which a side sheet without a title shares with the navigation drawer.
- An open menu or popover has a "Dismiss popup" element, read last, also on Android, where Compose has none. On iOS VoiceOver's two-finger scrub closes it too.
- Static text has no action and progress reads in the locale's percent on both.

## iOS

The library builds on an Apple Silicon Mac with Xcode and Oracle GraalVM 25.5. The `ios` profile builds it for iPhones and `ios-simulator` for the arm64 simulator, each into a framework of its SDK, for iOS 15.0 and later, `ios.min.version` of the root pom, which the Xcode projects repeat as their deployment target:

```
export JAVA_HOME=/path/to/graalvm-25.5/Contents/Home
mvn -Pios package -pl examples/example-hello -am
mvn -Pios-simulator package -pl examples/example-hello -am
```

That leaves `examples/example-hello/target/iphoneos/Hello.framework` and `target/iphonesimulator/Hello.framework`, named like the image by `app.name` in the app's pom. Then open `examples/example-hello/ios/Hello.xcodeproj`, select your team under Signing & Capabilities and run it. The project embeds `../target/$(PLATFORM_NAME)/Hello.framework`, with the same directory in its framework search paths, so it takes the build of the SDK it builds for. A `clean` removes both.

The Xcode project, its `Info.plist` and the signing stay yours. A module can ask for entries in the app's `Info.plist`, a usage description for example, with a `META-INF/mobile/ios/Partial-Info.plist` in its jar. Each build collects what all modules on the class path ask for in `target/mobile/ios/Info.plist.sample`, which you copy into your project once as the target's `Info.plist` and edit from there, the wording of usage descriptions included. Xcode merges it with the keys that the build settings generate, where the build settings win.

App Store Connect asks at every upload whether the app uses encryption, unless the `Info.plist` answers with `ITSAppUsesNonExemptEncryption`. No module sets it, since the answer is the app's. Of the examples only the sampler does, with `false`, as it opens no connection. An https connection of the image goes through the TLS of the JDK that built it, not through the system's.

A JavaFX app's Xcode project has one source file, `main.swift`, with two lines, as in `examples/example-hellofx/ios/HelloFx/main.swift`:

```
import MobileFxHost
MobileFxHost.run(application: "us.hebi.mobilefx.example.hello.HelloFx")
```

`MobileFxHost` is the Swift package in `mobilefx-host/ios`, which the example projects reference by its relative path as a local package. It is not published, so a project outside this repository adds the folder of a checkout as a local package (File, Add Package Dependencies, Add Local) or copies it into its own tree.

The scene manifest in `Info.plist.sample` names the host's scene delegate, `MobileFxHost.SceneDelegate`, for the app's one scene. Keep it in the app's `Info.plist` and leave Xcode's generated scene manifest (`INFOPLIST_KEY_UIApplicationSceneManifest_Generation`) off, since the generated one would replace it: iOS 27 creates a restored scene from this entry alone and stops an app whose scene comes without a delegate.

The lowest iOS version is set in one place, `ios.min.version` in the pom, from which the build takes it for the natives, the framework and the simulator's target triple. Xcode cannot read it from there, so the project's deployment target (`IPHONEOS_DEPLOYMENT_TARGET`) repeats it, and the `MobileFxHost` package asks for iOS 15 in its `Package.swift`. A higher version in the pom needs the same in the project.

## Your own project

The JavaFX apps `example-services` and `example-sampler` take their build from `examples/pom.xml`, while the pom of `example-hello` is complete on its own apart from the versions it takes from the root pom. `examples/pom.xml` serves only the examples here and is not meant to be inherited: an app of your own has a parent of its own, so its pom states every version and flag itself, as that of `example-hellofx` does. The libraries are not published yet, so `mvn install -DskipTests` in a checkout of this repository puts them into the local Maven repository first. On the desktop an app's settings land in the system's folder for app data, named after the system property `mobile.app.name`, which the examples' poms and the pom below set to `app.name` for the JVM preview and the desktop image. Without it they land in the working directory.

The versions an app pins move together with each mobile release, and an app that drifted, for example to an older GraalVM or feature version, updates all of them from this table. The libraries' jars are built for Java 25, so an app compiles with release 25 as well.

| What | Property in the pom | This release |
|---|---|---|
| Mobile libraries | `mobile.version` | 0.1.0-SNAPSHOT |
| GraalVM, also of `jdk-mobile-libs` | `graalvm.version` | 25.5.5.0.3 |
| OpenJFX from Maven Central | `openjfx.version` | 27.0.1 |
| `jfx-mobile-libs` and `jfx-static-libs` | `jfx.static.version` | 27.0.1 |
| `jfx-static-feature` | `jfx.static.feature.version` | 1.1.1 |
| `reachability-annotations` and `reachability-processor`, for an app with `@Reachable` | version of the dependency | 1.0.0-RC5 |
| Java | `maven.compiler.release` | 25 |
| Android API level, the minSdk | `android.api` | 28 |
| iOS minimum | `ios.min.version` | 15.0 |
| `native-maven-plugin` | version of the plugin | 1.0.0 |
| `maven-compiler-plugin` | version of the plugin | 3.13.0 |
| `exec-maven-plugin` | version of the plugin | 3.6.3 |

This is `examples/example-hellofx/pom.xml`, the whole pom of a JavaFX app with its main class `us.hebi.mobilefx.example.hello.HelloFx`, a `MobileApplication`. An app `MyApp` with its main class `com.example.myapp.MyApp` copies it and changes the coordinates, `app.name` and `app.mainClass`, and adds the service modules it uses at `${mobile.version}`, `us.hebi.mobile:mobile-network` for example, which brings Android's `INTERNET` permission and the https URL protocol.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>us.hebi.mobilefx</groupId>
    <artifactId>example-hellofx</artifactId>
    <version>0.1.0-SNAPSHOT</version>
    <name>example-hellofx</name>
    <description>The smallest MobileFX app, hosted by the apps in android/ and ios/</description>

    <properties>
        <maven.compiler.release>25</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <app.name>HelloFx</app.name> <!-- names the image (libhello_fx.so in hello_fx.aar, HelloFx.framework) and the desktop's support directory -->
        <app.mainClass>us.hebi.mobilefx.example.hello.HelloFx</app.mainClass>
        <mobile.version>0.1.0-SNAPSHOT</mobile.version> <!-- installed from graalvm-mobile-platform -->
        <graalvm.version>25.5.5.0.3</graalvm.version> <!-- the GraalVM that builds the image -->
        <openjfx.version>27.0.1</openjfx.version>
        <jfx.static.version>27.0.1</jfx.static.version> <!-- jfx-mobile-libs and jfx-static-libs -->
        <jfx.static.feature.version>1.1.1</jfx.static.feature.version>
        <native.optimization>2</native.optimization> <!-- -Dnative.optimization=b for quick exploration builds -->
        <skipNativeBuild>true</skipNativeBuild> <!-- a target profile turns it on -->
        <android.ndk>${env.ANDROID_NDK_HOME}</android.ndk>
        <android.api>28</android.api> <!-- the minSdk of the aar and the Gradle project -->
        <android.sdk>${env.ANDROID_HOME}</android.sdk>
        <ios.min.version>15.0</ios.min.version> <!-- the Xcode project's IPHONEOS_DEPLOYMENT_TARGET has to follow -->
        <maven.deploy.skip>true</maven.deploy.skip> <!-- an app does not go to a Maven repository -->
    </properties>

    <dependencies>
        <dependency>
            <groupId>us.hebi.mobilefx</groupId>
            <artifactId>mobilefx-host</artifactId>
            <version>${mobile.version}</version>
        </dependency>
        <dependency>
            <groupId>org.openjfx</groupId>
            <artifactId>javafx-controls</artifactId>
            <version>${openjfx.version}</version>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
            </plugin>
            <!-- the JVM preview, mvn compile exec:java -->
            <plugin>
                <groupId>org.codehaus.mojo</groupId>
                <artifactId>exec-maven-plugin</artifactId>
                <version>3.6.3</version>
                <configuration>
                    <mainClass>${app.mainClass}</mainClass>
                    <systemProperties>
                        <systemProperty>
                            <key>mobile.app.name</key>
                            <value>${app.name}</value>
                        </systemProperty>
                    </systemProperties>
                </configuration>
            </plugin>
            <plugin>
                <groupId>org.graalvm.buildtools</groupId>
                <artifactId>native-maven-plugin</artifactId>
                <version>1.0.0</version>
                <executions>
                    <execution>
                        <id>build-native</id>
                        <phase>package</phase>
                        <goals>
                            <goal>compile-no-fork</goal>
                        </goals>
                    </execution>
                </executions>
                <configuration>
                    <imageName>${app.name}</imageName>
                    <mainClass>${app.mainClass}</mainClass>
                    <sharedLibrary>true</sharedLibrary>
                    <buildArgs>
                        <buildArg>-H:+UnlockExperimentalVMOptions</buildArg> <!-- for the simulator's CCompilerOption -->
                        <buildArg>-O${native.optimization}</buildArg>
                    </buildArgs>
                    <metadataRepository>
                        <enabled>false</enabled>
                    </metadataRepository>
                </configuration>
            </plugin>
        </plugins>
    </build>

    <profiles>
        <!-- arm64-v8a, on a Linux x86_64 host with the NDK in ANDROID_NDK_HOME -->
        <profile>
            <id>android</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jdk-mobile-libs</artifactId>
                    <version>${graalvm.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-mobile-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <buildArgs combine.children="append">
                                <buildArg>-Dsvm.platform=org.graalvm.nativeimage.Platform$ANDROID_AARCH64</buildArg>
                                <buildArg>-H:CCompilerPath=${android.ndk}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android${android.api}-clang</buildArg>
                                <buildArg>-Dmobile.android.sdk=${android.sdk}</buildArg>
                                <!-- FFM stubs follow the builder's calling convention, the JDK reads it before any feature runs -->
                                <buildArg>-J-Djdk.internal.foreign.CABI=LINUX_AARCH_64</buildArg>
                                <!-- 16 KB pages, which Google Play requires for Android 15 and later, also with an NDK before r28 that links for 4 KB -->
                                <buildArg>-H:NativeLinkerOption=-Wl,-z,max-page-size=16384</buildArg>
                                <!-- jdk-mobile-libs unpacks into the working directory otherwise -->
                                <buildArg>-H:CAPCacheDir=${project.build.directory}/jdk-mobile-libs/cap</buildArg>
                                <buildArg>-H:CLibraryPath=${project.build.directory}/jdk-mobile-libs/lib</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
        <!-- iPhones, on an arm64 Mac with Xcode -->
        <profile>
            <id>ios</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jdk-mobile-libs</artifactId>
                    <version>${graalvm.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-mobile-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <buildArgs combine.children="append">
                                <buildArg>-Dsvm.platform=org.graalvm.nativeimage.Platform$IOS_AARCH64</buildArg>
                                <buildArg>-H:CCompilerOption=--target=arm64-apple-ios${ios.min.version}</buildArg>
                                <buildArg>-H:CAPCacheDir=${project.build.directory}/jdk-mobile-libs/cap</buildArg>
                                <buildArg>-H:CLibraryPath=${project.build.directory}/jdk-mobile-libs/lib</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
        <!-- the arm64 simulator, on an arm64 Mac with Xcode -->
        <profile>
            <id>ios-simulator</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jdk-mobile-libs</artifactId>
                    <version>${graalvm.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-mobile-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <buildArgs combine.children="append">
                                <buildArg>-Dsvm.platform=org.graalvm.nativeimage.Platform$IOS_AARCH64</buildArg>
                                <buildArg>-H:CCompilerOption=--target=arm64-apple-ios${ios.min.version}-simulator</buildArg>
                                <buildArg>-H:CAPCacheDir=${project.build.directory}/jdk-mobile-libs/cap</buildArg>
                                <buildArg>-H:CLibraryPath=${project.build.directory}/jdk-mobile-libs/lib</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
        <!-- an executable for the build host's OS, target/HelloFx -->
        <profile>
            <id>desktop</id>
            <properties>
                <skipNativeBuild>false</skipNativeBuild>
            </properties>
            <dependencies>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-feature</artifactId>
                    <version>${jfx.static.feature.version}</version>
                    <scope>runtime</scope>
                </dependency>
                <dependency>
                    <groupId>us.hebi.graalvm</groupId>
                    <artifactId>jfx-static-libs</artifactId>
                    <version>${jfx.static.version}</version>
                    <scope>runtime</scope>
                </dependency>
            </dependencies>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.graalvm.buildtools</groupId>
                        <artifactId>native-maven-plugin</artifactId>
                        <configuration>
                            <sharedLibrary>false</sharedLibrary>
                            <buildArgs combine.children="append">
                                <buildArg>-Dmobile.app.name=${app.name}</buildArg>
                            </buildArgs>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
    </profiles>

</project>
```

With the host projects next to the pom in `android/` and `ios/`, as in the examples, these are the builds, each on the host the Android and iOS sections above describe:

```
mvn compile exec:java          # the JVM preview, no native build
mvn -Pandroid package          # target/my_app.aar
mvn -Pios package              # target/iphoneos/MyApp.framework
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework
mvn -Pdesktop package          # target/MyApp, an executable for the build host
```

The JVM preview runs the app's `main` inside Maven's JVM, with JavaFX from Maven Central for the desktop it runs on. A `MobileApplication` gets the theme and a window of `desktopSize()` there, a phone's size by default, and Escape stands in for Android's back. Since the main class is not an `Application`, JavaFX logs "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch, which is expected and harmless. In a project of several modules, `mvn -pl myapp -am compile exec:java` runs the goal in each module of the reactor, so the parent declares the plugin with `<skip>true</skip>` and a placeholder `<mainClass>` and the app's module turns it back on.

The Android project depends on the generated library alone, `implementation(files("../../target/my_app.aar"))` in `android/app/build.gradle.kts`. Its name is `app.name` in snake_case, as the table at the end describes. The app's manifest declares `FxActivity` with the app's main class in its meta-data, as `examples/example-hellofx/android/app/src/main/AndroidManifest.xml` does, and `target/AndroidManifest.xml.sample` is one to start from. A project that is checked out on Windows and built on Linux, in a container for example, keeps `gradlew` and its shell scripts at LF line endings, or the Linux side fails to run them. These are the two lines that this repository's `.gitattributes` has for them:

```
*.sh text eol=lf
gradlew text eol=lf
```

The Xcode project embeds `../target/$(PLATFORM_NAME)/MyApp.framework` with Embed & Sign, has `$(SRCROOT)/../target/$(PLATFORM_NAME)` in its framework search paths, adds `MobileFxHost` as a local package and runs the app's main class from `main.swift`, as the iOS section describes. `target/mobile/ios/Info.plist.sample` is its `Info.plist` to start from.

An app that calls C functions of its own through `@CFunction`, like those of `MobileNatives`, adds `org.graalvm.sdk:nativeimage` at `${graalvm.version}` in the provided scope, and its C sources go where the section on native code in a module says. An app that declares its reflection metadata with `@Reachable` adds `us.hebi.graalvm:reachability-annotations` 1.0.0-RC5 in the provided scope and `reachability-processor` of the same version as an annotation processor of the compiler plugin, as the root `pom.xml` and `mobilefx-controls/pom.xml` set them up.

An app without JavaFX, a library with entry points of its own like `example-hello`, uses the same pom without `mobilefx-host` and `javafx-controls`, without `app.mainClass`, the exec plugin and the `desktop` profile, and with only `jdk-mobile-libs` in its target profiles, as `examples/pom.xml` has them. It depends on `mobile-platform` and on `org.graalvm.sdk:nativeimage` in the provided scope for its `@CEntryPoint` functions. Its hosts start the library themselves: the activity calls `MobileHost.start(this)`, as `examples/example-hello/android/app/src/main/java/us/hebi/mobile/example/hello/MainActivity.java` does, and an iOS host `mobile_platform_start()`, as `examples/example-hello/ios/Hello/HelloApp.swift` does.

## Calling the library

The library has one isolate, which the start creates, and every entry point takes the calling thread's handle as its first argument. `mobile_platform_thread()` returns that handle on any thread. The first call on a thread attaches it, and it detaches when the thread exits. A handle belongs to its thread, so callers ask for it at each call instead of keeping it, which matters most in Swift, where a function may continue on another thread after an `await`.

```
let text = hello_string(mobile_platform_thread())
```

Swift gets the function from the framework's module, whose headers include `mobile_platform.h`. An Android app calls it from its JNI glue, as `examples/example-hello/src/main/resources/META-INF/mobile/native/android/hello_host.c` does. Both example apps call the library from four more threads and show how many it counted.

On iOS the first `mobile_platform_thread()` starts the isolate if `mobile_platform_start()` has not run. A start from another thread than the main one does not wait for it, so the device and the display arrive once the main thread is free. Android has no such start, because the directories come from the Context that `MobileHost.start` takes.

A host passes start parameters in Java command line form before the start, one per call, with `mobile_platform_add_start_param` or `MobileHost.addStartParam` on Android. System properties, `-Xmx` and `-XX:` options are taken, and the start fails on an option the image does not know.

```
mobile_platform_add_start_param("-Xmx256m")
mobile_platform_add_start_param("-Dhello.host=HelloApp")
```

The host passes the phone's time zone and language the same way, as `user.timezone`, `user.language`, `user.country` and `user.script`, all of the phone's languages in order as `mobile.user.languages`, and the phone's regional preferences as `user.extensions.format`, so `Locale.getDefault()` stays the plain language and the format locale carries them, as `en-US-u-hc-h23` on a phone set to the 24 hour clock. A parameter the app adds for one of them takes its place, `user.extensions` for the format one too. The JDK's own formats do not follow the hour cycle, the `TimePicker` of `mobilefx-controls` does. `MobileFxLauncher` then sets the default locale to the first of the phone's languages that the app declares in `mobile.app.languages`, English when it declares none, and keeps the format locale, as the `mobilefx-controls` README describes. Which locales the image has is the app's choice at build time, for formats and for the words of resource bundles alike: it has English (US) unless the build names more with `-H:IncludeLocales`, as `examples/example-sampler/pom.xml` does, and a locale outside of them formats as its language if that is in, with plain patterns such as 2026-10-14 if not. So the list names the app's languages besides the locales it formats for.

## Native code in a module

A jar brings its natives as sources under `META-INF/mobile/native/`: `common/` for both systems, `android/` and `ios/` for one of them, and `include/` for headers that the natives of other jars and the host include. The modules here keep them in `src/main/resources/META-INF/mobile/native/`, so Maven packages them like any resource, and a library built outside this repository does the same, or maps a directory of its own there with a `<resource>` in its pom. When an app builds its image, MobileLinkFeature compiles the `.c` and `.m` files in `common/` and in the target's directory of every jar on the class path with the image's own compiler and target: the NDK's clang on Android, Xcode's clang with the SDK of the iPhone or the simulator on iOS. So a library needs no toolchain of its own and works for whichever target the app builds. The `include/` directories of all jars are on the include path, and each jar's own `common/`. The natives of one jar become an archive that is linked whole, and one that defines `JNI_OnLoad_<name>` becomes a built-in JNI library that Java loads with `System.loadLibrary("<name>")`. On Android the functions in `mobile-platform/src/main/resources/META-INF/mobile/native/include/mobile_platform.h` lead from there to Dalvik and the application Context. The same header has `mobile_platform_thread`, which gives any thread its handle for calls to the image's entry points.

## What else a module brings

Beyond its natives a module carries what each OS needs in one folder, `META-INF/mobile/<os>/`, so one Maven
dependency delivers all of it. Reflection and resource config stays in the standard `META-INF/native-image/` metadata,
which native-image reads itself. MobilePackageFeature handles these entries of every jar on the class path:

- `META-INF/mobile/android/java/` with the Java sources of the classes that run in Dalvik. When an app builds its Android image, the sources of all jars are compiled together against the `android.jar` of the newest platform in the SDK that the app's profile passes as `-Dmobile.android.sdk`, at Java 8 level without lambdas, so a module's classes see those of the base. They go into the `classes.jar` of the generated library. Classes of an Android library that the app's host project depends on, ARCore for example, are on the compile's class path when the profile names its jars or aars in `-Dmobile.android.classpath`, separated as a class path is. They stay out of the generated library, and the host keeps its own dependency on them.
- `META-INF/mobile/android/manifest.xml`, a `<manifest>` with the `uses-permission` entries the module needs and an optional `<application>`, whose children the generated library's manifest takes over, a provider that shares files for example. Attributes other than `xmlns:android` on either are refused, as they are the app's.
- Any `.aar` directly in `META-INF/mobile/android/`. One that has only classes, a manifest and keep rules is merged into the generated library. Others are copied to `target/<name>.aar.libs`, and the app has to depend on them itself.
- `META-INF/mobile/ios/Partial-Info.plist` with keys for the app's `Info.plist`, which go into `target/mobile/ios/Info.plist.sample`. Of a key that several modules set, the one of the last jar name is taken.
- `META-INF/mobile/native/include/*.h`, headers for the host that go into the framework and its module, as `mobile_platform.h` of the base does.

Permissions that Android grants at run time, location or the camera for example, are listed in the module's `manifest.xml` like the others and asked for with the module's own `requestPermission`, which covers iOS as well. The services build their checks and requests on `MobilePermission`, and an app that needs a plain Android runtime permission uses `MobilePermission.android`, which answers granted on iOS and the desktop, as neither has such a permission. The base brings one activity for all of them, `RequestActivity`, which the manifest of the generated library declares. It has no window, so the system's question shows over whatever activity the app has in front, and the answer completes the future the call returned. The app's own activities need no code for it. The same activity runs an intent for a result, a document picker for example: a module's Android class calls `MobileHost.startForResult` with the intent and a listener. On iOS the module's request shows the system's question, with the wording from the `Info.plist`. Every check and request answers a `PermissionStatus`: granted, denied with a question still to ask, or blocked, where only the app's page of the system's settings that `openAppSettings` opens can change it. The module's `checkPermission` tells it, on iOS blocked once the user said no since iOS asks only once.

The convention has no place for an activity, a service or a provider of a module. Such a module ships an `.aar` with a manifest of its own.

The base jar brings its own native-image arguments, so an app passes none for MobileLinkFeature or MobilePackageFeature. The libraries are plain dependencies without target profiles. The apps that build an image have one profile per target: `example-services` and `example-sampler` take theirs from their parent `examples/pom.xml`, `example-hello` and `example-hellofx` have their own in their poms. A profile adds `jdk-mobile-libs` (and for JavaFX `jfx-static-feature` and `jfx-mobile-libs`) and passes what a jar cannot know: the target platform, on Android the NDK's compiler, its API level as the library's `minSdk`, the SDK and the builder's FFM calling convention, on iOS the lowest version, and the simulator's target triple. `examples/pom.xml` also has the `desktop` profile, which links JavaFX from `jfx-static-libs` into an executable for the build host, `target/<app.name>`. An app's own pom sets its main class and one CamelCase name, `app.name`, which names the image on every target, and every file the host projects use is named after it, so there is nothing to keep in sync by hand. For `Services` these are:

| Target | Image in `target/` | For the host project |
|---|---|---|
| Android | `Services.so` | `services.aar`, with the image as `jni/arm64-v8a/libservices.so` and `services` as the library name in its manifest |
| iOS | `Services.dylib` | `iphoneos/Services.framework`, `iphonesimulator/Services.framework` for the simulator |
| Desktop | `Services` (`.exe` on Windows) | |

Android takes the name in snake_case, the convention of its library names: a word starts at an upper-case letter after a lower-case letter or digit, and at the last capital of a run of them, so `HTTPServer` becomes `http_server` and `Mp3Player` `mp3_player`, while a lower-case name stays as it is.
