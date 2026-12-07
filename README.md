# MobileFX

MobileFX is a JavaFX library for writing Android and iOS apps in Java using GraalVM Native Image.

<p align="center">
  <a href="docs/graphics/hero-light.png">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/hero-dark.png">
      <img src="docs/graphics/hero-light.png" width="800" alt="The sampler's Showcase tab on two phones in the Material and Cupertino styles, each in front of the same screen in the other color mode">
    </picture>
  </a>
</p>

All controls are drawn by JavaFX and styled by stylesheets that follow the latest designs of Android's Compose and iOS's UIKit and SwiftUI libraries. Each stylesheet sets the look, the behavior (skin), and the matching motion (animations). That allows a single component tree to look native on either platform without any OS branches in the app's code:

```css
/* android.css */
.time-picker { -fx-skin: "us.hebi.mobilefx.controls.DialTimePickerSkin"; }
.slider      { -fx-skin: "us.hebi.mobilefx.controls.MaterialSliderSkin"; }

/* ios.css */
.time-picker { -fx-skin: "us.hebi.mobilefx.controls.WheelTimePickerSkin"; }
.slider      { -fx-skin: "us.hebi.mobilefx.controls.CupertinoSliderSkin"; }
```

<p align="center">
  <a href="docs/graphics/swatch-light.png">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/swatch-dark.png">
      <img src="docs/graphics/swatch-light.png" width="680" alt="The time picker and the slider in the Material and Cupertino styles, light and dark: a clock dial and wheels">
    </picture>
  </a>
</p>

Both styles are independent of the underlying hardware platform and can be switched at runtime, so an iOS device can be used to test Material styling and vice versa. Using Material on iOS also adds a fake system bar with a back button. Below are four pages of the sampler app running on an iPhone 14 Pro in both styles:

<p align="center">
  <a href="docs/graphics/screens/onboarding-android-light.png"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/graphics/screens/onboarding-android-dark.png"><img src="docs/graphics/screens/onboarding-android-light.png" width="200" alt="The onboarding screen in the Material style"></picture></a>
  <a href="docs/graphics/screens/components-ios-light.png"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/graphics/screens/components-ios-dark.png"><img src="docs/graphics/screens/components-ios-light.png" width="200" alt="Components overview in the Cupertino style"></picture></a>
  <a href="docs/graphics/screens/live-charts-device-android-light.png"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/graphics/screens/live-charts-device-android-dark.png"><img src="docs/graphics/screens/live-charts-device-android-light.png" width="200" alt="Live waveform and spectrogram of the microphone at 48 kHz in the Material style"></picture></a>
  <a href="docs/graphics/screens/3d-viewer-demo-ios-light.png"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/graphics/screens/3d-viewer-demo-ios-dark.png"><img src="docs/graphics/screens/3d-viewer-demo-ios-light.png" width="200" alt="HEBI's T8 actuator on a floor grid in the 3D viewer in the Cupertino style"></picture></a>
</p>

The components implement native-like resizing, so apps automatically adapt to tablet and desktop screens. Desktop apps can opt into a JavaFX keyboard that matches the specified look, so a Raspberry Pi 5 in kiosk mode can look like an Android or iOS tablet (`-Dmobilefx.kiosk=true`):

<p align="center">
  <a href="docs/graphics/kiosk-light.png">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/kiosk-dark.png">
      <img src="docs/graphics/kiosk-light.png" width="800" alt="The sampler's Text fields page in kiosk mode on a Raspberry Pi 5 touch panel, with the software keyboard up">
    </picture>
  </a>
</p>

We added analogs for most native components as well as selected extra widgets like a photo viewer. The design generally follows the native behavior as closely as possible, but we made minor deviations where we found them appropriate. For example, if 99% of users set a flag, we made that flag the default behavior.

MobileFX also integrates with native text input (predictions, autocorrect, and composed text), platform components such as maps, camera, web, and video views, as well as OS services such as sensors and file handling. Support for screen readers (VoiceOver and TalkBack) still needs further development, but they are already supported by most components.

