# Testing an app

You can test an app's screens headless on the desktop JVM with JUnit. A test builds a page, finds what the user sees, taps, swipes, lets time pass, and checks the result. The tools are in the package `us.hebi.mobilefx.testing`, which is part of `mobilefx-controls`, so there is nothing more to depend on. They are the same tools used by the library's own tests. The package may change in any release.

In these tests, time does not come from a clock. The test steps it. A spring, a fling, or a snackbar's timeout therefore takes the same number of frames on every machine, and no test sleeps.

## Setup

The tests need JUnit Jupiter in the test scope. The library declares it as an optional dependency, so the app brings its own:

```xml
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>6.1.3</version>
    <scope>test</scope>
</dependency>
```

They also need two system properties:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-surefire-plugin</artifactId>
    <configuration>
        <systemPropertyVariables>
            <!-- animations in steps of 1/60 s per pulse, which a @FxTest steps without the wall clock -->
            <com.sun.scenario.animation.fixed.pulse.length>true</com.sun.scenario.animation.fixed.pulse.length>
            <!-- the platform whose motion the controls default to, android when left out -->
            <mobilefx.style>ios</mobilefx.style>
        </systemPropertyVariables>
    </configuration>
</plugin>
```

_FxTestToolkit_ sets the first property itself when it is the one that starts JavaFX. However, JavaFX reads it only once at startup. When another test starts the toolkit first (a bare `Platform.startup`, `Application.launch`), a later `@FxTest` fails with "steps the animations only with -Dcom.sun.scenario.animation.fixed.pulse.length=true". Setting the property here covers both cases. The tests run on JavaFX's headless platform. It needs JavaFX 26 or later and no display. On macOS, _FxTestToolkit_ also picks the software renderer when no `prism.order` is set. JavaFX's default there is Metal, which fails every frame of a headless window and asks for the next one, so a scene never comes to rest. When another test starts the toolkit first on macOS, set `prism.order` to `sw` in the surefire properties as well.

## A first test

```java
class CounterTest {

