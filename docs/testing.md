# Testing an app

An app's screens can be tested on the desktop JVM, headless, with JUnit: build a page, find what the user sees, tap, swipe, let time pass and check the result. The tools are in the package `us.hebi.mobilefx.testing`, which is part of `mobilefx-controls`, so there is nothing more to depend on. They are the ones the library's own tests use. The package may change in any release.

Time in these tests is stepped by the test and not read from a clock. A spring, a fling or a snackbar's timeout takes the same number of frames on every machine, and no test sleeps.

## Setup

JUnit Jupiter in the test scope (the library names it as an optional dependency, so the app brings its own):

```xml
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>6.1.3</version>
    <scope>test</scope>
</dependency>
```

And two system properties for the tests:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-surefire-plugin</artifactId>
    <configuration>
        <systemPropertyVariables>
            <!-- animations in steps of 1/60 s per pulse, which a @FxTest steps without the wall clock -->
            <com.sun.scenario.animation.fixed.pulse.length>true</com.sun.scenario.animation.fixed.pulse.length>
            <!-- the platform whose motion the controls default to, android when left out -->
            <mobilefx.controls.platform>ios</mobilefx.controls.platform>
        </systemPropertyVariables>
    </configuration>
</plugin>
```

`FxTester` sets the first one itself when it is the one that starts JavaFX. JavaFX reads it once at startup, so when another test starts the toolkit first (a bare `Platform.startup`, `Application.launch`), a later `@FxTest` fails with "steps the animations only with -Dcom.sun.scenario.animation.fixed.pulse.length=true". Setting it here covers both cases. JavaFX's headless platform, which the tests run on, needs JavaFX 26 or later and no display.

## A first test

```java
class CounterTest {