## The main structure

Mobile apps are limited to a single _Scene_, so we run everything in a _MobileRoot_ container that handles native interactions and provides a custom layer structure for overlays. One level lower, a _Shell_ holds the bottom tabs and a stack of pages per tab. Each _Page_ defines the content and its own top bar:

<p align="center">
  <a href="docs/graphics/structure-light.png">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/structure-dark.png">
      <img src="docs/graphics/structure-light.png" width="800" alt="The Showcase screen with MobileRoot, TopAppBar, Page, and the Shell tabs marked, a pushed Chat page and the Settings tab beside it">
    </picture>
  </a>
</p>

This structure is the same for all platforms. The snippet below shows a custom app implementing _MobileApplication_ and filling a provided _MobileRoot_:

```java
public class DemoApp implements MobileApplication {

    public static void main(String[] args) {
        MobileFxLauncher.launch(new DemoApp(), args);
    }

    @Override
    public void start(MobileRoot root) {
        var shell = new Shell();
        shell.addTab("Showcase", Icons.HOME, new Page("MobileFX", demoContent));
        shell.addTab("Settings", Icons.SETTINGS, new Page("Settings", settingsContent));
        root.setContent(shell);
    }

}
```

Pushed pages go on top of the active stack and pop off when users navigate back via the back button or an edge swipe:

```java
page.getShell().push(new Page("Title", content));
```

Overlays (dialogs, sheets, snackbars, menus, etc.) are shown via provided utilities that work with _MobileRoot_:

```java
button.setOnAction(event -> SceneDialog.confirm(
        button, "Delete?", "Delete the content for good.", onDeleteAction));
```

_MobileRoot_ stacks everything in the scene in a fixed order: the app's content at the bottom, and above it one layer per kind of overlay. It also handles native integration like OS insets and keyboard movements.

<p align="center">
  <a href="docs/graphics/layers-light.png">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/layers-dark.png">
      <img src="docs/graphics/layers-light.png" width="800" alt="The layers of the scene pulled apart: content at the bottom, then sheets, dialogs, snackbars, menus and tooltips, and the system overlay">
    </picture>
  </a>
</p>

Empty layers are skipped for drawing and touch handling, so a touch goes to the topmost visible component under the finger. Within a layer, items stack in the usual z-order. The back action closes the last-shown overlay before popping the content page.

The only exception is a _NativeView_ used for showing native content. During rendering, it clears the area in the resulting JavaFX frame ("hole punching") and lets any native component drawn behind the app show through. Everything drawn by JavaFX above the native node stays visible. This lets us integrate with optimized native components like maps, browser windows, or camera views while overlaying a custom menu:

<p align="center">
  <a href="docs/graphics/native-view-light.png">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/native-view-dark.png">
      <img src="docs/graphics/native-view-light.png" width="800" alt="The native map below the JavaFX scene, which leaves a hole at the NativeView, and the result on the phone">
    </picture>
  </a>
</p>

Note that interactions with native components do not invalidate the JavaFX parts, so there is no additional drawing work compared to a fully native implementation.

## Getting started

Each app depends on `mobilefx-host`, which adds the controls and native code for core platform integration. The `mobilefx-incubator` module is an optional dependency for experimental services that may or may not become features in the future.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

<p align="center">
  <a href="docs/graphics/modules-light.svg">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/modules-dark.svg">
      <img src="docs/graphics/modules-light.svg" width="800" alt="Module dependencies: Your app depends on mobilefx-host, and the experimental mobilefx-incubator depends on mobilefx-platform. mobilefx-host depends on mobilefx-controls, mobilefx-platform (without JavaFX), and JavaFX 27 directly, with mobilefx-controls also depending on JavaFX 27">
    </picture>
  </a>
</p>

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-host</artifactId>
    <version>0.1.0</version>
