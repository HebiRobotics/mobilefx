# MobileFX

MobileFX is a JavaFX library for Android and iOS. The components mimic the latest designs of Android's Compose and iOS's UIKit and SwiftUI, but they are fully self-rendered. The closest analog would be Flutter, but with Java 25 as the language and JavaFX 27 as the rendering pipeline.

All the platform-specific styles, behavior, and physics are done in JavaFX's CSS with custom skins that can be used on any platform:

```css
/* android.css */
.button { -fx-skin: AndroidButtonSkin.class; }

/* ios.css */
.button { -fx-skin: CupertinoButtonSkin.class; }
```

This means that the same component tree looks native without any OS branching, and that all variants can be tested on any operating system (e.g. Android skin on an iPhone). The provided components include analogs for most of what a phone app is built from in Compose and UIKit, as well as selected extra widgets that are often needed for apps, like a photo viewer. We tried to stick to the original behavior as much as possible, but in some cases we made select deviations (e.g. if 99% of users set a flag, that flag should be the default).

The below screenshots show the main screen of the sampler application rendered in all four different styles:

| Android, light | Android, dark | iOS, light | iOS, dark |
|---|---|---|---|
| <img src="docs/images/components-android-light.png" width="200" alt="Components page in the Android light theme"> | <img src="docs/images/components-android-dark.png" width="200" alt="Components page in the Android dark theme"> | <img src="docs/images/components-ios-light.png" width="200" alt="Components page in the iOS light theme"> | <img src="docs/images/components-ios-dark.png" width="200" alt="Components page in the iOS dark theme"> |

And a few of its pages:

| Chat | Carousels | Date and time |
|---|---|---|
| <img src="docs/images/chat-ios-dark.png" width="200" alt="Chat page in the iOS dark theme"> | <img src="docs/images/carousels-ios-light.png" width="200" alt="Carousels page in the iOS light theme"> | <img src="docs/images/date-and-time-android-light.png" width="200" alt="Date and time page in the Android light theme"> |

*Exported from the sampler on a Galaxy S20 and an iPhone 14 Pro.*

[Components](docs/components.md) has a picture of every group of controls on both platforms and maps each control to its UIKit, SwiftUI, Compose and Flutter counterpart.

We also added Compose-like hooks for setting accent colors. Completely custom brand designs can be done by adding more custom CSS or by generating a completely custom agent style sheet.

## What sets it apart

To our knowledge these are things that other cross-platform toolkits do not offer, or not in this form:

- **Both platforms' looks are in every build, and either runs anywhere.** The Android skins run on an iPhone, the iOS skins on an Android phone, and both in a window on the desktop. An app can switch between them while it runs, so one device, or no device at all, is enough to check both. Flutter keeps Material and Cupertino as two sets of widgets that an app picks from in code, and Compose Multiplatform draws Material on both systems.
- **One component tree for both platforms.** `new Button()` or `new BottomSheet()` is the same line for iOS and Android. The stylesheet picks the skin, the metrics and the motion, so there is no `if (ios)` in an app and no second widget tree to keep in step.
- **The app is developed on the desktop JVM.** It runs in a phone-sized window with either theme, with the IDE's debugger and hot swap and without an emulator, and the same project builds into a desktop executable.
- **Headless tests of the real controls.** JUnit tests tap, drag and type on the same nodes that run on the phone, on stepped time, so a spring or a fling is deterministic. A test can render every screen in both themes, light and dark, without a device, as the sampler's build does.
- **A test for drawing cost.** `SlowPaths.assertNone(root)` fails a build when a screen draws something that leaves the renderer's fast path on a phone, before anyone has to notice a stutter on a device.
- **Stock JavaFX controls and code come along.** `MobileTheme.install()` restyles `Button`, `ListView`, `ComboBox`, `DatePicker` and the rest, with the platform's touch scrolling, text selection and menus. Existing JavaFX views and an app's desktop code base carry over.
- **A library, not a toolchain.** A plain Maven project, an ordinary Android Studio project and an ordinary Xcode project. No build plugin to apply. The first build writes the Android and the Xcode project, and from then on they are the app's, with its manifest, its `Info.plist` and its signing.
- **Ahead-of-time compiled Java.** GraalVM `native-image` turns the app, JavaFX and the JDK into one native library, with no interpreter or JIT on the phone, and service modules bring their C and Objective-C as sources that the app's build compiles for its target.
- **The system's own input, not an imitation of it.** The software keyboard works through each platform's text input protocol, so predictions, corrections and composed text behave as in a native field, a fling takes its speed from the system's touch samples, and VoiceOver and TalkBack read the controls.

## Beta Status

