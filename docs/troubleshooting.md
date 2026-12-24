# Troubleshooting

The most common problems are grouped by where they show up. Each entry starts with the message or the symptom.

## Where to look

| System | Output of the app |
|---|---|
| Desktop JVM | the console |
| Android | `adb logcat`, see the tags below |
| iOS | the console of Xcode while it runs the app, and Console.app for an installed app |

The output on Android has these tags in logcat:

- `mobile-platform` has the messages from the start of the library.
- `stdout` and `stderr` have the output of `System.out` and `System.err`, so a stack trace is under `stderr`.
- The output of a `System.Logger` has the name of the logger as the tag.
- `mobilefx-host` has the messages of the host. The lines for each shaped text run, drawn glyph, and editor action contain the text itself, so they only appear after `adb shell setprop log.tag.mobilefx-host VERBOSE`.

An uncaught exception on the FX thread prints a stack trace to `System.err`, and the app keeps running, as on the desktop. When the process crashes, Android writes a tombstone to logcat, and iOS stores a crash report under Settings, Privacy, Analytics.

## On the desktop

**"Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch.** This is expected and harmless. The main class of the app is not an _Application_, so JavaFX is loaded from the class path.

**"A restricted method in java.lang.System has been called" in the output of the app or the tests.** This is a warning of the JDK about the native libraries of JavaFX, and it is harmless. The JVM option `--enable-native-access=ALL-UNNAMED` turns it off, for example in the `<argLine>` of the surefire plugin.

**"Expected '<number [0,1]>' while parsing 'transition'" at launch, or `InaccessibleObjectException` with `module javafx.graphics does not "opens com.sun.javafx.tk.quantum"` in most tests.** The JDK contains JavaFX, such as Zulu FX or Liberica Full. The JavaFX of the JDK is then used instead of the version in the pom, and it is usually older. Set `JAVA_HOME` to a JDK without JavaFX, such as a regular Zulu or Temurin.

**The window has the Android look instead of the iOS look.** Add `"-Dmobilefx.style=ios"` to the command. The iOS theme uses the system font, which is SF only on Apple systems. On Windows and Linux the text is drawn in the bundled Roboto, so the widths differ a little from a phone.

