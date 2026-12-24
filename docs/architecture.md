# Architecture

This page explains how MobileFX works, from the stylesheet that picks a skin down to the frame that reaches the screen, and the considerations behind each part. It is written for people who build on the library or change it. How to use a single control is described on the page of its family in the [controls reference](../mobilefx-controls/README.md#controls), and the build is described in [Building](building.md).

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
    controls -. "asks through SystemServices" .-> host
    host --> platform
    host --> jfx["JavaFX 27: scene graph, CSS, Prism, glass"]
    controls --> jfx
    platform --> os["Android or iOS"]
    jfx --> os
```

Two rules keep the parts apart:

- `mobilefx-controls` never imports the host or the platform layer. It gets what it needs from the system (the dark appearance, the safe area, the keyboard, haptics, and the touch samples) through a small set of hooks in `SystemServices`. The host sets them at launch. On the desktop JVM and in tests the hooks are not set, and the controls use JavaFX's own values instead. That is why the whole library runs and is tested without a phone.
- `mobilefx-platform` and its services never import JavaFX. A library without a user interface can use them on their own, and the caller decides how a result reaches its thread.

## Themes and skins

<a href="graphics/theme-skins-light.svg">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="graphics/theme-skins-dark.svg">
    <img src="graphics/theme-skins-light.svg" width="800" alt="The app's scene flows through MobileTheme, which selects ios.css and Cupertino skins on an iPhone or android.css and Material skins on an Android phone">
  </picture>
</a>

`MobileTheme.install()` runs once. It sets the application's user-agent stylesheet to `theme/ios.css` or `theme/android.css` and from then on tracks every window. For each scene it marks the root with the pseudo-classes `:ios` or `:android`, `:dark`, and the motion level, and it sets the scene's color scheme.

Which platform a control looks like is decided by CSS alone. Both stylesheets style the same selectors and name a skin class with `-fx-skin`. Where the platforms differ they name different skins (`CupertinoSliderSkin` and `MaterialSliderSkin`), and where one skin serves both with different parameters they name the same one (`SwitchSkin`, `ScrollingListViewSkin`). A test checks that both themes name a skin for the same selectors. [Components](components.md#which-skin-a-stock-control-gets) has the table.

- **The platform** is the system on a phone. On the desktop it is Android unless `-Dmobilefx.style=ios` is set, and `MobileTheme.setPlatform` swaps the stylesheet while the app runs.
- **Light and dark** are color tokens (`-color-surface`, `-color-primary`, and so on, named after Material 3's roles). The stylesheets define them twice, with the dark values inside `@media (prefers-color-scheme: dark)`, and JavaFX resolves them from the scene's color scheme. The style classes `dark-scheme` and `light-scheme` redefine them for one container, and an overlay shown from a node inside such a container takes that node's scheme.
- **The accent** is a small generated stylesheet with the tokens derived from one color. On Android it is a Material 3 tonal palette, computed with a port of Google's material-color-utilities. The accent stylesheet goes in front of the app's own stylesheets, so those still win.
- **Text sizes** come from _TextRole_, which has a role for each text style of both platforms. Each platform has a table of sizes per role, from Dynamic Type on iOS and from the font scale on Android. When the system's text size changes, the theme is regenerated with the new sizes and installed again.

The stylesheets are generated from the SCSS in `mobilefx-styles`. It builds on AtlantaFX and replaces its palettes with the tokens. The generated `ios.css` and `android.css` are committed inside `mobilefx-controls`, because the builds of a phone image do not run Sass. A change to the SCSS is committed together with the regenerated CSS.

### How things are chosen

An app's code never checks which system it runs on. These are the places where that is decided:

| What | When | Decided by |
|---|---|---|
| Target system and CPU | image build | the Maven profile: `android`, `ios`, `ios-simulator` or `desktop` |
| JavaFX's native side | image build | StaticFX links the archives of the target: Monocle with OpenGL ES on Android, the iOS glass with OpenGL ES on iOS, and the desktop's own pipelines on the desktop |
| Native code of a service | image build | each service is Java with a fallback for the JVM, and the image swaps in the C or Objective-C code for its target |
| Skins, sizes and motion | launch, or `MobileTheme.setPlatform` | the system the app runs on. On the desktop it is Android unless `-Dmobilefx.style=ios` is set |
| Light or dark | while it runs | the system's appearance, or `MobileTheme.setAppearance` |
| Accent color | while it runs | the platform's stock color, or `MobileTheme.setAccent` |
| Text size | while it runs | Dynamic Type on iOS and the font scale on Android, for all text with a `TextRole` |
| Animations | while it runs | the system's reduced motion setting, or `MobileTheme.setAnimations` |
| Language | launch | the first of the phone's languages declared by the app, otherwise English |

When a control has no native counterpart on one platform, it takes the closest native form of that platform. For example, a floating action button becomes the last button of the iOS top bar, a snackbar becomes an iOS banner, and Android uses the iOS wheel picker.

## One scene, many layers

A phone gives a JavaFX app a single surface. JavaFX's popups, menus, dialogs, and tooltips are windows of their own, and those windows have nowhere to go on that surface. Their pulses also run in an order that is not defined relative to the main scene, and they know nothing about the safe area, the keyboard, or Android's back action. So everything that shows above a page is a node inside the app's one scene.

_MobileRoot_ is the root of that scene. It holds the app's content, and above it one layer per kind of overlay:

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

Each layer is an unmanaged region, which makes it a layout root of its own. As a result, a moving sheet does not lay out the page below it, and a changing page does not lay out the sheet. An empty layer draws nothing and takes no touches. The fixed order also decides what shows on top, so a menu opened from a sheet is always above the sheet.

The overlays keep the API of JavaFX's _PopupWindow_ (`show`, `hide`, `isShowing`). The stock controls that open a popup (_ComboBox_, _MenuButton_, _ChoiceBox_, _DatePicker_, _ContextMenu_, and _Tooltip_) show it on the root's layers when there is a root above them. Without one, as in a plain desktop app that only uses the stylesheet, they open JavaFX's own window.

_Shell_ is the usual content. It holds the tab bar or rail, a stack of pages per tab, the transitions between pages, and the edge swipe back. A _Page_ is built once and can be shown many times. Its _TopAppBar_ collapses a large title by reading where the title is on the screen while the content scrolls.

**Back** runs from the top down. First an open JavaFX popup or dialog closes, then a text selection is cleared, and then the overlay shown last closes (a sheet first steps down to its smaller detent). After that come full-screen content, the page's own handler, popping the stack, and finally the shell returning to its first tab. Only when none of these handled the back action does the app go to the background. Android's system back and the desktop's Escape key both arrive at the same method.

## The phases of a frame

JavaFX draws in pulses. A pulse first runs animations and `runLater` actions, then for each scene the pre-layout listeners, the CSS pass, the layout pass, and the post-layout listeners, and finally hands the changes to the render thread. The controls keep each kind of work in one phase, so that each frame is consistent in itself and no phase runs twice.

```mermaid
flowchart LR
    events["events, animations,<br/>pre-layout hooks"] --> css["CSS pass"] --> layout["layout pass"] --> post["post-layout hooks"] --> render["render"]
    events -.- e1["add and remove nodes<br/>set state and pseudo-classes"]
    css -.- c1["skins are created<br/>and styled"]
    layout -.- l1["sizes are read<br/>managed children are placed"]
    post -.- p1["unmanaged nodes are placed<br/>canvases are drawn"]
```

- **Nodes and state change before the CSS pass.** A node added during layout has missed the CSS pass and would show unstyled for a frame.
- **Sizes are decided in `layoutChildren`**, where each child is placed once. A node moved twice in one pass requests another layout, and the page then keeps rendering forever even though it looks still.
- **Unmanaged nodes are placed where their position is known.** An overlay that fills its layer is placed in the layer's layout. Selection handles, the magnifier, and the edit menu sit over nodes laid out by other parents, so they are placed in a post-layout hook, when those positions are final. Moving an unmanaged node in a post-layout hook causes no new layout and still shows in the same frame.
- **Hooks cost nothing at rest.** _MobileRoot_ registers one pre-layout and one post-layout listener with its scene and keeps the controls' hooks in its own lists. A hook checks a flag and returns, and it never requests a pulse by itself.
- **No forced CSS pass, with listed exceptions.** `applyCss()` restyles from the topmost unstyled ancestor and runs the pass out of order. The exceptions are few, and each has a reason. The main one is that a page or an overlay is styled once as it joins the scene, so that its skins exist and its motion can start in the frame it appears in.

The full list of exceptions, with the phase and the cost of each, is in the [pulse notes of mobilefx-controls](../mobilefx-controls/docs/architecture.md). The split follows the one used by chart-fx for its charts.

## Motion

iOS motion runs on springs solved in every pulse (`Spring`, `SpringTransition`). A spring starts with the finger's speed when a drag ends and can change its target while it runs, so an interrupted transition on iOS never jumps. Android motion uses Material 3's motion tokens. These are springs in the standard and expressive schemes, and the older easing curves on request. A skin reads which family applies from the CSS property `-mobile-motion`, so motion follows the stylesheet like everything else.

Where a comment says "measured", the constants were measured on the platforms' own transitions. The numbers and how they were taken are in the [measurements](../mobilefx-controls/docs/README.md) of `mobilefx-controls`.

The animation level (system, full, reduced, cross-fade, or off) follows the system's reduced motion setting unless the app sets it, and it reaches the skins as a pseudo-class of the root. All timers of the controls (delays, the caret's blink, and long presses) read one clock, `ControlClock`. Tests step it by hand.

**Nothing redraws at rest.** A running animation costs a pulse and a draw per frame, and on Android it also rebuilds the cached viewport of the scroll pane, even when the animated node is scrolled off the screen. So animations stop when they have done their job, an idle ripple is not drawn, and a page that is still shows 0 frames per second in the frame counter.

## Touch and scrolling

JavaFX turns touches into mouse events, and on a phone those are not enough to move content the way the system does. The events carry no time, Android delivers whole pixels, and several samples collected by the system within one frame arrive as one event. A fling computed from them feels wrong.

So the host keeps the system's own samples of each finger with their times and sub-pixel positions, and `mobilefx-controls` reads them through `SystemServices` when a drag ends. The release speed comes from a least-squares fit over the last samples, using each platform's own time window. On the desktop and in tests the same code falls back to the times at which the handlers ran.

_Scrolling_ is the one engine behind scroll panes, lists, and menus. It follows the finger once the finger moves past the touch slop, and it coasts with the platform's fling. On iOS the fling is the decay of UIScrollView. On Android it is the spline of the Android scroller. At the edge it rubber-bands on iOS and stretches on Android. Nested scrollers hand a drag over to each other by claiming it. _Gestures_ and _Drag_ are the smaller pieces for taps, long presses, swipes, and following a finger, and they are public for an app's own controls.

## Text input

Text fields keep JavaFX's text model and behavior and add what a phone needs. `CaretTextFieldSkin` and `CaretTextAreaSkin` draw the caret in the tint color and bring the selection handles, the magnifier, and the edit menu. These live on the root's layers.

The software keyboard does not send keys. The host gives the system an editor for the focused node, and the keyboard's changes to that editor reach JavaFX as input method events, as [The JavaFX host](host.md) describes. _InputTraits_ picks the keyboard, the return key, and the autofill hints per node, and a node with its own text model takes part through _EditableText_.

The keyboard's height arrives together with the duration and curve of the system's animation. _MobileRoot_ applies the height once per frame before layout, so sheets lift, pages pad or pan, and the focused field is revealed in step with the keyboard.

## The hosts

The app's `main` is ordinary Java. On a phone it runs inside the native library produced by the build, and a small host on each system loads that library and gives JavaFX a surface.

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
    Image->>Image: fill SystemServices, install the theme,<br/>create the scene with a MobileRoot
    Image->>App: start(root)
    Image->>Host: first frame presented
    Host->>OS: remove the launch cover
```

- **Android.** `FxActivity` owns a `SurfaceView` and hands its window to JavaFX's Monocle glass, which renders with Prism's OpenGL ES pipeline over EGL. The activity draws edge to edge, reports the insets, and forwards touches. It also covers the window with the theme's background until JavaFX has presented its first frame, so a launch does not pass through black. Pulses follow the system's `Choreographer`.
- **iOS.** The Swift package `MobileFxHost` provides the app and scene delegates. It starts the library as the app launches, and it starts the launch thread once the scene comes to the foreground. JavaFX's iOS glass creates the view, and Prism renders with OpenGL ES. The host then presents each frame through a `CAMetalLayer` instead of the OpenGL layer, because under load the OpenGL layer held a 120 Hz screen at about 80 frames per second. Glass's display link pauses while nothing is drawn.
- **Desktop.** The same _MobileApplication_ opens a phone-sized window with the theme. Escape acts as back, and `-Dmobilefx.safeArea` pads the content like a phone's bars.

_MobileFx_ has what an app binds to on the FX thread: the app's state, dark mode, the orientation, the safe area, the keyboard, and the back handler. Everything else the controls need from the system goes through `SystemServices`. The launcher fills it on a phone.

The host reaches into JavaFX in a few places that are not public API. On Android it interposes the buffer swap to see the first frame, to count frames, and to ask for one more redraw when a frame went out at a size other than the window's (Android's EGL resizes a surface's buffers only after the next swap), and on iOS it replaces the present of glass's view. These hooks depend on the JavaFX version the release is built with, see the versions in [Your own project](your-own-project.md).

## Fixes of JavaFX

JavaFX's mobile ports have bugs and slow paths that never show on a desktop. Fixes that belong in JavaFX itself are carried as GraalVM substitutions until JavaFX has them. A substitution replaces one JavaFX method and applies only inside a native image. The fixes of JavaFX's own code are in `jfx-static-feature`, in the package `us.hebi.graalvm.jfx.bugfixes`. Each one mentions the bug, the line of the JavaFX source it replaces, and when it can be removed. The host keeps the part that calls into Android (its fonts, its shaper, and the drawing of their color glyphs) in `us.hebi.mobilefx.host.internal.bugfixes`. The fixes fall into three groups:

- **Text:** emoji and characters missing from the app's font on Android, complex scripts and emoji sequences on both systems, and the weights and kerning of the system font on iOS.
- **Drawing cost:** nodes far outside the clip are skipped, a cached scroll viewport no longer draws the whole page, fills with unequal corner radii and shaped regions under a scale stay on the fast path, and fully transparent fills are skipped.
- **Image size:** the image loader no longer pulls AWT into the image.

These fixes exist only in the native images, and the desktop JVM still has the bugs. A test on the JVM therefore counts drawing cost the way the phones draw, which can differ from how the JVM itself draws. Each substitution is tied to the JavaFX version it was written against and is checked again when JavaFX is upgraded.

## Performance

A phone redraws a scrolling page every frame at up to 120 Hz. It does so on a GPU pipeline whose fast path covers rectangles with one corner radius, cached glyphs, and images. Anything that leaves that path (paths rasterized on the CPU, offscreen passes, and masks) costs time on every frame. The design addresses this in four ways:

1. **The themes stay on the fast path.** [Performance](performance.md) lists what to avoid and what to use instead, and that list applies to an app's own CSS as well.
2. **A test keeps it that way.** `SlowPaths` walks a scene with the phones' rules and lists every node and rule that would draw slowly. The sampler's build runs it over every page in every state.
3. **Caches for content at rest.** A card with a shadow, a chip, or a carousel item caches itself while it is still and drops the cache while it changes. On Android the scroll pane's viewport stays cached, while on iOS it is drawn directly. Each was measured as the faster way on its system.
4. **Nothing runs at rest**, as described under Motion. Code that runs every frame also avoids allocation, since a collection by the serial garbage collector stops the UI thread for a frame or two.

## Accessibility

A screen reader cannot see a scene that draws itself, so the host describes it. While VoiceOver or TalkBack is on, the host walks the scene after layout and reads each control's standard JavaFX accessibility attributes (role, text, value, and state). It sends a flat list of elements to the system. The reader presents them and acts on them. Each control is one element, and a modal layer hides the page below it. The walk only runs while a reader is on. Where the result differs from a native app is listed in [Limitations](limitations.md#screen-reader-deviations-from-native).

## Languages

The controls bring their own words (Cancel, Done, Search, and the spoken labels) in 31 languages. At launch the default locale becomes the first of the phone's languages declared by the app, or English otherwise, while dates and numbers keep the phone's regional format. A native image contains only the locales listed in the build.

## Debugging and testing

Most problems can be found on the desktop, where the app is a normal Java program.

| Tool | Where | What it is for |
|---|---|---|
| JVM preview | any app, desktop | the app in a phone-sized window, with the debugger of the IDE. The [start parameters](host.md#start-parameters) pick the theme (`-Dmobilefx.style=ios` or `android`), add the insets of a phone (`-Dmobilefx.safeArea=iphone`, `android-tall`, or `top,right,bottom,left`), show a software keyboard drawn by JavaFX (`-Dmobilefx.keyboard=true`), and set the language of its keys (`-Dmobilefx.keyboard.locale=de-CH`, or `de,en` for several that the globe key cycles through). `-Dmobilefx.kiosk=true` makes the window permanently full screen for a touch panel, hides the cursor, and turns the keyboard on unless `mobilefx.keyboard` is false (see [Kiosk mode](kiosk.md)). Escape acts as back |
| `MobileTheme` setters | any app | switch the platform, appearance, accent, animations, and the motion scheme of Android while the app runs |
| `us.hebi.mobilefx.testing` | tests of any app | `@FxTest` runs a test on the FX thread with stepped time, `FxTestToolkit` steps frames, `Find` looks up nodes, `FakeTouch` taps and drags, and `FakeHost` stands in for the phone |
| `SlowPaths` | tests of any app | `assertNone(root)` fails when a scene would draw slowly on a phone, and `find` lists the nodes and rules |
| Slow path outlines | any app, phones | outlines each slow path on the screen and labels it with the rule. An app binds `SlowPathOutlines.install(root).showingProperty()` to a settings switch |
| `SnapshotWriter` | tests of any app | writes nodes as PNG files without AWT, into a directory or a zip file. `-Dmobilefx.snapshotWriter.timing=true` prints the times of each write |
| Frame counter | any app, phones | shows presented frames and pulses per second in a native label, with `-Dmobilefx.frameCounter=true` or `MobileFx.frameCounterVisibleProperty()`. A still page shows 0 |
| Render counters | any app, phones | `RenderCounters` reports the slow paths of Prism per node in an image built with `-Dstaticfx.renderCallback=us.hebi.mobilefx.host.diagnostics.RenderCounters`. Experimental |
| Screen reader tree | any app | `-Dmobilefx.screenReader=true` keeps the tree running without a reader, so the elements can be checked |
| Logging | any app, phones | `System.Logger` goes to logcat and to the iOS system log. On Android, `System.out` and `System.err` go to logcat as well, under the tags `stdout` and `stderr` |
| Snapshots of every page | sampler | its tests render each page in both themes, in light and dark, and at three text sizes |
| Export on the device | sampler | writes every page as it is drawn on the phone into a zip |
| Live CSS | sampler | reloads a stylesheet pushed to the phone without a rebuild |

The last three tools live in the sampler and are not library API. Tests in `mobilefx-controls` assert behavior and structure on stepped time and avoid the wall clock. A second run with JavaFX's touch properties (`-Ptouch`) covers the branches taken by JavaFX's own skins on a touch screen. The native code of the hosts is not covered by JVM tests and is checked on the phones.

## What to keep in mind when changing things

- JavaFX is pinned. The fixes above and the host's hooks into glass are written against one JavaFX version, and an upgrade means going through all of them.
- The controls must keep working without a host, so every call into `SystemServices` has a fallback for the desktop.
- A new control gets a separate skin per platform only where the platforms differ. Check its styles against [Performance](performance.md) and add it to the sampler, whose tests then cover its drawing cost and how it looks at larger text sizes.
- A new platform call belongs in `mobilefx-platform`, without JavaFX and with a Java fallback for the JVM.