While our team has significant experience with JavaFX, this project is too large to be built from scratch with a small team, and we made significant use of AI agents as a multiplier to generate large parts of the code.

Note that this kind of porting work with clear verification criteria is generally well-suited for agents, and that we have spent significant time to review the behavioral correctness, look and feel, and the general approach with respect to performance. However, we expect the public APIs to still need to be iterated on once other applications run into missing features or rough edges.

We have held back the initial release for several weeks/months already for further review, but we don't think that it is possible to provide a fully polished API on first-try. Given that we are already using it in production and had several requests for a release, we have decided to do an early '0.1' beta release so others can try it out and provide feedback.

## A first app

An app is a `MobileApplication` that fills a `MobileRoot`. The same class runs in a window on the desktop JVM, on Android and on iOS.

```java
public class MyApp implements MobileApplication {

    public static void main(String[] args) {
        MobileFxLauncher.launch(new MyApp(), args);
    }

    @Override
    public void start(MobileRoot root) {
        var count = new Label("0");
        var add = new Button("Add one");
        add.setOnAction(event -> count.setText(String.valueOf(Integer.parseInt(count.getText()) + 1)));
        var reset = new MenuItem("Reset");
        reset.setOnAction(event -> count.setText("0"));

        var content = new VBox(16, count, add);
        content.setAlignment(Pos.CENTER);
        var page = new Page("Counter", content);
        page.getTopAppBar().getOverflowItems().add(reset);
        var shell = new Shell();
        shell.addTab("Home", Icons.HOME, page);
        root.setContent(shell);
    }

}
```

It depends on one artifact, which brings the controls and the platform layer along:

```xml
<dependency>
    <groupId>us.hebi.mobilefx</groupId>
    <artifactId>mobilefx-host</artifactId>
    <version>0.1.0</version>
</dependency>
```

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

The quickest look at the controls is the sampler: open this repository in an IDE and run `us.hebi.mobilefx.sampler.Sampler` of `examples/example-sampler`. It opens a phone-sized window with the Android theme, or the iOS one with `-Dmobilefx.controls.platform=ios`. `examples/example-hellofx` is the first app above as a complete project, with its test and its Gradle and Xcode projects.

[Getting started](docs/getting-started.md) walks from an empty directory to this app on the desktop, an Android phone and an iPhone, and [Coming from desktop JavaFX](docs/from-desktop-javafx.md) says what differs on a phone.

[docs/your-own-project.md](docs/your-own-project.md) has the complete pom of an app with all its profiles and the build commands, [mobilefx-controls/README.md](mobilefx-controls/README.md) the use of every control, [docs/services.md](docs/services.md) sensors, camera, location, files and settings.

## How it works

### One component tree, a skin per platform

`MobileTheme.install()` makes one of two stylesheets the user-agent stylesheet of the application. The stylesheet picks the skin of every control, so the platform is a matter of CSS and not of the app's code.

```mermaid
flowchart LR
    tree["The app's scene<br/>Button, ListItem, Shell, BottomSheet"] --> theme["MobileTheme"]
    theme -->|"on an iPhone"| ios["ios.css"]
    theme -->|"on an Android phone"| android["android.css"]
    ios --> iosSkins["Cupertino skins<br/>springs, rubber band, SF"]
    android --> androidSkins["Material skins<br/>ripples, Material curves, stretch, Roboto"]
```

On the desktop the theme is Android's unless `-Dmobilefx.controls.platform=ios` asks for iOS, and `MobileTheme.setPlatform` switches while the app runs, as the sampler's palette menu does. Light and dark, the accent, the text size and the animations are settings of the same theme, which follow the phone unless the app sets them.

A control without a native twin on one platform takes the nearest native-feeling form there: a floating action button becomes the last button of the iOS top bar, a snackbar an iOS banner, and Android borrows the wheel picker.

[docs/components.md](docs/components.md) lists the controls with their native counterparts and the skin each stylesheet picks, [docs/theming.md](docs/theming.md) how to brand and style an app, [mobilefx-controls/docs/css-reference.md](mobilefx-controls/docs/css-reference.md) the color tokens and CSS properties.

### What is in the repository

```mermaid
flowchart TB
    app["Your app"] --> host["mobilefx-host<br/>launch, surface, touch, keyboard, screen reader"]
    host --> controls["mobilefx-controls<br/>controls, skins, themes, motion"]
    host --> platform["mobile-platform<br/>app state, directories, permissions, packaging"]
    app -.-> services["mobile-network, mobile-sensors, mobile-camera<br/>mobile-location, mobile-files, mobile-pictures, mobile-browser"]
    services --> platform
    app -.-> views["mobilefx-camera<br/>mobilefx-web, -media, -maps (experimental)"]
    views -->|"NativeView"| controls
    controls --> javafx["JavaFX 27 from Maven Central"]
    host --> javafx
```