</dependency>
```

Applications can be run on a desktop JVM from an IDE or with an exec plugin via `mvn compile exec:java`. The default settings start a phone-sized window with the Android theme, or the iOS one with `-Dmobilefx.style=ios`.

The best way to get started is to run the sampler application from this repo's [examples/](./examples/), and to use `examples/example-hellofx` as a template.

```bash
mvn install -DskipTests -pl examples/example-sampler -am
mvn compile exec:java -pl examples/example-sampler
```

## Building native apps

Once an app is ready to be deployed, we use GraalVM's `native-image` to compile the app ahead-of-time for any of the target platforms: Android, iOS, Windows, Linux, and macOS. Desktop deployments get a standalone executable while the mobile output is a native library that can be used from an ordinary Android Studio or Xcode project.

<p align="center">
  <a href="docs/graphics/build-pipeline-light.svg">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/build-pipeline-dark.svg">
      <img src="docs/graphics/build-pipeline-light.svg" width="800" alt="Build pipeline from a plain Maven project to Desktop JVM preview via mvn compile exec:java or ahead-of-time native-image compilation using StaticFX, MobileLinkFeature, and MobilePackageFeature for Android (-Pandroid), iOS (-Pios), and Desktop (-Pdesktop)">
    </picture>
  </a>
</p>

We are using stock Oracle GraalVM tools with three build-time plugins ([Features](https://www.graalvm.org/sdk/javadoc/org/graalvm/nativeimage/hosted/Feature.html)) for additional customization:

* [StaticFX](https://github.com/HebiRobotics/staticfx) adds static archives for JavaFX and the GraalVM jdk libs
* `MobileLinkFeature` adds native sources from the classpath into the native-image
* `MobilePackageFeature` handles permissions, native integration, and creates platform-bundles

Each target is a Maven profile that adds `jdk-mobile-libs`, `jfx-mobile-libs`, and `jfx-static-feature` to the build and sets the target platform for `native-image`. GraalVM mobile builds are sensitive to toolchain versions, so we currently test and support only the exact version combinations listed below:

| mobilefx | JavaFX (jfx-static/mobile-libs) | jfx-static-feature | Oracle GraalVM (jdk-mobile-libs) | Notes                                           |
|----------|--------------------------------|--------------------|----------------------------------|-------------------------------------------------|
| 0.1.0    | 27.0.1 (27.0.1-1)              | 1.2                | 25.6  (25.6.5.1)                 | Java 25, Android NDK r29 and API 28+, iOS 15.0+ |

GraalVM does not support full cross-compilation, so Android images can only be built on Linux x86_64 or a Docker container, and iOS images require Apple Silicon.

<div align="center">

<table>
  <caption><b>Supported Build Hosts</b></caption>
  <tr><th>Host</th><th>Android<br><code>-Pandroid</code></th><th>iOS<br><code>-Pios</code></th><th>Desktop<br><code>-Pdesktop</code></th></tr>
  <tr><td>Windows</td><td align="center">✔️ Docker</td><td align="center">❌</td><td align="center">✔️</td></tr>
  <tr><td>Linux</td><td align="center">✔️ x86_64</td><td align="center">❌</td><td align="center">✔️</td></tr>
  <tr><td>macOS</td><td align="center">✔️ Docker (Rosetta)</td><td align="center">✔️ Apple Silicon</td><td align="center">✔️</td></tr>
  <tr><td><b>Output</b></td><td align="center"><code>android/…/lib&lt;app&gt;.so</code><br><code>.aab</code> via Gradle</td><td align="center"><code>iphoneos/&lt;App&gt;.framework</code><br><code>.ipa</code> via Xcode</td><td align="center"><code>&lt;App&gt;</code> or <code>&lt;App&gt;.exe</code></td></tr>
</table>

</div>

The build writes its output to `target/`. On Android, `android/` is a Gradle library module included by the app's Gradle project. On iOS, the Xcode project under `ios/` embeds `target/iphoneos/<App>.framework` together with the `MobileFxHost` Swift package. Users are responsible for handling the Android Studio and Xcode projects with their manifest, `Info.plist`, and signing.

The sampler's [pom](examples/example-sampler/pom.xml) and the [CI workflows](.github/workflows) show a complete setup that builds and publishes to both stores.

For reference, a small mobile app is currently about 12-15 MB compressed (30-40 MB raw) and uses 130-170 MB more RAM than the raw native wrapper by itself. Most of the RAM goes into rendering buffers.

## Internal hooks

Viewed from the Android or iOS app, the whole JavaFX app is contained in a native library and looks similar to a game engine. The host app creates a surface and hands it to the library to draw into. Touches and other input get converted to JavaFX events. The host also passes on the touch samples with their native timestamps. The controls use them to match the platform's scrolling and fling. The frame pulses use adaptive VSync, so we get 0 fps when idle and 120 fps during animation.

<p align="center">
  <a href="docs/graphics/runtime-host-light.svg">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/graphics/runtime-host-dark.svg">
      <img src="docs/graphics/runtime-host-light.svg" width="800" alt="Runtime boundary between the native Android or iOS host app and the compiled JavaFX native library: the host provides the surface, OS insets, touch samples with native timestamps, IME, and native views, while the native library renders frames at 0 to 120 fps and patches Prism and Glass via GraalVM substitutions">
    </picture>
  </a>
</p>

Many of the hooks needed for this integration (e.g. VSync, hole punching, iOS font rendering, and various bugfixes) are unfortunately not publicly accessible in JavaFX, so we rely on several internal APIs as well as GraalVM substitutions of Prism internals. A [substitution](https://blog.frankel.ch/solving-substitution-graalvm-issue/) is a Native Image mechanism to replace an internal method with custom code. For example, the simplified snippet below replaces the advance calculation with CoreText:

```java
@Platforms(Platform.IOS.class)
@TargetClass(className = "com.sun.javafx.font.PrismFontFile")
final class Target_PrismFontFile {

