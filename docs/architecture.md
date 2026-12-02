# Architecture

How MobileFX works, from the stylesheet that picks a skin down to the frame that reaches the screen, and the considerations behind each part. It is written for people who build on the library or change it. The use of a single control is on its family's page in the [controls reference](../mobilefx-controls/README.md#controls), and the build is in [Building](building.md).

## The parts

```mermaid
flowchart TB
    subgraph app["The app, plain Java and JavaFX"]
        views["views built from MobileFX and JavaFX controls"]
    end
    subgraph controls["mobilefx-controls, plain JavaFX, no native code"]
        theme["MobileTheme<br/>ios.css or android.css"]
        root["MobileRoot and Shell<br/>layers, pages, back"]
        skins["skins, motion, scrolling, text editing"]
    end
    subgraph host["mobilefx-host"]
        launch["launch, surface, frame pacing"]
        input["touch samples, keyboard, screen reader"]
        fixes["fixes of JavaFX for the phones"]
    end
    subgraph platform["mobilefx-platform, no JavaFX"]
        state["app state, directories, permissions, logging"]
        features["build features: link and package"]
    end
    views --> controls
    controls -. "asks through MobileTheme.Host" .-> host
    host --> platform
    host --> jfx["JavaFX 27: scene graph, CSS, Prism, glass"]
    controls --> jfx
    platform --> os["Android or iOS"]
    jfx --> os
```

Two rules keep the parts apart:

- `mobilefx-controls` never imports the host or the platform layer. Whatever it needs from the system (the dark appearance, the safe area, the keyboard, haptics, the touch samples) it asks through the small set of hooks in `MobileTheme.Host`, which the host fills at launch. On the desktop JVM and in tests nobody fills them and the controls use JavaFX's own values, so the whole library runs and is tested without a phone.
- `mobilefx-platform` and its services never import JavaFX. A library without a user interface can use them alone, and the caller decides how a result reaches its thread.

## Themes and skins

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="graphics/theme-skins-dark.svg">
  <img src="graphics/theme-skins-light.svg" width="800" alt="The app's scene flows through MobileTheme, which selects ios.css and Cupertino skins on an iPhone or android.css and Material skins on an Android phone">
</picture>

`MobileTheme.install()` runs once. It sets the user-agent stylesheet of the application to `theme/ios.css` or `theme/android.css` and from then on follows every window: it marks the scene's root with the pseudo-classes `:ios` or `:android`, `:dark` and the motion level, and sets the scene's color scheme.