    @BeforeAll
    static void theme() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @FxTest
    void tapCounts() throws Exception {
        var count = new Label("No taps yet");
        var tap = new Button("Tap");
        tap.setOnAction(event -> count.setText("One tap"));

        var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new VBox(count, tap))), 393, 852);
        FakeTouch.tap(Find.byText(scene, "Tap", Button.class));

        Find.byText(scene, "One tap");
    }

}
```

- `FxTestToolkit.useTheme` starts JavaFX on its headless platform once per JVM. It also sets the theme's platform and color scheme, as the app's launch does. Without it, a scene has JavaFX's own desktop look.
- `@FxTest` in place of `@Test` runs the method on the FX thread with stepped time.
- `FxTestToolkit.showScene` shows the scene at a phone's size on the one stage of the JVM. A page that shows sheets, dialogs, or menus needs a _MobileRoot_ above it, as in the app.
- `Find.byText` returns the one visible node with that text. It throws when there is none or more than one, and the message says what it found, so a lookup is also a check.
- `FakeTouch.tap` taps the node's center the way a finger would. It throws when another node on top would get the tap.

## Finding nodes

_Find_ looks up what a user sees: the nodes in a scene that have a size and are visible, with all their parents visible too.

| Call | Finds |
|---|---|
| `Find.byText(scene, "Delete")` | the label or text with that text |
| `Find.byText(scene, "Delete", Button.class)` | the button, not a label with the same text |
| `Find.byStyle(scene, ".action-sheet .destructive")` | by a CSS selector |
| `Find.byAccessibleText(scene, "Refresh")` | by the text a screen reader says, for example for an icon button |
| `Find.allByText`, `allByStyle`, `allByAccessibleText` | all of them, in the scene graph's order |
| `Find.isShowing(node)` | whether a user could see the node |

Each takes a scene or a node to look under.

## Touching

_FakeTouch_ sends the mouse events made by JavaFX from a touch, at the same point where the system's events enter JavaFX. The scene therefore picks the node and keeps the target of the press, as it does for a real finger.

```java
FakeTouch.tap(button);
FakeTouch.doubleTap(photo);
FakeTouch.pinch(photo, 100, 300);                              // two fingers move from 100 to 300 px apart
FakeTouch.revealAndTap(lastRow);                               // scrolls to the row first
FakeTouch.swipe(list, 0, -200, Duration.seconds(1));           // slow: the list follows the finger
FakeTouch.swipe(list, 0, -200, Duration.millis(100));          // fast: the list keeps scrolling
FakeTouch.press(row); FakeTouch.moveTo(scene, x, y); FakeTouch.release(scene, x, y);
```

The duration of a swipe sets its speed, so a short one flings. Apart from the pinch, there is only one finger, and there is no keyboard. To type, change the field (`field.appendText("x")`) or fire a `KeyEvent` at the node.

## Letting time pass

Inside a `@FxTest`, no time passes until the test steps frames.

| Call | Does |
|---|---|
| `FxTestToolkit.waitForEvents()` | handles the queued events and the pulses they caused |
| `FxTestToolkit.advance(Duration.millis(300))` | steps that many frames of 1/60 s, which runs timers, animations, and pulses |
| `FxTestToolkit.waitForIdle(scene)` | steps until the scene is at rest, which means that no animation runs, no pulse is asked for, and the layout is done |
| `FxTestToolkit.waitForIdle()` | steps past every running motion and CSS transition |
| `FxTestToolkit.isIdle(scene)` | whether it is at rest now |

`waitForIdle` only moves time forward by the frames it needs, so a timer that is not yet due stays pending. A snackbar shows this:

```java
@FxTest
void snackbarGoesAfterItsTime() throws Exception {
    var root = new MobileRoot();
    var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 600);   // the theme is on from the class's @BeforeAll

    var snackbar = new Snackbar("Saved");
    snackbar.setDuration(Duration.seconds(4));
    snackbar.show(root);

    FxTestToolkit.waitForIdle(scene);                      // it has slid in
    assertTrue(snackbar.isShowing());

    FxTestToolkit.advance(Duration.seconds(4));       // its time passes
    FxTestToolkit.waitForIdle(scene);                      // it has left
    assertFalse(snackbar.isShowing());
}
```

When the scene is still busy after 10 s of stepped time, `waitForIdle` fails and reports what keeps it busy, with the animations that still run. That makes it a test for "nothing runs at rest" as well. A page with an animation that never stops does not settle.

## The theme of a test

`FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.DARK)` sets the platform and color scheme for the whole JVM and keeps them. You can call it from a `@BeforeAll`, or in the middle of a test that walks through all four combinations. The theme is global, so the next test class sees what the last one left, and each class sets what it needs. A class that wants to leave no trace calls `FxTestToolkit.resetTheme()`. It removes the scene from the shared stage, resets the theme's settings to their defaults, and clears the stylesheet:

```java
@AfterAll
static void reset() {
    FxTestToolkit.resetTheme();
}
```

A single scene can also take a platform's stylesheet without touching the JVM's theme:

```java
scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
scene.getPreferences().setReducedMotion(true);
```

### The default motion

The default motion can't change within a JVM, because the controls read the property `mobilefx.style` only once. On the desktop, `MobileOs.getDefaultPlatform()` is Android unless the property is `ios`. The tests of an app therefore use the motion of Android by default. The tests in this repository set `ios` in the surefire configuration of the root pom.

Tests for the motion of the other platform need a separate JVM, for example in a second execution of the surefire plugin. The test for the stretch at the end of a list on Android runs this way with `-Dmobilefx.style=android`.

## The phone in a test

_FakeHost_ stands in for the phone. It fakes what the system would report and records what the controls request from it. `close()` removes all its hooks.

```java
@FxTest
void pageKeepsClearOfTheNotch() throws Exception {
    try (var host = FakeHost.install()) {
        host.setSafeArea(new Insets(59, 0, 34, 0));        // an iPhone's bars
        host.setFontScale(1.3);                            // the system's text size
        host.setDark(true);

        var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new MyPage())), 393, 852);
        FxTestToolkit.waitForIdle(scene);
        ...
        List<Haptic> played = host.getHaptics();           // what the controls asked the phone to play
    }
}
```

_FakeHost_ records haptics, the nodes that the keyboard was asked to come up or go down for, orientation locks, keep-screen-on, and the appearance passed to the system. `setKeyboardOwner(node)` says that the software keyboard is up for a node. It has to be called before the scene is created.

## Drawing cost

_SlowPaths_ finds what would leave the renderer's fast path on a phone, by the rules of [Performance](performance.md). It runs on the JVM but counts the way the phones draw.

```java
@BeforeAll
static void theme() throws Exception {
    FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
}