**Settings and stored files end up in the working directory.** The system property `mobile.app.name` is not set. With this property, the data goes to a folder with that name in the system folder for app data. The pom of `example-hellofx` sets it for the JVM preview and the desktop executable, as [Your own project](your-own-project.md#name-and-settings-folder) describes.

**`IllegalStateException: MobileFx is used from the FX thread once the toolkit runs`.** A property of `MobileFx` was read from `main`, from a static initializer, or from a background thread. Read it in `start` or later, on the FX thread.

**`IllegalStateException` with "No MobileRoot above" from `show` of a sheet, dialog, popover, or snackbar.** The node passed to `show` is in a scene without a _MobileRoot_. These overlays are shown on the layers of the root, so they do not work without one. In a _MobileApplication_ the scene always has a root. In a test, put the node into a _MobileRoot_ first.

**`isShowing()` of a tooltip or a context menu stays false.** Inside a _MobileRoot_ they show in the scene and not in a separate window. The `onShowing`, `onShown`, `onHiding`, and `onHidden` handlers still run.

## Building an image

The native image is the app compiled ahead of time into a library for a phone or an executable for the desktop.

**"... images need the OpenJFX jars of ..., build them on ...".** An Android image only builds on Linux x86_64, and an iOS image only builds on an Apple Silicon Mac. The reason is that the JavaFX jars from Maven Central are different for each host. On Windows or a Mac, build Android in the Linux container of `docker/android`.

**A container build takes hours on a Mac.** Docker is running it under QEMU, because Rosetta is not installed or not turned on in Docker. [Getting started](getting-started.md#on-windows-or-a-mac-in-a-container) shows how to turn it on.

**"there is no POM in this directory (/app)" in the Android container.** Docker does not share the folder of the project with its virtual machine, so the mount is empty. Docker Desktop shares `/Users` on a Mac. Colima shares only the home directory unless its `mounts` list has more. Move the project into a shared folder, or share its folder.

**"No jfx-mobile-libs jar for ... on the class path, add ..." or "jfx-mobile-libs ... does not match the JavaFX ... on the class path".** The profile lacks a dependency, or `jfx.static.version` was built for a different `openjfx.version`. A `jfx.static.version` starts with the OpenJFX release it was built for. A suffix such as `-1` counts the rebuilds for that release. [Your own project](your-own-project.md#versions) lists the versions that belong together.

**The image builds, but JavaFX classes are missing or duplicated.** The image has to be built from the class path and not from the module path. The module system does not allow two modules with the same package, which causes issues with `javafx.graphics` classes for phones. Do not add a `module-info.java` to the app, and do not pass `--module-path` to `native-image`.

**A class, method, or resource is missing only in the image.** `native-image` only includes what it can see being used. Anything that is accessed through reflection, `Class.forName`, `getResource`, or FXML needs metadata. There are two ways to add it:

- `@Reachable` of the reachability annotations on the class that does the lookup. For example, `ChatPage` in the sampler declares a stylesheet with `@Reachable(resources = "chat.css")`.
- A `reachability-metadata.json` under `META-INF/native-image`.

The metadata of JavaFX comes with `jfx-static-feature`, and the metadata of the controls comes with the library.

**FXML works on the JVM and fails in the image.** Call `MobileFxml.enableReflection()` once. The controllers of the app and the JavaFX value types used in a file (`Insets`, `Pos`, `Color`) also need metadata, as the FXML section of the [controls README](../mobilefx-controls/README.md#fxml) describes.

**Text in another language is missing, or dates are in a plain format.** Two settings are needed:

- `-H:IncludeLocales` in the build adds the locales to the image. The default is only English (US).
- `mobile.app.languages` declares the languages of the app. Without it, the app always starts in English.

[The JavaFX host](host.md#locales-in-the-image) has the details.

**`./gradlew: not found` or `bad interpreter` on Linux for a project checked out on Windows.** The script has CRLF line endings. Keep `gradlew` and `*.sh` at LF with the two `.gitattributes` lines in [Your own project](your-own-project.md#line-endings).

**The build takes many minutes.** This is normal, because the image compiles the whole program at once. `"-Dnative.optimization=b"` builds much faster while you try things out. Anything that does not need a phone is best done on the desktop JVM.

## Starting on Android

**"lib….so did not start, logcat has the reason under mobile-platform".** The library was loaded, but the isolate did not start. The usual cause is a start parameter that the image does not know. The image only accepts `-D`, `-Xmx`, and `-XX:` options.

**The app crashes at launch and the message mentions the application class.** `FxActivity` could not launch the main class. It has to exist in the image and have a `public static void main(String[])`.

The name of the class is in the application meta-data `us.hebi.mobile.main`. The generated library module takes it from `mainClass` of the native plugin in the pom. An app that launches a different class replaces the entry in the app manifest. It adds `<meta-data android:name="us.hebi.mobile.main" android:value="…" tools:replace="android:value" />` to `<application>`, and `xmlns:tools="http://schemas.android.com/tools"` to `<manifest>`.

**The app only shows the window background.** The background stays until JavaFX has rendered the first frame. Most often, the `start` method of the app threw an exception or never returned. Look for the exception in logcat under `stderr`.

**Google Play rejects the upload over 16 KB page sizes.** The `android` profile needs `-H:NativeLinkerOption=-Wl,-z,max-page-size=16384`, as in the pom of `example-hellofx`. `scripts/ci/check-16kb.sh app.aab` checks a build.

**A class is missing in a release build with R8.** The `consumer-rules.pro` of the generated library module keeps the Android classes of the modules, because native code finds them by name. If native code of the app looks up other classes, the app has to add keep rules for them.

## Starting on iOS

**Xcode cannot resolve the package `MobileFxHost`, or the framework is missing.** The project uses both from `target/`, which is empty before the first iOS build and after `mvn clean`. Build with `-Pios` or `-Pios-simulator` first, and then open or build the project again.

**The app stops at launch on a current iOS, or shows a black screen.** The scene manifest in the `Info.plist` of the app has to set `MobileFxHost.SceneDelegate`, as in `target/mobile/ios/Info.plist.sample`. The scene manifest generated by Xcode (`INFOPLIST_KEY_UIApplicationSceneManifest_Generation`) has to be off, because it would replace the entry.

**"Library not loaded" or "image not found" for the framework.** The Xcode project has to embed and sign `../target/$(PLATFORM_NAME)/<App>.framework` and have that directory in the framework search paths. A device build needs `mvn -Pios package`, and a simulator build needs `mvn -Pios-simulator package`. The two frameworks are not interchangeable.

**A linker or deployment target warning.** `ios.min.version` in the pom and `IPHONEOS_DEPLOYMENT_TARGET` in the Xcode project have to be the same version. It can't be lower than the iOS 15 in the `Package.swift` of `MobileFxHost`.

**App Store Connect asks about encryption at every upload.** Add `ITSAppUsesNonExemptEncryption` to the `Info.plist`. The answer depends on the app, see [Store publishing](store-publishing.md#export-compliance).

## While it runs

**"URL protocol https is supported but not enabled" from `HttpURLConnection` or `new Image(url)`.** Call `MobileNetwork.enableUrlProtocols()` once before. It adds the `http` and `https` handlers to the image. Another way is to register the two handlers in the metadata of the app. `java.net.http.HttpClient` works without either.

**An https connection fails for a certificate that the phone trusts.** The image contains the trust store of the JDK that built it and does not use the one of the system. Certificates that were installed by the user or by device management are only in the store of the system.

**The keyboard does not open after `requestFocus()`.** This is by design, as in native apps. The keyboard opens for a tap on a field, for the Next key, and for `InputTraits.showKeyboard(node)`.

**Text does not grow with the text size of the system.** The text has a font size instead of a `TextRole`. See [Theming](theming.md).

**Colors are wrong in dark mode.** A color is written as a number instead of a role (`-color-on-surface` and the others).

**A page stutters while it scrolls, or the phone gets warm on a still page.** Turn on the frame counter first. A page without any changes has to show 0. [Performance](performance.md) describes how to find the cause.

**Emoji made of several parts show side by side, or Arabic letters are not joined.** This happens on Android 9 to 11. See [Limitations](limitations.md).

**A `TableView` or `TreeView` scrolls without a fling.** Both have the default skins of JavaFX. If a list is enough, use a `ListView` with `ListItem` cells.

**The back action on Android closes the app instead of a view of the app.** `MobileApplication.back(root)` closes the overlays of the library and pops the pages of the shell. If the app shows a different kind of view, override the method to close that view and return true. For everything else, call the default implementation.

## Working on the library

**A test uses old CSS after a change to the SCSS.** `mobilefx-controls` runs its tests before `mobilefx-styles` writes the new stylesheets into it. Run `mvn -q -pl mobilefx-styles -am generate-resources` first.

**A Maven build with `-o` fails.** An artifact is missing from the local repository, although the message may look like a broken build. Run the build once without `-o`.

**Tests of other classes fail after a new test.** The new test called `MobileTheme.install()`, which cannot be undone within a JVM. Set a user-agent stylesheet only on the scene of the test instead.