Which platform a control looks like is decided by CSS alone. Both stylesheets style the same selectors and name a skin class with `-fx-skin`, a different one where the platforms differ (`CupertinoSliderSkin` and `MaterialSliderSkin`) and the same where one skin serves both with different parameters (`SwitchSkin`, `ScrollingListViewSkin`). A test checks that both themes name a skin for the same selectors. [Components](components.md#which-skin-a-stock-control-gets) has the table.

- **The platform** is the system on a phone. On the desktop it is Android unless `-Dmobilefx.style=ios` is set, and `MobileTheme.setPlatform` swaps the stylesheet while the app runs.
- **Light and dark** are color tokens (`-color-surface`, `-color-primary` and so on, named after Material 3's roles) that the stylesheets define twice, the dark values inside `@media (prefers-color-scheme: dark)`. JavaFX resolves them from the scene's color scheme. The style classes `dark-scheme` and `light-scheme` redefine them for one container, and an overlay shown from a node inside takes that node's scheme.
- **The accent** is a small generated stylesheet with the tokens that derive from one color. On Android it is a Material 3 tonal palette, computed with a port of Google's material-color-utilities. It goes in front of the app's own stylesheets, so those still win.
- **Text sizes** belong to `TextRole`, the text styles of both platforms. When the system's text size changes, the theme is rewritten with each role's size from a table per platform (Dynamic Type's sizes on iOS, the font scale's on Android) and installed again.

The stylesheets are generated from the SCSS in `mobilefx-styles`, which builds on AtlantaFX and replaces its palettes with the tokens. The generated `ios.css` and `android.css` are committed inside `mobilefx-controls`, because the builds that produce a phone image do not run Sass. A change to the SCSS is committed together with the regenerated CSS.

### How things are chosen

Nothing in an app's code asks which system it runs on. These are the places where that is decided instead:

| What | When | Decided by |
|---|---|---|
| Target system and CPU | image build | the Maven profile: `android`, `ios`, `ios-simulator` or `desktop` |
| JavaFX's native side | image build | StaticFX links the archives of the target: Monocle with OpenGL ES on Android, the iOS glass with OpenGL ES on iOS, the desktop's own pipelines on the desktop |
| Native code of a service | image build | each service is Java with a fallback for the JVM, and the image swaps in the C or Objective-C of its target |
| Skins, sizes and motion | launch, or `MobileTheme.setPlatform` | the system the app runs on. On the desktop Android unless `-Dmobilefx.style=ios` |
| Light or dark | while it runs | the system's appearance, or `MobileTheme.setAppearance` |
| Accent color | while it runs | the platform's stock color, or `MobileTheme.setAccent` |
| Text size | while it runs | Dynamic Type on iOS and the font scale on Android, for all text with a `TextRole` |
| Animations | while it runs | the system's reduced motion setting, or `MobileTheme.setAnimations` |
| Language | launch | the first of the phone's languages that the app declares, else English |

A control without a native twin on one platform takes the nearest native-feeling form there: a floating action button becomes the last button of the iOS top bar, a snackbar an iOS banner, and Android borrows the wheel picker.

## One scene, many layers

A phone gives a JavaFX app one surface. JavaFX's popups, menus, dialogs and tooltips are windows of their own, which have nowhere to go on that surface, pulse in an order that is not defined relative to the main scene and know nothing about the safe area, the keyboard or Android's back. So everything that shows above a page is a node inside the app's one scene.

`MobileRoot` is the root of that scene. It holds the app's content and above it one layer per kind of overlay:

```mermaid
flowchart BT
    content["content: the app, usually a Shell"]
    full["full-screen covers"]
    sheet["sheets"]
    dialog["dialogs"]
    popover["popovers and an app's own overlays"]
    snackbar["snackbars"]
    handles["text selection handles"]
    menu["menus, lists of combo boxes, calendars"]
    tooltip["tooltips"]
    magnifier["magnifier"]
    system["system overlay: fake status bar for screenshots"]
    content --> full --> sheet --> dialog --> popover --> snackbar --> handles --> menu --> tooltip --> magnifier --> system
```

Each layer is an unmanaged region, which makes it a layout root of its own: a sheet that moves does not lay out the page below it, and a page that changes does not lay out the sheet. An empty layer draws nothing and takes no touch. The fixed order also settles what is above what, so a menu opened from a sheet is always above the sheet.

The overlays keep the API of JavaFX's `PopupWindow` (`show`, `hide`, `isShowing`), and the stock controls that open a popup (`ComboBox`, `MenuButton`, `ChoiceBox`, `DatePicker`, `ContextMenu`, `Tooltip`) show on the root's layers when there is a root above them. Without one, as in a plain desktop app that only uses the stylesheet, they open JavaFX's own window.

`Shell` is the usual content: the tab bar or rail, a stack of pages per tab, the transitions between pages and the edge swipe back. A `Page` is built once and shown many times. Its `TopAppBar` collapses a large title by reading where the title is on the screen while the content scrolls.

**Back** runs from the top down: an open JavaFX popup or dialog closes first, then a text selection is given up, then the overlay that was shown last closes (a sheet first steps to its smaller detent), then full-screen content, then the page's own handler, then the stack pops, then the shell returns to its first tab. Only when nothing took it does the app go to the background. Android's system back and the desktop's Escape arrive at the same method.

## The phases of a frame

JavaFX draws in pulses: animations and `runLater` actions, then per scene the pre-layout listeners, the CSS pass, the layout pass and the post-layout listeners, then the changes go to the render thread. The controls keep each kind of work in one phase, so that a frame is consistent in itself and no phase runs twice.

```mermaid
flowchart LR
    events["events, animations,<br/>pre-layout hooks"] --> css["CSS pass"] --> layout["layout pass"] --> post["post-layout hooks"] --> render["render"]
    events -.- e1["add and remove nodes<br/>set state and pseudo-classes"]
    css -.- c1["skins are created<br/>and styled"]
    layout -.- l1["sizes are read<br/>managed children are placed"]
    post -.- p1["unmanaged nodes are placed<br/>canvases are drawn"]
```

- **Nodes and state change before the CSS pass.** A node added during layout has missed the CSS pass and would show unstyled for a frame.
- **Sizes are decided in `layoutChildren`**, each child placed once. A node moved twice in one pass asks for another layout, and the page then renders forever while it looks still.
- **Unmanaged nodes are placed where their place is known.** An overlay that fills its layer is placed in the layer's layout. Selection handles, the magnifier and the edit menu sit over nodes that other parents lay out, so they are placed in a post-layout hook, when those places are final. Moving an unmanaged node there causes no new layout and still shows in the same frame.
- **Hooks cost nothing at rest.** `MobileRoot` registers one pre-layout and one post-layout listener with its scene and keeps the controls' hooks in its own lists. A hook checks a flag and returns, and never asks for a pulse itself.
- **No forced CSS pass, with listed exceptions.** `applyCss()` restyles from the topmost unstyled ancestor and runs the pass out of order. The exceptions are few and each has a reason, the main one being that a page or an overlay is styled once as it joins the scene, so that its skins exist and its motion can start in the frame it appears in.

The full list of exceptions, with the phase and the cost of each, is in the [pulse notes of mobilefx-controls](../mobilefx-controls/docs/architecture.md). The split follows the one chart-fx uses for its charts.

## Motion

iOS motion runs on springs that are solved in every pulse (`Spring`, `SpringTransition`). A spring takes the finger's speed when a drag is released and can be redirected while it runs, which is why an interrupted transition on iOS never jumps. Android motion uses Material 3's motion tokens, as springs in the standard and expressive schemes and as the older easing curves on request. A skin reads which family applies from the CSS property `-mobile-motion`, so motion follows the stylesheet like everything else.

The constants were measured on the platforms' own transitions where a comment says "measured". The numbers and how they were taken are in the [measurements](../mobilefx-controls/docs/README.md) of `mobilefx-controls`.

The animation level (system, full, reduced, cross-fade, off) follows the system's reduced motion setting unless the app sets it, and reaches the skins as a pseudo-class of the root. All timers of the controls (delays, the caret's blink, long presses) read one clock, `ControlClock`, which tests step by hand.

**Nothing redraws at rest.** A running animation costs a pulse and a draw per frame, and on Android also a rebuild of the scroll pane's cached viewport, even when the animated node is scrolled off the screen. Animations stop when they have done their job, an idle ripple is not drawn, and a page that is still shows 0 frames per second in the frame counter.

## Touch and scrolling

JavaFX turns touches into mouse events, and on a phone those are not enough to move content the way the system does: the events carry no time, Android delivers whole pixels, and several samples that the system collected within one frame arrive as one event. A fling computed from them feels wrong.

So the host keeps the system's own samples of each finger, with their times and sub-pixel positions, and `mobilefx-controls` reads them through `MobileTheme.Host` when a drag ends. The release speed comes from a least-squares fit over the last samples, with the window each platform uses. On the desktop and in tests the same code falls back to the times of the handlers.

`Scrolling` is the one engine behind scroll panes, lists and menus: it follows the finger after the touch slop, coasts with the platform's fling (UIScrollView's decay on iOS, the spline of Android's scroller), and at the edge rubber-bands on iOS or stretches on Android. Nested scrollers hand a drag over to each other by claiming it. `Gestures` and `Drag` are the smaller pieces for taps, long presses, swipes and a finger to follow, public for an app's own controls.

## Text input

Text fields keep JavaFX's text model and behavior and get what a phone adds: `CaretTextFieldSkin` and `CaretTextAreaSkin` draw the caret in the tint and bring the selection handles, the magnifier and the edit menu, which live on the root's layers.

The software keyboard does not send keys. The host gives the system an editor for the focused node, with its text, selection and composed text (an `InputConnection` on Android, a `UITextInput` view on iOS), and applies every state the keyboard brings that editor to as JavaFX input method events, the way a desktop input method does. That is what makes predictions, corrections of earlier words, composed text and non-Latin keyboards work. `InputTraits` picks the keyboard, the return key and autofill hints per node, and a node with its own text model takes part through `EditableText`.

The keyboard's height arrives with the duration and curve of the system's animation. `MobileRoot` applies it once per frame before layout: sheets lift, pages pad or pan, and the focused field is revealed, in step with the keyboard.

## The hosts

The app's `main` is ordinary Java. On a phone it runs inside the native library that the build produced, and a small host on each system loads that library and gives JavaFX a surface.

```mermaid
sequenceDiagram
    participant OS as Android or iOS
    participant Host as Host (FxActivity or MobileFxHost)
    participant Image as Native image
    participant App as The app's main
    OS->>Host: start the activity or the scene
    Host->>Image: load the library, create the isolate,<br/>pass directories, locale and time zone
    Host->>Image: mobilefx_host_launch(main class), on its own thread
    Image->>Image: set up glass for the phone,<br/>watch keyboard and screen reader
    Image->>App: main(args)
    App->>Image: MobileFxLauncher.launch(app)
    Image->>Image: fill MobileTheme.Host, install the theme,<br/>create the scene with a MobileRoot
    Image->>App: start(root)
    Image->>Host: first frame presented
    Host->>OS: remove the launch cover
```

- **Android.** `FxActivity` owns a `SurfaceView` and hands its window to JavaFX's Monocle glass, which renders with Prism's OpenGL ES pipeline over EGL. The activity draws edge to edge and reports the insets, forwards touches, and covers the window with the theme's background until JavaFX has presented its first frame, so a launch does not pass through black. Pulses follow the system's `Choreographer`.
- **iOS.** The Swift package `MobileFxHost` provides the app and scene delegates and starts the launch thread. JavaFX's iOS glass creates the view, and Prism renders with OpenGL ES. The host then presents each frame through a `CAMetalLayer` instead of the OpenGL layer, which under load held a 120 Hz screen at about 80 frames per second. Glass's display link pauses while nothing is drawn.
- **Desktop.** The same `MobileApplication` opens a window of a phone's size with the theme. Escape is back, and `-Dmobilefx.safeArea` pads the content like a phone's bars.

`MobileFx` has what an app binds to on the FX thread: the app's state, dark, orientation, the safe area, the keyboard and the back handler. Everything else the controls need from the system goes through `MobileTheme.Host`, which the launcher fills on a phone.

The host reaches into JavaFX in a few places that are not public API: it interposes the buffer swap on Android to see the first frame and to count frames, and replaces the present of glass's view on iOS. These depend on the JavaFX version the release is built with, see the table of versions in [Your own project](your-own-project.md).

## Fixes of JavaFX

JavaFX's mobile ports have bugs and slow paths that a desktop never shows. Where a fix belongs into JavaFX itself, it is carried until then as a GraalVM substitution: a replacement of one JavaFX method that applies only inside a native image. The fixes of JavaFX's own code are in `jfx-static-feature`, the package `us.hebi.graalvm.jfx.bugfixes`, each with the bug, the line of the JavaFX source it replaces and when it can go. The host keeps the part that calls into Android, its fonts, its shaper and the drawing of their color glyphs, in `us.hebi.mobilefx.host.internal.bugfixes`. They fall into three groups:

- **Text:** emoji and characters the app's font lacks on Android, complex scripts and emoji sequences on both, weights and kerning of the system font on iOS.
- **Drawing cost:** nodes far outside the clip are skipped, a cached scroll viewport no longer draws the whole page, fills with unequal corner radii and shaped regions under a scale stay on the fast path, fully transparent fills are skipped.
- **Image size:** the image loader no longer pulls AWT into the image.

A consequence worth knowing: these fixes exist in the native images only. The desktop JVM still has the bugs, so a test on the JVM counts drawing cost the way the phones draw, not the way the JVM does. Each substitution is tied to the JavaFX version it was written against and is checked again when JavaFX is upgraded.

## Performance

A phone redraws a scrolling page every frame at up to 120 Hz, on a GPU pipeline whose fast path covers rectangles with one corner radius, cached glyphs and images. What leaves that path (paths rasterized on the CPU, offscreen passes, masks) costs time on every frame. The design answers this in four ways:

1. **The themes stay on the fast path.** [Performance](performance.md) lists what to avoid and what to use instead, and applies to an app's own CSS as well.
2. **A test keeps it that way.** `SlowPaths` walks a scene with the phones' rules and names every node and rule that would draw slowly. The sampler's build runs it over every page in every state.
3. **Caches where things rest.** A card with a shadow, a chip or a carousel item caches itself while it is still and drops the cache while it changes. On Android the scroll pane's viewport stays cached, on iOS it is drawn directly, each measured as the faster way on that system.
4. **Nothing runs at rest**, as described under Motion, and code that runs every frame avoids allocation, since a collection of the serial garbage collector stops the UI thread for a frame or two.

## Accessibility

A screen reader cannot see a scene that draws itself, so the host describes it. While VoiceOver or TalkBack is on, it walks the scene after layout, reads each control's standard JavaFX accessibility attributes (role, text, value, state) and sends a flat list of elements to the system, which the reader presents and acts on. A control is one element, and a modal layer hides the page below it. The walk only runs while a reader is on. Where the result differs from a native app is listed in [Limitations](limitations.md#screen-reader-deviations-from-native).

## Languages

The controls bring their own words (Cancel, Done, Search, the spoken labels) in 31 languages. At launch the default locale becomes the first of the phone's languages that the app declares, else English, while dates and numbers keep the phone's regional format. A native image contains only the locales the build names.

## Debugging and testing

Most problems are found on the desktop, where the app is a normal Java program.

| Tool | Where | What it is for |
|---|---|---|
| JVM preview | any app, desktop | the app in a phone-sized window, with the IDE's debugger. `-Dmobilefx.style=ios` or `android` picks the theme, `-Dmobilefx.safeArea=iphone`, `android-tall` or `top,right,bottom,left` adds a phone's insets, `-Dmobilefx.keyboard=true` draws the theme's software keyboard for a tap on a field, `-Dmobilefx.keyboard.locale=de-CH` gives its keys a language and `de,en` several that its globe key cycles, `-Dmobilefx.kiosk=true` makes the window full screen for good and hides the cursor, for a touch panel as [Kiosk mode](kiosk.md) describes, with the keyboard on unless `mobilefx.keyboard` is false, Escape is back |
| `MobileTheme` setters | any app | switch platform, appearance, accent, animations and Android's motion scheme while the app runs |
| `us.hebi.mobilefx.testing` | any app's tests | `@FxTest` runs a test on the FX thread on stepped time, `FxTester` steps frames, `Find` looks nodes up, `Touch` taps and drags, `FakeHost` stands in for the phone |
| `SlowPaths` | any app's tests | `assertNone(root)` fails when a scene would draw slowly on a phone, `find` lists the nodes and rules |
| `SnapshotWriter` | any app's tests | writes nodes as PNG files without AWT, into a directory or a zip. `-Dmobilefx.snapshotWriter.timing=true` prints each write's times |
| Frame counter | any app, phones | presented frames and pulses per second in a native label, with `-Dmobilefx.frameCounter=true` or `MobileFx.frameCounterProperty()`. A still page shows 0 |
| Render counters | any app, phones | `RenderCounters` reports Prism's slow paths per node, in an image built with `-Dstaticfx.renderCallback=us.hebi.mobilefx.host.diagnostics.RenderCounters`. Experimental |
| Screen reader tree | any app | `-Dmobilefx.screenReader=true` keeps the tree going without a reader, to check the elements |
| Logging | any app, phones | `System.Logger` goes to logcat and to the system log of iOS. On Android `System.out` and `System.err` go to logcat as well, under the tags `stdout` and `stderr` |
| Snapshots of every page | sampler | its tests render each page in both themes, light and dark, and at three text sizes |
| Export on the device | sampler | writes every page as it is drawn on the phone into a zip |
| Live CSS | sampler | reloads a stylesheet pushed to the phone without a rebuild |
| Slow path outlines | sampler | outlines on the phone what `SlowPaths` would report |

The last four live in the sampler today and are not library API. Tests in `mobilefx-controls` assert behavior and structure on stepped time and avoid the wall clock. A second run with JavaFX's touch properties (`-Ptouch`) covers the branches that JavaFX's own skins take on a touch screen. The native code of the hosts is not covered by JVM tests and is checked on the phones.

## What to keep in mind when changing things

- JavaFX is pinned. The fixes above and the host's hooks into glass are written against one JavaFX version, and an upgrade means going through them.
- The controls must keep working without a host: every call into `MobileTheme.Host` has a fallback for the desktop.
- A new control gets a skin per platform only where the platforms differ. Check its styles against [Performance](performance.md) and add it to the sampler, whose tests then cover its drawing cost and its look at larger text.
- A new platform call belongs in `mobilefx-platform`, without JavaFX, with a Java fallback for the JVM.