@Test
void pageDrawsOnTheFastPath() throws Exception {
    var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new MyPage())), 393, 852);
    FxTestToolkit.waitForEvents();
    FxTestToolkit.runAndWait(() -> SlowPaths.assertNone(scene.getRoot()));
}
```

The failure lists each node and its rule, for example "clip | #avatar Region#clip (clips that are not plain rectangles)". `SlowPaths.find` returns the list instead. That suits an app that accepts a few slow paths and compares them against a file, as the sampler's `SlowPathsTest` does. Run the check for both platforms and in the states that add styles (pressed, selected, and disabled).

## Pictures

_SnapshotWriter_ writes nodes as PNG files without AWT, so the same code works on a phone. With `FxTestToolkit.freezeMotion()`, every frame is an end state. No animations run, and progress indicators stand still. For the progress indicators `freezeMotion()` sets `-Dmobilefx.testing.stillProgress=true`, a test hook. A snapshot outside of _FxTestToolkit_ can set it as well.

```java
@FxTest
void snapshots() throws Exception {
    try (var frozen = FxTestToolkit.freezeMotion();
         var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
        snapshots.setScale(1);
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
            var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new MyPage())), 393, 852);
            FxTestToolkit.waitForEvents();
            snapshots.setDirectory(platform.name().toLowerCase(Locale.ROOT) + "-light");
            snapshots.write("my-page", scene.getRoot());
        }
    }
}
```

A scene's root is written as the window shows it, and a scroll pane's content is written as the whole page. `SnapshotWriter.toZip` writes one zip with a manifest instead. A snapshot of a scene has no system bars, but store screenshots show them. `SystemBarsPreview` (in `us.hebi.mobilefx.controls`) draws a status bar and a home indicator or navigation bar into the picture. It is shown with `MobileRoot.showSystemBarsPreview()`, or with a `MobileOs` for another system's bars, such as a test's iPhone on the desktop.

The library does not compare pictures. The sampler writes its pages on every build for people to look at, and a project that wants pixel comparisons adds its own.

A few of the repository's own tests write pictures or take measurements, and they run only on request:

- `-Dmobilefx.sheetCards=true`: `SheetCardsDumpTest` of `mobilefx-controls` draws an iPhone's sheet cards into `target/sheet-cards`.
- `-Dmobilefx.controlPictures=true`: `SamplerControlPicturesTest` writes one picture per control for the controls README into `target/control-pictures`.
- `-Dmobilefx.fontScaleSnapshots=true`: `SamplerFontScaleTest` renders every sampler page at the font scales 1.0, 1.3, and 2.0 into `target/snapshots-font`, and `-Dmobilefx.fontScales` picks other scales.
- `-Dmobilefx.benchmarks=true`: the sampler's chart benchmarks in `ChartsDemoTest`, `SpectrogramTest`, and `SpectrogramUploadTest`, which log the cost per frame of the waveform and the spectrogram.

## What these tests do not cover

- The image. Missing reflection or resource metadata, missing locales, and anything else that only exists after `native-image` show up only on a phone or in a desktop image (`mvn -Pdesktop package`).
- The system's side. This includes the real software keyboard with its predictions, the screen readers, permissions, the camera preview, and fonts. A font on the desktop is not the phone's font, so text widths differ a little.
- JavaFX's touch branches. On the desktop JVM, JavaFX's own skins behave as they do for a mouse in a few places, for example when a scroll bar shows. Starting the test JVM with the properties set by the phones (`-Dcom.sun.javafx.touch=true -Dcom.sun.javafx.isEmbedded=true` and the others of the root pom's `touch.argLine`) covers those cases. `FxTestToolkit.isTouch()` tells a test which kind of run it is in.
- Frame rates. `SlowPaths` counts slow paths. How fast a page really scrolls is measured on a phone with the frame counter.

_FxTestToolkit_ and _FakeTouch_ use JavaFX internals through reflection. That works on the class path and is tied to the JavaFX version of the release. Tests share one JVM, one stage, and one theme, so a test that changes the theme, the platform, or a _FakeHost_ restores it.