    @BeforeAll
    static void theme() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @FxTest
    void tapCounts() throws Exception {
        var count = new Label("No taps yet");
        var tap = new Button("Tap");
        tap.setOnAction(event -> count.setText("One tap"));

        var scene = FxTester.showScene(() -> new Scene(new MobileRoot(new VBox(count, tap))), 393, 852);
        Touch.tap(Find.byText(scene, "Tap", Button.class));

        Find.byText(scene, "One tap");
    }

}
```

- `FxTester.useTheme` starts JavaFX once per JVM on its headless platform and puts the theme on a platform and scheme, as the app's launch does. Without it a scene has JavaFX's own desktop look.
- `@FxTest` in place of `@Test` runs the method on the FX thread on stepped time.
- `FxTester.showScene` shows the scene on the one stage of the JVM at a phone's size. A page that shows sheets, dialogs or menus needs a `MobileRoot` above it, as in the app.
- `Find.byText` returns the one visible node with that text and throws when there is none or several, with what it found, so a lookup is also a check.
- `Touch.tap` taps the node's center the way a finger would, and throws when another node on top would get the tap.

## Finding nodes

`Find` looks up what a user sees: nodes in a scene that are visible with all their parents and have a size.

| Call | Finds |
|---|---|
| `Find.byText(scene, "Delete")` | the label or text with that text |
| `Find.byText(scene, "Delete", Button.class)` | the button, not a label with the same text |
| `Find.byStyle(scene, ".action-sheet .destructive")` | by a CSS selector |
| `Find.byAccessibleText(scene, "Refresh")` | by the text a screen reader says, e.g. an icon button |
| `Find.allByText`, `allByStyle`, `allByAccessibleText` | all of them, in the scene graph's order |
| `Find.isShowing(node)` | whether a user could see the node |

Each takes a scene or a node to look under.

## Touching

`Touch` sends the mouse events that JavaFX makes of a touch, at the place where the system hands them over, so the scene picks the node and keeps the press's target as for a real finger.

```java
Touch.tap(button);
Touch.doubleTap(photo);
Touch.pinch(photo, 100, 300);                              // two fingers spread from 100 to 300 px
Touch.revealAndTap(lastRow);                               // scrolls it into view first
Touch.swipe(list, 0, -200, Duration.seconds(1));           // a slow drag: the list follows the finger
Touch.swipe(list, 0, -200, Duration.millis(100));          // a fast one: the list flings on
Touch.press(row); Touch.drag(scene, x, y); Touch.release(scene, x, y);
```

The duration of a swipe sets its speed, so a short one flings. Apart from the pinch there is one finger, and there is no keyboard: type by changing the field (`field.appendText("x")`) or by firing a `KeyEvent` at the node.

## Letting time pass

Inside a `@FxTest` nothing moves until the test steps frames.

| Call | Does |
|---|---|
| `FxTester.waitForEvents()` | handles the queued events and the pulses they caused |
| `FxTester.advance(Duration.millis(300))` | steps that many frames of 1/60 s: timers, animations, pulses |
| `FxTester.settle(scene)` | steps until the scene is at rest: no animation runs, no pulse is asked for, the layout is done |
| `FxTester.finishTransitions()` | steps past every running motion and CSS transition |
| `FxTester.isAtRest(scene)` | whether it is at rest now |

`settle` only moves time by the frames it needs, so a timer that is not due stays pending. A snackbar shows that:

```java
@FxTest
void snackbarGoesAfterItsTime() throws Exception {
    var root = new MobileRoot();
    var scene = FxTester.showScene(() -> new Scene(root), 393, 600);   // the theme is on from the class's @BeforeAll

    var snackbar = new Snackbar("Saved");
    snackbar.setDuration(Duration.seconds(4));
    snackbar.show(root);

    FxTester.settle(scene);                      // it has slid in
    assertTrue(snackbar.isShowing());

    FxTester.advance(Duration.seconds(4));       // its time passes
    FxTester.settle(scene);                      // it has left
    assertFalse(snackbar.isShowing());
}
```

`settle` fails after 10 s of stepped time with what keeps the scene busy, naming the animations that still run, which makes it a test for "nothing runs at rest" as well: a page with an animation that never stops does not settle.

## The theme of a test

`FxTester.useTheme(MobileOs.ANDROID, ColorScheme.DARK)` puts the whole JVM on a platform and scheme and pins it there, from a `@BeforeAll` or in the middle of a test that walks all four. The theme is global, so the next test class sees what the last one left, and each sets what it needs. A class that wants to leave no trace puts things back with `FxTester.resetTheme()`, which takes its scene off the shared stage first and then returns the theme's settings to their defaults and the stylesheet to none:

```java
@AfterAll
static void reset() {
    FxTester.resetTheme();
}
```

A single scene can also take a platform's stylesheet without touching the JVM's theme:

```java
scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
scene.getPreferences().setReducedMotion(true);
```

One thing does not switch within a JVM: which platform's motion the controls default to is read once, from the property `mobilefx.controls.platform`. `MobileOs.family()` is Android on the desktop unless the property says `ios`, so an app's tests run on Android's motion by default, while this repository's own tests set `ios` in the root pom's surefire configuration. A test of Android's own motion, such as the stretch at the end of a list, runs in a test JVM started with `-Dmobilefx.controls.platform=android`, e.g. a second execution of the surefire plugin.

## The phone in a test

`FakeHost` stands in for the phone: it fakes what the system would report and records what the controls ask of it. It takes every hook back on `close()`.

```java
@FxTest
void pageKeepsClearOfTheNotch() throws Exception {
    try (var host = FakeHost.install()) {
        host.setSafeArea(new Insets(59, 0, 34, 0));        // an iPhone's bars
        host.setFontScale(1.3);                            // the system's text size
        host.setDark(true);

        var scene = FxTester.showScene(() -> new Scene(new MobileRoot(new MyPage())), 393, 852);
        FxTester.settle(scene);
        ...
        List<Haptic> played = host.getHaptics();           // what the controls asked the phone to play
    }
}
```

It records haptics, the nodes the keyboard was asked up and down for, orientation locks, keep-screen-on and the appearance handed to the system. `setKeyboardOwner(node)` says the software keyboard is up for a node, and goes before the scene is made.

## Drawing cost

`SlowPaths` finds what would leave the renderer's fast path on a phone, by the rules of [Performance](performance.md). It counts on the JVM the way the phones draw.

```java
@BeforeAll
static void theme() throws Exception {
    FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
}