| Module | What it is |
|---|---|
| `mobilefx-controls` | The controls, their skins and the two themes. Plain JavaFX without native code, so it also runs on the desktop JVM |
| `mobilefx-styles` | The SCSS that the two stylesheets are generated from, on top of AtlantaFX |
| `mobilefx-host` | What a JavaFX app needs on a phone: `MobileApplication`, the Android activity and the iOS Swift package that start it, the keyboard, the safe area, the screen reader |
| `mobile-platform` | The base without JavaFX: the app's state and directories, permissions, settings, and the build steps that package an image for Android and iOS |
| `mobile-network`, `-sensors`, `-camera`, `-location`, `-files`, `-pictures`, `-browser` | One operating system service each, optional, also without JavaFX |
| `mobilefx-camera` | The camera's live preview as a node, over `mobile-camera` |
| `mobilefx-web`, `-media`, `-maps` | The platform's web view, video player and map as nodes. Experimental in 0.1 |
| `examples` | `example-hello` (no JavaFX), `example-hellofx` (the smallest JavaFX app), `example-services` (a page per service) and `example-sampler` (the controls in both themes) |

[docs/modules.md](docs/modules.md) describes each module, [docs/host.md](docs/host.md) what the host does at run time, [docs/native-modules.md](docs/native-modules.md) how a module brings native code and permissions.

### From Maven to the phone

MobileFX has no build plugin of its own. An app is a plain Maven project that GraalVM's `native-image` compiles ahead of time into one native library, with JavaFX linked in statically by [StaticFX](https://github.com/HebiRobotics/jfx-static-feature). An ordinary Android Studio or Xcode project then wraps that library.

```mermaid
flowchart TB
    project["Maven project<br/>the app, MobileFX, JavaFX from Maven Central"]
    project --> preview["mvn compile exec:java<br/>the JVM preview in a desktop window, on any OS"]
    project --> image["native-image of Oracle GraalVM 25.5<br/>run by the profile of a target"]

    image --> android["mvn -Pandroid package<br/>on Linux x86_64 with the Android NDK"]
    android --> module["target/android<br/>a Gradle library module with the image, the Android sources, the permissions, FxActivity"]
    module --> gradle["Gradle project android/<br/>written by the first build, then the app's"]
    gradle --> apk["APK or AAB"]

    image --> ios["mvn -Pios package<br/>on an Apple Silicon Mac with Xcode"]
    ios --> framework["MyApp.framework"]
    framework --> xcode["Xcode project<br/>main.swift calls MobileFxHost.run"]
    xcode --> ipa["app on an iPhone, TestFlight"]

    image --> desktop["mvn -Pdesktop package<br/>on the OS it is built for"]
    desktop --> exe["an executable with JavaFX linked in"]
```

`mvn compile exec:java` runs the main class that the exec plugin of the app's pom names, `app.mainClass` in the pom of [Your own project](docs/your-own-project.md). Of the examples only `example-hellofx` names one, `us.hebi.mobilefx.example.hello.HelloFx`, and the others run from the IDE.

While the image is built, three build-time features do the work that a mobile toolchain usually hides in a plugin. They come with the jars on the class path, so the app's pom only names the target:

```mermaid
flowchart LR
    subgraph classpath["On the class path"]
        code["the app and the MobileFX jars"]
        natives["C and Objective-C sources<br/>in the jars of the modules"]
        fxlibs["jfx-mobile-libs<br/>the phones' JavaFX classes and<br/>static JavaFX archives per target"]
        jdklibs["jdk-mobile-libs<br/>static JDK archives per target"]
    end
    code --> build["native-image"]
    fxlibs --> staticfx["StaticFX<br/>picks the archives of the target<br/>and links JavaFX into the image"]
    natives --> link["MobileLinkFeature<br/>compiles the natives with the<br/>target's own compiler"]
    jdklibs --> build
    staticfx --> build
    link --> build
    build --> lib["one native library<br/>Java, JavaFX and all native code"]
    lib --> pack["MobilePackageFeature<br/>writes the Gradle module or the .framework"]
```

The Android project, its manifest and signing, and the Xcode project, its `Info.plist` and signing, stay the app's own. On Android the generated library module's manifest carries what the modules ask for, and Gradle merges it into the app's; on iOS the build writes a sample `Info.plist` with their keys, to copy once.

[docs/building.md](docs/building.md) has the toolchain and the commands per target, [docs/your-own-project.md](docs/your-own-project.md) the pom with every flag and the table of versions that move together, [docs/store-publishing.md](docs/store-publishing.md) the way to Google Play and TestFlight.

