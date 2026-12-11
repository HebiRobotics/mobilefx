# Troubleshooting

This page lists what goes wrong most often, grouped by where it shows. Each entry starts with the message or the symptom.

## Where to look

| System | Where the app's output goes |
|---|---|
| Desktop JVM | the console |
| Android | `adb logcat`. `System.Logger` output appears under its logger's name, and the start of the library appears under the tag `mobile-platform`. `System.out` and `System.err` appear under the tags `stdout` and `stderr`, so a stack trace is under `stderr`. The host's lines for each shaped text run, drawn glyph, and editor action contain the text itself, so they appear only after `adb shell setprop log.tag.mobilefx-host VERBOSE` |
| iOS | the console of Xcode while it runs the app, and Console.app for an installed one |

An uncaught exception on the FX thread prints its stack trace to `System.err`, and the app keeps running, as on the desktop. When the process crashes, Android leaves a tombstone in logcat, and iOS leaves a crash report under Settings, Privacy, Analytics.

## On the desktop

**"Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch.** This is expected and harmless. The app's main class is not an _Application_, so it starts with JavaFX on the class path, and JavaFX says so.

**The window has the Android look and iOS is wanted.** Set `-Dmobilefx.style=ios`. The iOS theme uses the system font, which is SF only on Apple's systems. On Windows or Linux, the text is drawn in the bundled Roboto, so widths differ a little from a phone's.

**Settings and stored files end up in the working directory.** The system property `mobile.app.name` is not set. The pom of `example-hellofx`, described in [Your own project](your-own-project.md), passes it to the JVM preview and the desktop image. The app's data then goes to the system's folder for app data under that name.

**`IllegalStateException: MobileFx is used from the FX thread once the toolkit runs`.** A property of `MobileFx` was read from `main`, from a static initializer, or from a background thread. Read it in `start` or later, on the FX thread.

**`IllegalStateException` from `show` of a sheet, dialog, popover, or snackbar.** The node given to `show` has no _MobileRoot_ above it. These overlays live on the root's layers and have no window to fall back on. In a _MobileApplication_, every node of the scene has one. In a test, put the node into a _MobileRoot_ first.

**A tooltip's or a context menu's `isShowing()` stays false.** Below a _MobileRoot_, they show inside the scene, not in a window of their own. The `onShowing`, `onShown`, `onHiding`, and `onHidden` handlers still run.

## Building an image

**"... images need the OpenJFX jars of ..., build them on ...".** An Android image builds only on Linux x86_64, and an iOS image builds only on an Apple Silicon Mac, because JavaFX's jars from Maven Central are specific to each host. From Windows or a Mac, build Android in the Linux container of `docker/android`, which a Mac with Apple Silicon runs through Rosetta, or on a Linux machine. A container build that takes hours on a Mac is running under QEMU because Rosetta is not installed or not turned on in Docker. [Getting started](getting-started.md#on-windows-or-a-mac-in-a-container) shows how to turn it on.

**"there is no POM in this directory (/app)" in the Android container.** Docker does not share the project's folder with its virtual machine, so the mount is empty. Docker Desktop shares `/Users` on a Mac, while Colima shares only the home directory unless others are added to its `mounts` list. Move the project into a shared folder, or share its folder.

**"No jfx-mobile-libs jar for ... on the class path, add ..." or "jfx-mobile-libs ... does not match the JavaFX ... on the class path".** The profile lacks a dependency, or `jfx.static.version` was not built for the `openjfx.version`. A `jfx.static.version` starts with the OpenJFX release it was built for, and a suffix such as `-1` counts the rebuilds of the mobile libraries for that release. These versions move together, as [Your own project](your-own-project.md) explains.

**The image builds but classes of JavaFX are missing or duplicated.** The image must be built from the class path, not the module path. The phones' JavaFX classes share packages with `javafx.graphics`, which the module system does not allow. Do not add a `module-info.java` to the app, and do not pass `--module-path` to `native-image`.

**A class, method, or resource is missing only in the image.** `native-image` includes only what it can see being used. Whatever is reached through reflection, `Class.forName`, `getResource`, or FXML needs metadata. One way to provide the metadata is `@Reachable` of the reachability annotations on the class that does the lookup. For example, the sampler's `ChatPage` declares its stylesheet with `@Reachable(resources = "chat.css")`. The other way is a `reachability-metadata.json` under `META-INF/native-image`. JavaFX's own metadata comes with `jfx-static-feature`, and the metadata of the controls comes with the library.

**FXML works on the JVM and fails in the image.** Call `MobileFxml.enableReflection()` once. Then give the app's controllers and the JavaFX value types set by a file (`Insets`, `Pos`, `Color`) their own metadata, as the FXML section of the [controls README](../mobilefx-controls/README.md#fxml) describes.