@Test
void pageDrawsOnTheFastPath() throws Exception {
    var scene = FxTester.showScene(() -> new Scene(new MobileRoot(new MyPage())), 393, 852);
    FxTester.waitForEvents();
    FxTester.runAndWait(() -> SlowPaths.assertNone(scene.getRoot()));
}
```

The failure names each node and its rule, e.g. "clip | #avatar Region#clip (clips that are not plain rectangles)". `SlowPaths.find` returns the list instead, for an app that accepts a few and compares against a file of them, as the sampler's `SlowPathsTest` does. Run it for both platforms and in the states that add styles: pressed, selected, disabled.

## Pictures

`SnapshotWriter` writes nodes as PNG files, without AWT, so the same code works on a phone. With `FxTester.freezeMotion()` every frame is an end state: no animations, and progress indicators stand still. For the progress indicators it sets `-Dmobilefx.controls.stillProgress=true`, a test hook that a snapshot outside `FxTester` may set as well.

```java
@FxTest
void snapshots() throws Exception {
    try (var frozen = FxTester.freezeMotion();
         var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
        snapshots.setScale(1);
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxTester.useTheme(platform, ColorScheme.LIGHT);
            var scene = FxTester.showScene(() -> new Scene(new MobileRoot(new MyPage())), 393, 852);
            FxTester.waitForEvents();
            snapshots.setDirectory(platform.name().toLowerCase(Locale.ROOT) + "-light");
            snapshots.write("my-page", scene.getRoot());
        }
    }
}
```

A scene's root is written as the window shows it, a scroll pane's content as the whole page. `SnapshotWriter.toZip` writes one zip with a manifest instead. `SystemBarsPreview` (in `us.hebi.mobilefx.controls`), shown with `MobileRoot.showSystemBarsPreview()`, or with a `MobileOs` for another system's bars such as a test's iPhone on the desktop, draws a status bar and a home indicator or navigation bar into the picture for store screenshots, which a snapshot of a scene otherwise lacks.

The library does not compare pictures. The sampler writes its pages on every build for people to look at, and a project that wants pixel comparisons adds its own.

A few of the repository's own tests write pictures or measure and run only on request:

- `-Dmobilefx.sheetCards=true`: `SheetCardsDumpTest` of `mobilefx-controls` draws an iPhone's sheet cards into `target/sheet-cards`.
- `-Dmobilefx.controlPictures=true`: `SamplerControlPicturesTest` writes one picture per control for the controls README into `target/control-pictures`.
- `-Dmobilefx.fontScaleSnapshots=true`: `SamplerFontScaleTest` renders every sampler page at the font scales 1.0, 1.3 and 2.0 into `target/snapshots-font`, and `-Dmobilefx.fontScales` picks other scales.
- `-Dmobilefx.benchmarks=true`: the sampler's chart benchmarks in `ChartsDemoTest`, `SpectrogramTest` and `SpectrogramUploadTest`, which log the cost per frame of the waveform and the spectrogram.

## What these tests do not cover

- The image. Missing reflection or resource metadata, locales that were not included and anything else that only exists after `native-image` shows on a phone or in a desktop image (`mvn -Pdesktop package`).
- The system's side: the real software keyboard with its predictions, the screen readers, permissions, the camera preview, fonts. A font on the desktop is not the phone's, so text widths differ a little.
- JavaFX's touch branches. On the desktop JVM JavaFX's own skins behave as for a mouse in a few places, for example when a scroll bar shows. Starting the test JVM with the properties the phones set (`-Dcom.sun.javafx.touch=true -Dcom.sun.javafx.isEmbedded=true` and the others of the root pom's `touch.argLine`) covers those, and `FxTester.isTouch()` tells a test which run it is in.
- Frame rates. `SlowPaths` counts slow paths. How fast a page really scrolls is measured on a phone with the frame counter.

Two more things to know. `FxTester` and `Touch` reach into JavaFX's internals by reflection, which works on the class path and is tied to the JavaFX version of the release. And tests share one JVM, one stage and one theme: a test that changes the theme, the platform or a `FakeHost` puts it back.
