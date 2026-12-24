# App guidelines

This page lists the rules that are easy to get wrong when writing an app with MobileFX. The [components](components.md) page and the [controls reference](../mobilefx-controls/README.md) say which control to use, and `examples/example-sampler` shows every one of them.

## App code

- The app is a `MobileApplication` whose `main` calls `MobileFxLauncher.launch`. Do not write a JavaFX `Application` with a `Stage`. [The JavaFX host](host.md) explains why.
- Put the app's content into the `MobileRoot` passed to `start`. Use a `Shell` with `Page`s for navigation.
- Never branch on the operating system for looks or behavior. One control covers both platforms, and the stylesheet picks how it looks and behaves.
- Use the stock JavaFX controls where they exist (`Button`, `TextField`, `ListView`, `ComboBox`, `DatePicker`). The theme gives them the platform's skin. Never create or configure a `*Skin` class in app code, because the skins are not API. Use the MobileFX control where JavaFX has none (`Switch`, `BottomSheet`, `ListItem`).
- Show dialogs, sheets, menus, and messages with the MobileFX overlays (`SceneDialog`, `BottomSheet`, `ActionSheet`, `Snackbar`), not with JavaFX's `Dialog`, `Alert`, or `Popup`, because a phone has only one window.
- Give text a `TextRole` instead of a font size, so it follows the system's text size. Use the color tokens (`-color-...`) instead of fixed colors, so the colors follow light and dark mode.
- Keep content outside a `Shell` out of the system bars with `MobileFx.safeAreaProperty()`. A `Shell` does this by itself.
- Change nodes and state in event handlers, not in `layoutChildren`. Never call `applyCss()` or `layout()` to force a pass.
- Stop animations when they are done. A page at rest must not redraw.
- Ask for a permission when the user uses the feature, never at launch.

## Building

- Develop and test on the desktop JVM. Build a phone image only to check something on a device, because a phone build takes minutes.
- An Android image builds only on Linux x86_64, with Oracle GraalVM and the Android NDK. On Windows and macOS that is the `docker/android` container, which a Mac runs through Rosetta. An iOS image builds only on an Apple Silicon Mac with Xcode. The versions are the properties at the top of `examples/example-hellofx/pom.xml`, see [Your own project](your-own-project.md). They move together, so do not upgrade one of them alone.
- The image must be built from the class path, not the module path.
- `app.name` in the pom sets the name of the image and every file derived from it. Do not rename build outputs by hand.
- The app's manifest, `Info.plist`, Gradle project, and Xcode project belong to the app. The build writes only the missing files, as [Building](building.md#android) describes.
- The libraries are on Maven Central from the 0.1 release on. Before that release, run `mvn install -DskipTests` in a checkout of this repository first.

## Testing

`mobilefx-controls` contains the package `us.hebi.mobilefx.testing` for an app's own JUnit tests. `@FxTest` runs a test on the FX thread with stepped time, `Find` looks up nodes by text or type, `FakeTouch` taps and drags, `FxTestToolkit` steps frames, and `SlowPaths.assertNone(root)` fails when a scene would draw slowly on a phone. `SlowPathOutlines` from the same package runs in the app itself and outlines the slow paths on the screen. Do not write tests that sleep or depend on the wall clock. Set `com.sun.scenario.animation.fixed.pulse.length=true` as a surefire system property, so that stepped time also holds when another test starts JavaFX first. [Testing](testing.md) has the setup and examples.