**Text in another language is missing or dates are in a plain format.** Two things are needed. The build sets the locales for the image with `-H:IncludeLocales`, because an image has only English (US) otherwise. The app also declares its languages in `mobile.app.languages`, because it starts in English when it declares none. [The JavaFX host](host.md#calling-the-library) has the details.

**`./gradlew: not found` or `bad interpreter` on Linux for a project checked out on Windows.** The script has CRLF line endings. Keep `gradlew` and `*.sh` at LF with the two `.gitattributes` lines in [Your own project](your-own-project.md).

**The build takes many minutes.** A phone image is a whole-program compile. While you try things out, `-Dnative.optimization=b` builds much faster. Do everything that does not need a phone on the desktop JVM.

## Starting on Android

**"lib….so did not start, logcat has the reason under mobile-platform".** The library was loaded, but the isolate did not start. The usual cause is a start parameter unknown to the image. The image accepts `-D`, `-Xmx`, and `-XX:` options, and anything else fails the start.

**The app crashes at launch and the message mentions the application class.** `FxActivity` could not launch the class in the application meta-data entry `us.hebi.mobile.main`. The generated library module takes that class from `mainClass` of the native plugin in the pom. The class needs a `public static void main(String[])`. An app that launches another class replaces the entry in its own manifest. It puts `<meta-data android:name="us.hebi.mobile.main" android:value="…" tools:replace="android:value" />` into its `<application>`, with `xmlns:tools="http://schemas.android.com/tools"` on `<manifest>`.

**The app shows the window background and nothing else.** The cover stays until JavaFX has presented its first frame. Most often, the app's `start` threw an exception or never returned. Look for the exception in logcat under `stderr`.

**Google Play rejects the upload over 16 KB page sizes.** The Android profile needs `-H:NativeLinkerOption=-Wl,-z,max-page-size=16384`, as in the documented pom. `scripts/ci/check-16kb.sh app.aab` checks a build.

**A class is missing in a release build with R8.** The generated library module carries keep rules in its `consumer-rules.pro` for the modules' Android classes, because native code finds them by name. The app's own classes looked up by its native code need keep rules in the app.

## Starting on iOS

**Xcode cannot resolve the package `MobileFxHost`, or the framework is missing.** The project takes both from `target/`, which is empty before the first iOS build and after `mvn clean`. Build with `-Pios` or `-Pios-simulator` first, and then open or build the project again.

**The app stops at launch on a current iOS, or shows a black screen.** The scene manifest in the app's `Info.plist` must name `MobileFxHost.SceneDelegate`, as `target/mobile/ios/Info.plist.sample` does. Xcode's generated scene manifest (`INFOPLIST_KEY_UIApplicationSceneManifest_Generation`) must also be off, because it would replace the entry.

**"Library not loaded" or "image not found" for the framework.** The Xcode project must embed and sign `../target/$(PLATFORM_NAME)/<App>.framework` and have that directory in its framework search paths. A device build needs `mvn -Pios package`, and a simulator build needs `mvn -Pios-simulator package`. The two frameworks are not interchangeable.

**A linker or deployment target warning.** `ios.min.version` in the pom, `IPHONEOS_DEPLOYMENT_TARGET` in the Xcode project, and the version in the `Package.swift` of `MobileFxHost` must agree.

**App Store Connect asks about encryption at every upload.** Answer once with `ITSAppUsesNonExemptEncryption` in the `Info.plist`. The answer is up to the app.

## While it runs

**"URL protocol https is supported but not enabled" from `HttpURLConnection` or `new Image(url)`.** Call `MobileNetwork.enableUrlProtocols()` once beforehand. It puts the `http` and `https` handlers into the image. Alternatively, register the two handlers in the app's own metadata. `java.net.http.HttpClient` works without either.

**An https connection fails for a certificate trusted by the phone.** The image carries the trust store of the JDK that built it. It does not use the system's store. That store holds the certificates installed by the user or a device management profile.

**The keyboard does not come up after `requestFocus()`.** This is by design, as in native apps on both platforms. The keyboard comes up for a tap on a field, for the Next key, and for `InputTraits.showKeyboard(node)`.

**Text does not grow with the system's text size.** The text has a font size instead of a `TextRole`. See [Theming](theming.md).

**Colors are wrong in dark mode.** A color is written as a number instead of a role (`-color-on-surface` and the others).

**A page stutters while it scrolls, or the phone gets warm on a still page.** See [Performance](performance.md). Turn the frame counter on first. A still page must show 0.

**Emoji made of several parts show side by side, or Arabic letters are not joined.** This happens on Android 9 to 11. See [Limitations](limitations.md).

**A `TableView` or `TreeView` scrolls without a fling.** Both keep JavaFX's own skins. Use a `ListView` with `ListItem` cells where a list will do.

**Android's back closes the app instead of a view of the app.** `MobileApplication.back` closes the library's overlays and pops the shell's pages. A view shown by the app itself handles back in an override of `back(root)`. The override returns true when it handled the back action.

## Working on the library

**A test reads old CSS after a change to the SCSS.** `mobilefx-controls` runs its tests before `mobilefx-styles` writes the new stylesheets into it. Run `mvn -q -pl mobilefx-styles -am generate-resources` first.

**`-o` fails with what reads like a broken build.** An artifact is missing from the local repository. Run the build once without `-o`.

**Tests of other classes fail after a new test.** The new test called `MobileTheme.install()`, which cannot be undone within a JVM. Style a test's scene with its own user-agent stylesheet instead.
