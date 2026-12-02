# App guidelines

The rules that are easy to get wrong when writing an app with MobileFX. The [components](components.md) page and the [controls reference](../mobilefx-controls/README.md) say which control to use, and `examples/example-sampler` shows every one of them.

## App code

- The app is a `MobileApplication` whose `main` calls `MobileFxLauncher.launch`. Do not write a JavaFX `Application` with a `Stage`: only the launcher connects the theme to the phone's dark mode, text size, keyboard, back and safe area.
- Put the app's content into the `MobileRoot` it gets in `start`. Use a `Shell` with `Page`s for navigation.
- Never branch on the operating system for looks or behavior. One control covers both platforms, and the stylesheet picks its form.
- Use the stock JavaFX controls where they exist (`Button`, `TextField`, `ListView`, `ComboBox`, `DatePicker`). The theme gives them the platform's skin; never create or configure a `*Skin` class in app code, they are not API. Use the MobileFX control where JavaFX has none (`Switch`, `BottomSheet`, `ListItem`).
- Show dialogs, sheets, menus and messages with the MobileFX overlays (`SceneDialog`, `BottomSheet`, `ActionSheet`, `Snackbar`), not with JavaFX's `Dialog`, `Alert` or `Popup`. A phone has one window.
- Give text a `TextRole` instead of a font size, so it follows the system's text size. Use the color tokens (`-color-...`) instead of fixed colors, so it follows light and dark.
- Keep content out of the system's bars with `MobileFx.safeAreaProperty()` when it is not inside a `Shell`, which does it itself.
- Change nodes and state in event handlers, not in `layoutChildren`. Never call `applyCss()` or `layout()` to force a pass.
- Stop animations when they are done. A page at rest must not redraw.
- Ask for a permission when the user uses the feature, never at launch.

## Building

- Develop and test on the desktop JVM. Build a phone image only to check on a device: it takes minutes.
- An Android image builds only on Linux x86_64, with Oracle GraalVM and the Android NDK. An iOS image builds only on an Apple Silicon Mac with Xcode. The versions are in the table of [Your own project](your-own-project.md), and they move together: do not raise one alone.
- The image must be built from the class path, not the module path.
- `app.name` in the pom names the image and every file derived from it. Do not rename build outputs by hand.
- The app's manifest, `Info.plist`, Gradle project and Xcode project belong to the app. The build writes only the files that are missing and never overwrites the app's.
- The libraries are on Maven Central from the 0.1 release on. Before it, run `mvn install -DskipTests` in a checkout of this repository first.

## Testing

`mobilefx-controls` contains the package `us.hebi.mobilefx.testing` for an app's own JUnit tests: `@FxTest` runs a test on the FX thread on stepped time, `Find` looks nodes up by text or type, `Touch` taps and drags, `FxTester` steps frames, and `SlowPaths.assertNone(root)` fails when a scene would draw slowly on a phone. Do not write tests that sleep or depend on the wall clock. Set `com.sun.scenario.animation.fixed.pulse.length=true` as a surefire system property, so stepped time also holds when another test starts JavaFX first. [Testing](testing.md) has the setup and examples.