### How things are chosen

Nothing in an app's code asks which system it runs on. These are the places where that is decided instead:

| What | When | Decided by |
|---|---|---|
| Target system and CPU | image build | the Maven profile: `android`, `ios`, `ios-simulator` or `desktop` |
| JavaFX's native side | image build | StaticFX links the archives of the target: Monocle with OpenGL ES on Android, the iOS glass with OpenGL ES on iOS, the desktop's own pipelines on the desktop |
| Native code of a service | image build | each service is Java with a fallback for the JVM, and the image swaps in the C or Objective-C of its target |
| Skins, sizes and motion | launch, or `MobileTheme.setPlatform` | the system the app runs on. On the desktop Android unless `-Dmobilefx.controls.platform=ios` |
| Light or dark | while it runs | the system's appearance, or `MobileTheme.setAppearance` |
| Accent color | while it runs | the platform's stock color, or `MobileTheme.setAccent` |
| Text size | while it runs | Dynamic Type on iOS and the font scale on Android, for all text with a `TextRole` |
| Animations | while it runs | the system's reduced motion setting, or `MobileTheme.setAnimations` |
| Language | launch | the first of the phone's languages that the app declares, else English |

[docs/architecture.md](docs/architecture.md) explains the mechanisms: the theme, the layers of the scene, the phases of a frame, touch, text input, the hosts, rendering and how to debug each.

## Debugging and testing

Most work happens on the desktop JVM, where the app runs in a phone-sized window with either theme, a debugger and hot reload of the IDE. Tests run there too, headless and on stepped time: the package `us.hebi.mobilefx.testing` finds nodes, sends touches and steps frames, and `SlowPaths.assertNone` fails when a scene draws something that is slow on a phone. On a phone the host has a frame counter (`-Dmobilefx.frameCounter=true`), and `System.Logger` goes to logcat and the system log of iOS.

[docs/testing.md](docs/testing.md) has the test setup and examples, [docs/architecture.md](docs/architecture.md#debugging-and-testing) the tools and switches, [docs/performance.md](docs/performance.md) what to avoid in CSS and controls, [docs/troubleshooting.md](docs/troubleshooting.md) what to do when something does not start.

## App size and memory

A JavaFX app costs about this much more than the same one-screen app written natively, Compose on Android and UIKit on iOS. Both sides were signed release builds of a label above a button that counts taps, arm64 only, measured in November 2026 on a Galaxy S20 (Android 13) and an iPhone 14 Pro (iOS 27.2), with the JavaFX app built at `-Os`.

| | Android | iOS |
|---|---:|---:|
| Download (compressed app) | +14.7 MB | +13.0 MB |
| Installed | +41.0 MB | +34.2 MB |
| RAM 10 s after launch, at rest | +129 MiB (PSS) | +168 MiB (footprint) |

Nearly all of it is the native image with JavaFX linked in, 39.6 MB for Android and 34.2 MB for iOS uncompressed. On Android, shrinking the app's Java code with R8 as a Compose app does saves another 2 MB.

## Limitations

There is no background execution and no image cache, right-to-left layouts are untested, and the screen reader bridge is not complete. Android builds need a Linux x86_64 host and iOS builds an Apple Silicon Mac. [docs/limitations.md](docs/limitations.md) has the full list and where the screen readers differ from native, [docs/components.md](docs/components.md#not-covered-yet) the components that are not covered yet.

## Documentation

[docs/](docs/README.md) lists every page.

## License

MobileFX is licensed under the [Apache License 2.0](LICENSE), except `mobilefx-host`, which carries fixes copied from JavaFX's own sources and is under JavaFX's license, the GPL 2 with the Classpath Exception ([its LICENSE](mobilefx-host/LICENSE)); apps link it under any license, as they link JavaFX. An app built with it contains third-party code under its own licenses, all of which a `LicensesPage` in the app lists for its users:

- OpenJFX, the jars from Maven Central and the static archives of `jfx-mobile-libs`, under the GPL 2 with the Classpath Exception.
- The JDK, the classes and the static archives of `jdk-mobile-libs`, under the GPL 2 with the Classpath Exception.
- The runtime that Oracle GraalVM's `native-image` compiles into the image, under the GraalVM Free Terms and Conditions (GFTC), or the GPL 2 with the Classpath Exception when the Community Edition built it.
- [AtlantaFX](https://github.com/mkpaz/atlantafx) (MIT), which the themes build on, Roboto (SIL Open Font License), which the Android theme ships, and Google's material-color-utilities (Apache 2.0) for the accent colors.