    @Alias // CoreText's advance for the actual weight and size
    native float getAdvanceFromPlatform(int glyphCode, float ptSize);

    @Substitute // was: the advance from the font file's hmtx table
    public float getAdvance(int glyphCode, float ptSize) {
        return cache.computeIfAbsent(glyphCode, ptSize, () -> getAdvanceFromPlatform(glyphCode, ptSize));
    }

}
```

Substitutions target internal classes, so they may break between releases. Most have been fairly stable, but they need to be re-evaluated for every release, and we make no compatibility claims beyond the versions in the compatibility table above.

## Why GraalVM Native Image?

The MobileFX controls and stylesheets are plain JavaFX and can run on a normal JVM, but we need some delivery mechanism to be able to run Java on mobile. While Android includes a VM that could run a subset of Java, iOS forbids any sort of JIT compilation at runtime. This leaves three deployment paths: (1) focus on Android and port JavaFX to a supported subset of features (see Gluon's [JavaFXPorts](https://docs.gluonhq.com/javafxports/)), (2) ahead-of-time (AOT) compile the application and call it as a native library (see Gluon's [legacy stack](https://docs.gluonhq.com/)), or (3) port a standard JDK in a way that is compliant with the iOS requirements (see Gluon's [Java on Mobile](https://openjdk-mobile.github.io/)).

AOT compiling via GraalVM Native Image actually works well and results in very good performance and startup times, but Gluon is migrating away from it because of two main issues. The first is a closed-world assumption that requires every app to collect its own reflection, JNI, and resource metadata. Collecting the metadata can be brittle, and there are still many libraries that are not well supported. The second is keeping up with releases. According to Gluon, "_every new release of iOS, Android, the AOT compiler, the JVM components or the JDK required patches and adjustments_", and each patch had to go through several layers of custom tools ([more background](https://ennerf.github.io/2026/09/18/JavaFX-27-Native-Image-on-a-Raspberry-Pi-5.html)). Their current efforts into Java on Mobile focus on an open-world JDK with an iOS-compliant Zero interpreter (no JIT) in combination with ahead-of-time compilation features of Project Leyden for performance.

While we agree with Gluon's assessment, we hope to mitigate the issues with AOT by using more off-the-shelf components, by leveraging recent advancements in GraalVM, and by automating some of the tedious parts with agents. The (Enterprise) Oracle GraalVM became free to use under the GFTC license in 2023, so we can use it directly without maintaining a custom fork of the Community Edition (CE). Oracle currently does not ship the required mobile binaries, but their JDK is open source, so we can build them ourselves and provide them via [StaticFX](https://github.com/HebiRobotics/staticfx). We also managed to implement all build system extensions as [GraalVM Features](https://www.graalvm.org/sdk/javadoc/org/graalvm/nativeimage/hosted/Feature.html), so the build runs on the stock `native-maven-plugin`. Lastly, we leave the most brittle step of final assembly and signing up to the user. This might degrade the user experience, but we believe it is better than shipping a new MobileFX release every time a required SDK level or permission model changes.

That leaves the closed-world assumption as the main hurdle, especially for reflection-heavy third-party libraries. However, between StaticFX providing exhaustive metadata for all of JavaFX, and our [Reachability Annotations](https://github.com/HebiRobotics/reachability-annotations) automatically generating the metadata for FXML/CSS and user apps at compile time, we expect that most JavaFX applications will no longer need to rely on the tracing agent for metadata. Additionally, GraalVM has recently introduced [Project Crema](https://github.com/oracle/graal/issues/11327), which adds an interpreter to the native image for an open-world model. We already tried it, and we have working prototypes for hot-reload of class files on Android.

Once Java on Mobile is production ready, MobileFX should be able to support it as well.

## Beta status

MobileFX 0.1 is our first beta release and we expect the public APIs to still undergo (potentially major) changes once other kinds of apps report missing features and rough edges.

We have a lot of experience with JavaFX and GraalVM and carefully considered the architectural choices, but the sheer size of this project is far beyond what a team of our size could have done manually. A significant part of the coding work was done by agents, and we haven't been able to review everything to the same standard yet. We know that agents can already work well with it, but we expect there to be various rough edges that will come up during manual programming. However, we think that it is better to release a beta version early instead of delaying the release by several more months. Feedback about rough edges is explicitly welcome.

One unfortunate consequence of using agents is that our JavaFX bugfixes stay in this repository and will not be contributed upstream due to OpenJDK's interim policy to not accept contributions generated by AI.

## Contributing

Bug reports and pull requests are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) says how to build and test.

## Further reading

This readme and the contained graphics are meant for human consumption.

Coding agents working with MobileFX should read [docs](docs/README.md) for more text-based details, and [llms.txt](llms.txt) for an indexed list of every page.

## License

MobileFX is licensed under the [Apache License 2.0](LICENSE), except `internal/bugfixes/AndroidColorGlyphScale.java` in `mobilefx-host`, which is derived from JavaFX and stays under GPL 2 with the Classpath Exception ([its license](mobilefx-host/LICENSE-GPL)).

An app built with MobileFX also includes third-party code under its own licenses (all listed automatically by the built-in `LicensesPage`):

- **OpenJFX:** jars from Maven Central and static archives of `jfx-mobile-libs` (GPL 2 with Classpath Exception)
- **JDK:** classes and static archives of `jdk-mobile-libs` (GPL 2 with Classpath Exception)
- **GraalVM runtime:** compiled into the native image under the GraalVM Free Terms and Conditions (GFTC), or GPL 2 with Classpath Exception when built with Community Edition
- **Themes:** [AtlantaFX](https://github.com/mkpaz/atlantafx) (MIT), Roboto (SIL Open Font License), and Google's `material-color-utilities` (Apache 2.0)

The sampler's photos, video clip, and 3D model of HEBI's robots and actuators live in `examples/example-sampler/assets` under their own [LICENSE](examples/example-sampler/assets/LICENSE).