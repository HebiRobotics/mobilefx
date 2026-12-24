# App guidelines

The following rules are easy to get wrong when writing an app with MobileFX. [Components](components.md) and the [controls reference](../mobilefx-controls/README.md) describe which control to use, and `examples/example-sampler` shows all of them.

## App code

- An app is a `MobileApplication`, and its `main` calls `MobileFxLauncher.launch`. Do not write a JavaFX `Application` with a `Stage`. [The JavaFX host](host.md) explains why.
- Put the content of the app into the `MobileRoot` passed to `start`. Use a `Shell` with `Page`s for navigation.
- Never check the operating system to change the look or behavior. Each control covers both platforms, and the stylesheet selects how it looks and behaves.
- Use the stock JavaFX controls where they exist (`Button`, `TextField`, `ListView`, `ComboBox`, `DatePicker`). The theme gives them the skin of the platform. Use the MobileFX control where JavaFX has none (`Switch`, `BottomSheet`, `ListItem`).
- Never create or configure a `*Skin` class in app code, because the skins are not API.
- Show dialogs, sheets, menus, and messages with the MobileFX overlays (`SceneDialog`, `BottomSheet`, `ActionSheet`, `Snackbar`). A phone has only one window, so do not use `Dialog`, `Alert`, or `Popup` of JavaFX.
- Give text a `TextRole` instead of a font size, so it follows the text size of the system. Use the color tokens (`-color-...`) instead of fixed colors, so the colors follow light and dark mode.
- Add padding to the content of a page. A `Page` does not add any, so a plain `Label` or `Button` starts at the left edge of the screen. A `ListGroup` already has margins around its rows.
- Keep content outside a `Shell` clear of the system bars with `MobileFx.safeAreaProperty()`. A `Shell` does this automatically.
- Change nodes and state in event handlers, not in `layoutChildren`. Never call `applyCss()` or `layout()` to force a pass.
- Stop animations when they are done. A page at rest must not redraw.
- Ask for a permission when the user uses the feature, never at launch.

## Building

- Develop and test on the desktop JVM. A phone build takes minutes, so build one only to check something on a device.
- The native image of an app is the app compiled ahead of time into a library. An Android image can only be built on Linux x86_64 with Oracle GraalVM and the Android NDK. On Windows and macOS, use the `docker/android` container, which a Mac runs through Rosetta.
- An iOS image can only be built on an Apple Silicon Mac with Xcode.
- The versions are the properties at the top of `examples/example-hellofx/pom.xml`. They belong together, so do not upgrade only one of them. See [Your own project](your-own-project.md).
- The image must be built from the class path, not the module path.
- `app.name` in the pom sets the name of the image and of every file derived from it. Do not rename build outputs by hand.
- The app manifest, `Info.plist`, Gradle project, and Xcode project belong to the app. The build only writes missing files, as described in [Building](building.md#android).
- The libraries are on Maven Central from the 0.1 release on. Before that release, run `mvn install -DskipTests` in a checkout of this repository first.

## Testing

`mobilefx-controls` contains the package `us.hebi.mobilefx.testing` for the JUnit tests of an app:

- `@FxTest` runs a test on the FX thread with stepped time.
- `FxTestToolkit` shows a scene and steps frames.
- `Find` looks up nodes by text, style, or accessible text.
- `FakeTouch` taps and drags.
- `SlowPaths.assertNone(root)` fails if a scene would draw slowly on a phone.
- `SlowPathOutlines` is for the running app. It outlines the slow paths on the screen.

Do not write tests that sleep or depend on the wall clock. Set `com.sun.scenario.animation.fixed.pulse.length=true` as a surefire system property, so stepped time also works if another test starts JavaFX first. [Testing](testing.md) has the setup and examples.
