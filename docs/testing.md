# Testing an app

The screens of an app can be tested with JUnit on the desktop JVM, without a display. A test builds a page, finds what the user sees, taps, swipes, lets time pass, and checks the result.

The tools are in the package `us.hebi.mobilefx.testing`, which is part of `mobilefx-controls`, so they don't need an additional dependency. The tests of the library use the same tools. The package may change in any release.

Time does not come from a clock in these tests. It only moves when the test steps it. A spring, a fling, or the timeout of a snackbar therefore takes the same number of frames on every machine, and no test has to sleep.

## Setup

The tests need JUnit Jupiter in the test scope. The library declares it as an optional dependency, so the app has to add it:

```xml
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>6.1.3</version>
    <scope>test</scope>
</dependency>
```

Two system properties configure the tests:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-surefire-plugin</artifactId>
    <configuration>
        <systemPropertyVariables>
            <!-- each pulse moves the animations by 1/60 s, independent of the real time -->
            <com.sun.scenario.animation.fixed.pulse.length>true</com.sun.scenario.animation.fixed.pulse.length>
            <!-- the platform of the default motion, android if not set -->
            <mobilefx.style>ios</mobilefx.style>
        </systemPropertyVariables>
    </configuration>
</plugin>
```

_FxTestToolkit_ sets the first property itself if it is the one that starts JavaFX. However, JavaFX only reads the property once at startup. If another test starts JavaFX first, e.g., with `Platform.startup` or `Application.launch`, a later `@FxTest` fails with "JavaFX was started before FxTestToolkit". Setting the property in the pom covers both cases.

### Headless JavaFX

The tests run on the headless platform of JavaFX, which needs JavaFX 26 or later and no display.

On macOS the default renderer of JavaFX is Metal. It fails every frame of a headless window and asks for the next one, so a scene never comes to rest. _FxTestToolkit_ therefore selects the software renderer if `prism.order` is not set. If another test starts JavaFX first, set `prism.order` to `sw` in the surefire properties as well.

### JDKs that contain JavaFX

If the tests fail with an `InaccessibleObjectException` for the module `javafx.graphics`, the JDK contains JavaFX. Use one without it (see [Troubleshooting](troubleshooting.md#on-the-desktop)).

### Warning about native access

The warning "A restricted method in java.lang.System has been called" is harmless and can be turned off (see [Troubleshooting](troubleshooting.md#on-the-desktop)).

### Stored settings

_MobileSettings_ writes to the file `mobile-settings.properties` in the working directory, so a second test run starts with the values of the first one. Tests of such an app should call `MobileSettings.clear()` in a `@BeforeEach`. Do not set `mobile.app.name` for the tests, since `clear()` would then delete the settings of the app on the desktop.

## A first test

The test below taps a button and checks the text of a label:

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

- `FxTestToolkit.useTheme` starts JavaFX on the headless platform once per JVM. It also sets the platform and the color scheme of the theme, as the launch of an app does. Without this call, a scene has the default desktop look of JavaFX.
- `@FxTest` replaces `@Test`. It runs the method on the FX thread with stepped time.
- `FxTestToolkit.showScene` shows the scene at the size of a phone. All tests in a JVM share one stage. A page that shows sheets, dialogs, or menus needs a _MobileRoot_ above it, as in the app.
- `Find.byText` returns the only visible node with that text. It throws if there is none or more than one, and the message says what was found. This means that a lookup is also a check.
- `FakeTouch.tap` taps the center of the node like a finger. It throws if another node on top would get the tap.

### Starting the whole app

A test can also start an app that implements _MobileApplication_. The snippet below starts _HelloFx_ on a new _MobileRoot_:

```java
var root = new MobileRoot();
var scene = FxTestToolkit.showScene(() -> {
    var created = new Scene(root);
    new HelloFx().start(root);
    return created;
}, 393, 852);
FxTestToolkit.waitForIdle(scene);
```

`HelloFxTest` in `example-hellofx` is the complete test.

## Finding nodes

_Find_ looks up what a user sees. These are the nodes in a scene that have a size and are visible together with all of their parents.

| Call | Finds |
|---|---|
| `Find.byText(scene, "Delete")` | the label or text with that text |
| `Find.byText(scene, "Delete", Button.class)` | the button, not a label with the same text |
| `Find.byStyle(scene, ".action-sheet .destructive")` | the node that matches the CSS selector |
| `Find.byAccessibleText(scene, "Refresh")` | the node with that text for screen readers, such as an icon button |
| `Find.allByText`, `allByStyle`, `allByAccessibleText` | all matching nodes, in the order of the scene graph |
| `Find.isShowing(node)` | whether the node has a size and is visible together with all of its parents |

Each lookup takes a scene or a node to search in.

## Touching

_FakeTouch_ sends the mouse events that JavaFX creates from a touch. They enter JavaFX at the same point as the events of the system. The scene therefore selects the pressed node and sends the drags and the release to it, as it does for a real finger. The most common gestures are:

```java
FakeTouch.tap(button);
FakeTouch.doubleTap(photo);
FakeTouch.pinch(photo, 100, 300);                              // two fingers move from 100 to 300 px apart
FakeTouch.revealAndTap(lastRow);                               // scrolls to the row first
FakeTouch.swipe(list, 0, -200, Duration.seconds(1));           // slow: the list follows the finger
FakeTouch.swipe(list, 0, -200, Duration.millis(100));          // fast: the list keeps scrolling
FakeTouch.press(row); FakeTouch.moveTo(scene, x, y); FakeTouch.release(scene, x, y);
```

The duration of a swipe sets the speed, so a short swipe flings. `FakeTouch.sendTouch` sends touches with several fingers, for example for several keys at once.

`FakeTouch.type(field, "text")` types text like a hardware keyboard. For other keys, such as Enter, the test can fire a `KeyEvent` at the node.

## Letting time pass

Inside a `@FxTest`, no time passes until the test steps frames:

| Call | Does |
|---|---|
| `FxTestToolkit.waitForEvents()` | handles the queued events and the pulses they caused |
| `FxTestToolkit.advance(Duration.millis(300))` | steps frames of 1/60 s for that duration, which runs timers, animations, and pulses |
| `FxTestToolkit.waitForIdle(scene)` | steps until the scene is at rest, which means that no animation is running, no pulse is requested, and the layout is done |
| `FxTestToolkit.waitForIdle()` | steps until all running animations and CSS transitions are done |
| `FxTestToolkit.isIdle(scene)` | whether the scene is at rest now |

`waitForIdle` only steps the frames that it needs, so a timer that is not due yet stays pending. The test of a snackbar shows this:

```java
@FxTest
void snackbarGoesAfterItsTime() throws Exception {
    var root = new MobileRoot();
    var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 600);   // the theme was set in @BeforeAll

    var snackbar = new Snackbar("Saved");
    snackbar.setDuration(Duration.seconds(4));
    snackbar.show(root);

    FxTestToolkit.waitForIdle(scene);                      // the snackbar is showing
    assertTrue(snackbar.isShowing());

    FxTestToolkit.advance(Duration.seconds(4));            // the duration passes
    FxTestToolkit.waitForIdle(scene);                      // the snackbar is gone
    assertFalse(snackbar.isShowing());
}
```

If the scene is still busy after 10 s of stepped time, `waitForIdle` fails. The message says what keeps the scene busy and lists the running animations. This makes it a test for "nothing runs at rest" as well. It always fails on a page with an endless animation, because such a page never comes to rest.

## The theme of a test

`FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.DARK)` sets the platform and the color scheme for the whole JVM. It can be called from a `@BeforeAll`, or several times in a test that goes through all four combinations.

The next test class still sees the same theme, so each class should set the theme that it needs. A class can also clean up with `FxTestToolkit.resetTheme()`. This removes the scene from the shared stage, resets the settings of the theme to the defaults, and clears the stylesheet:

```java
@AfterAll
static void reset() {
    FxTestToolkit.resetTheme();
}
```

A single scene can also use the stylesheet of a platform without changing the theme of the JVM:

```java
scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
scene.getPreferences().setReducedMotion(true);
```

### The default motion

The default motion can't change within a JVM, because the controls read the property `mobilefx.style` only once. On the desktop, `MobileOs.getDefaultPlatform()` is Android unless the property is `ios`. The tests of an app therefore use the motion of Android by default. The tests in this repository set `ios` in the surefire configuration of the root pom.

Tests for the motion of the other platform need a separate JVM, for example in a second execution of the surefire plugin. The test for the stretch at the end of a list on Android runs this way with `-Dmobilefx.style=android`.

## The phone in a test

_FakeHost_ replaces the phone in a test. It sets the values that the system would report, and it records what the controls request from the system. `close()` removes all of the hooks:

```java
@FxTest
void pageKeepsClearOfTheNotch() throws Exception {
    try (var host = FakeHost.install()) {
        host.setSafeArea(new Insets(59, 0, 34, 0));        // the bars of an iPhone
        host.setFontScale(1.3);                            // the text size of the system
        host.setDark(true);

        var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new MyPage())), 393, 852);
        FxTestToolkit.waitForIdle(scene);
        ...
        List<Haptic> played = host.getHaptics();           // the haptics requested by the controls
    }
}
```

_FakeHost_ records haptics, the nodes that asked to show or hide the keyboard, orientation locks, keep-screen-on, the appearance for the system bars, and whether the status bar is hidden.

`setKeyboardOwner(node)` simulates that the software keyboard is open for a node. The first call has to come before the scene is created, because the text controls only check for a keyboard when their skin is created.

## Drawing cost

_SlowPaths_ finds the nodes that a phone can't draw on the fast path of the renderer. The rules are in [Performance](performance.md). The check runs on the JVM, but it counts the way the phones draw:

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

The failure lists each node and the rule, for example "clip | #avatar Region#clip (clips that are not plain rectangles)". `SlowPaths.find` returns the list instead. An app that accepts a few slow paths can compare this list with a file, as `SlowPathsTest` does in the sampler.

The check should run for both platforms and in the states that add styles, such as pressed, selected, and disabled.

## Pictures

_SnapshotWriter_ in `us.hebi.mobilefx.controls` writes nodes as PNG files. It does not use AWT, so the same code works on a phone. With `FxTestToolkit.freezeMotion()` every frame is an end state, so no animations run and progress indicators stand still:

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

The root of a scene is written as the window shows it, and the content of a scroll pane is written as the whole page. `SnapshotWriter.toZip` writes one zip file with a manifest instead.

`freezeMotion()` stops the progress indicators with the system property `-Dmobilefx.testing.stillProgress=true`. Code that takes snapshots without _FxTestToolkit_ can set the property directly.

The library does not compare pictures. The sampler writes its pages on every build for people to look at. A project that wants pixel comparisons has to add them.

### System bars

A snapshot of a scene has no system bars, but the screenshots in the app stores show them. `MobileRoot.showSystemBarsPreview()` returns a `SystemBarsPreview` that draws a status bar and a home indicator or navigation bar into the picture. Turn the bars on with `setStatusBarVisible(true)` and `setNavigationBarVisible(true)`. A test on the desktop passes a `MobileOs` to select the phone.

### Pictures and measurements of this repository

A few tests in this repository write pictures or take measurements. They only run on request:

- `-Dmobilefx.sheetCards=true`: `SheetCardsDumpTest` of `mobilefx-controls` draws the sheet cards of an iPhone into `target/sheet-cards`.
- `-Dmobilefx.controlPictures=true`: `SamplerControlPicturesTest` writes one picture per control for the controls README into `target/control-pictures`.
- `-Dmobilefx.fontScaleSnapshots=true`: `SamplerFontScaleTest` renders every sampler page at the font scales 1.0, 1.3, and 2.0 into `target/snapshots-font`, and `-Dmobilefx.fontScales` picks other scales.
- `-Dmobilefx.docPictures=true`: `SamplerSnapshotTest` also writes one picture for each tagged section of a component page into `target/doc-pictures`.
- `-Dmobilefx.benchmarks=true`: the chart benchmarks of the sampler in `ChartsDemoTest`, `SpectrogramTest`, and `SpectrogramUploadTest`. They log the cost per frame of the waveform and the spectrogram.

## What these tests do not cover

- The native image. Missing reflection or resource metadata, missing locales, and anything else that only exists after `native-image` only show up on a phone or in a desktop image (`mvn -Pdesktop package`).
- The system. This includes the keyboard of the phone with its predictions, the screen readers, permissions, the camera preview, and the system font. The system font of the desktop is a different one, so text widths can differ a little.
- The touch branches of JavaFX. On the desktop JVM, the default skins of JavaFX behave as they do for a mouse in a few places, for example when a scroll bar shows. Starting the test JVM with the same properties as on the phones covers those cases (`-Dcom.sun.javafx.touch=true -Dcom.sun.javafx.isEmbedded=true` and the others in `touch.argLine` of the root pom). `FxTestToolkit.isTouch()` tells a test which kind of run it is in.
- Frame rates. `SlowPaths` only counts slow paths. How fast a page really scrolls has to be measured on a phone with the frame counter.

_FxTestToolkit_ and _FakeTouch_ use internals of JavaFX through reflection. This works on the class path and depends on the JavaFX version of the release.

All tests in a JVM share one stage and one theme. A test that changes the theme or the platform has to restore it, and a _FakeHost_ has to be closed.
