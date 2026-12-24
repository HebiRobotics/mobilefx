# Architecture

MobileFX consists of JavaFX controls with a theme for each platform, and a host that runs the app on a phone. This page explains how they work internally, from the choice of a skin to the frame on the screen, and the reasons behind the design. It is meant for people who build on the library or change it. The [controls reference](../mobilefx-controls/README.md#controls) describes how to use a single control, and [Building](building.md) describes the build.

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

- `mobilefx-controls` never imports the host or the platform layer. It gets what it needs from the system through a small set of hooks in `SystemServices`, such as the dark appearance, the safe area, the keyboard, haptics, and the touch samples. The host sets these hooks at launch. Without a host, such as in tests, the controls use the values of JavaFX instead. This is why the whole library runs and is tested without a phone.
- `mobilefx-platform` and the services in it never import JavaFX, so a library without a user interface can use them as well. The caller decides on which thread a result arrives.

## Themes and skins

<a href="graphics/theme-skins-light.svg">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="graphics/theme-skins-dark.svg">
    <img src="graphics/theme-skins-light.svg" width="800" alt="The app's scene flows through MobileTheme, which selects ios.css and Cupertino skins on an iPhone or android.css and Material skins on an Android phone">
  </picture>
</a>

`MobileTheme.install()` sets the user-agent stylesheet of the application to `theme/ios.css` or `theme/android.css` and tracks every window from then on. Calling it again has no effect. For each scene it sets the color scheme and marks the root with the pseudo-classes `:ios` or `:android`, `:dark`, and the motion level.

CSS alone decides which platform a control looks like. Both stylesheets style the same selectors and set the skin class with `-fx-skin`. Where the platforms differ, the stylesheets use different skins, such as `CupertinoSliderSkin` and `MaterialSliderSkin`. Where one skin can serve both platforms with different parameters, both stylesheets use the same one, such as `SwitchSkin` or `ScrollingListViewSkin`.

A test checks that both themes set a skin for the same selectors. [Components](components.md#which-skin-a-stock-control-gets) has a table of the skins.

- **The platform** is the system on a phone. On the desktop it is Android unless `-Dmobilefx.style=ios` is set. `MobileTheme.setPlatform` swaps the stylesheet while the app runs.
- **Light and dark** are color tokens that follow the color roles of Material 3, such as `-color-surface` and `-color-primary`. The stylesheets define the tokens twice, with the dark values inside `@media (prefers-color-scheme: dark)`, and JavaFX picks the values that match the color scheme of the scene. The style classes `dark-scheme` and `light-scheme` redefine the tokens for a single container. An overlay that is shown from a node inside such a container uses the same scheme.
- **The accent** is a small generated stylesheet with the tokens derived from one color. On Android these are a tonal palette of Material 3, computed with a port of Google's material-color-utilities. The accent stylesheet comes before the stylesheets of the app, so the app can still override it.
- **Text sizes** come from _TextRole_, which has a role for each text style of both platforms. Each platform has a table with the sizes of every role, based on Dynamic Type on iOS and on the font scale on Android. When the text size of the system changes, the theme is generated again with the new sizes and installed again.

The stylesheets are generated from the SCSS in `mobilefx-styles`, which builds on AtlantaFX and replaces the palettes with the tokens. The generated `ios.css` and `android.css` are committed in `mobilefx-controls`, because the builds of a phone image do not run Sass. A change to the SCSS is therefore committed together with the regenerated CSS.

### How things are chosen

The code of an app never needs to check which system it runs on. The table below shows where each choice is made:

| What | When | Decided by |
|---|---|---|
| Target system and CPU | image build | the Maven profile: `android`, `ios`, `ios-simulator`, or `desktop` |
| Native side of JavaFX | image build | StaticFX links the archives of the target: Monocle with OpenGL ES on Android, the iOS glass with OpenGL ES on iOS, and the regular desktop pipelines on the desktop |
| Native code of a service | image build | each service is Java with a fallback for the JVM, and the image swaps in the C or Objective-C code for the target |
| Skins, sizes, and motion | launch, or `MobileTheme.setPlatform` | the system the app runs on. On the desktop it is Android unless `-Dmobilefx.style=ios` is set |
| Light or dark | while it runs | the appearance of the system, or `MobileTheme.setAppearance` |
| Accent color | while it runs | the stock color of the platform, or `MobileTheme.setAccent` |
| Text size | while it runs | Dynamic Type on iOS and the font scale on Android, for all text with a `TextRole` |
| Animations | while it runs | the reduced motion setting of the system, or `MobileTheme.setAnimations` |
| Language | launch | the first language in the list of the phone that the app declares. Without a match it is the first declared language, and English if the app declares none |

Some controls have no native counterpart on one of the platforms. They take the closest native form of that platform instead. For example, a floating action button becomes the last button of the iOS top bar, a snackbar becomes an iOS banner, and Android uses the iOS wheel picker.

## One scene, many layers

A phone gives a JavaFX app a single surface. However, JavaFX opens popups, menus, dialogs, and tooltips as separate windows. The order in which the pulses of these windows run is not defined relative to the main scene, and the windows know nothing about the safe area, the keyboard, or the back action of Android. Everything that shows above a page is therefore a node inside the one scene of the app.

_MobileRoot_ is the root of that scene. It holds the content of the app and one layer above it for each kind of overlay:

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

Each layer is an unmanaged region, which makes it a separate layout root. As a result, a moving sheet does not lay out the page below it, and a changing page does not lay out the sheet. An empty layer draws nothing and takes no touches. The fixed order also decides what shows on top, so a menu opened from a sheet is always above the sheet.

The overlays keep the API of the JavaFX _PopupWindow_ (`show`, `hide`, `isShowing`). The stock controls that open a popup (_ComboBox_, _MenuButton_, _ChoiceBox_, _DatePicker_, _ContextMenu_, and _Tooltip_) show it on the layers of the root if there is a root above them. Without a root, such as in a plain desktop app that only uses the stylesheet, they open a regular JavaFX window.

_Shell_ is the usual content. It holds the tab bar or rail, a stack of pages per tab, the transitions between pages, and the edge swipe back. A _Page_ is built once and can be shown many times. The _TopAppBar_ of a page collapses the large title based on where the title is on the screen while the content scrolls.

### Back action

The back action goes from the top layer down and stops at the first step that applies:

1. An open popup or dialog window of JavaFX closes.
2. With the Android theme, a text selection is cleared.
3. The overlay shown last closes. With the Android theme, a sheet at the largest detent moves to the next smaller detent first, unless `AndroidMotion.VIEWS` is set.
4. Full-screen content goes back or closes.
5. A rail that is expanded over the pages collapses, or a contextual top app bar closes.
6. The current page handles the action in `onBack`.
7. The top page is removed from the stack.
8. The shell returns to its first tab.

The app only goes to the background if none of these steps applied. The system back of Android and the Escape key on the desktop both call the same method, `back(root)` of _MobileApplication_.

## The phases of a frame

JavaFX draws in pulses. A pulse first runs the animations and the `runLater` actions. Then each scene runs the pre-layout listeners, the CSS pass, the layout pass, and the post-layout listeners. Finally, the changes go to the render thread. The controls keep each kind of work in one phase, so every frame is consistent and no phase runs twice:

```mermaid
flowchart LR
    events["events, animations,<br/>pre-layout hooks"] --> css["CSS pass"] --> layout["layout pass"] --> post["post-layout hooks"] --> render["render"]
    events -.- e1["add and remove nodes<br/>set state and pseudo-classes"]
    css -.- c1["skins are created<br/>and styled"]
    layout -.- l1["sizes are read<br/>managed children are placed"]
    post -.- p1["unmanaged nodes are placed<br/>canvases are drawn"]
```

- **Nodes and state change before the CSS pass.** A node added during layout has missed the CSS pass and would show unstyled for a frame.
- **Sizes are decided in `layoutChildren`**, where each child is placed once. A node that moves twice in one pass requests another layout, so the page keeps rendering forever even though it looks still.
- **Unmanaged nodes are placed where their position is known.** An overlay that fills a layer is placed in the layout of the layer. Selection handles, the magnifier, and the edit menu sit over nodes that are laid out by other parents. They are placed in a post-layout hook, because the positions are final at that point. Moving an unmanaged node in a post-layout hook causes no new layout and still shows in the same frame.
- **Hooks cost nothing at rest.** _MobileRoot_ registers one pre-layout and one post-layout listener with the scene and keeps the hooks of the controls in separate lists. A hook checks a flag and returns, and it never requests a pulse by itself.
- **No forced CSS pass, with listed exceptions.** `applyCss()` restyles from the topmost unstyled ancestor and runs the pass out of order. There are only a few exceptions, and each one has a reason. The main one is that a page or an overlay is styled once when it joins the scene, so the skins exist and the motion can start in the first frame.

The [pulse notes of mobilefx-controls](../mobilefx-controls/docs/architecture.md) have the full list of exceptions with the phase and the cost of each. The same split is used by chart-fx for charts.

## Motion

iOS motion uses springs that are solved in every pulse (`Spring`, `SpringTransition`). A spring starts with the speed of the finger when a drag ends. It can also change the target while it runs, so an interrupted transition on iOS never jumps.

Android motion uses the motion tokens of Material 3. These are springs in the standard and expressive schemes, and the older easing curves on request. A skin reads which family applies from the CSS property `-mobile-motion`, so motion follows the stylesheet like everything else.

Where a comment says "measured", the constants were measured on the native transitions of the platforms. The [measurements](../mobilefx-controls/docs/README.md) of `mobilefx-controls` have the numbers and describe how they were taken.

The animation level is system, full, reduced, cross-fade, or off. It follows the reduced motion setting of the system unless the app sets it, and it reaches the skins as a pseudo-class of the root. All timers of the controls, such as delays, the blinking caret, and long presses, read a single clock, `ControlClock`. Tests step this clock by hand.

### No redraws at rest

A running animation costs a pulse and a draw per frame. On Android it also rebuilds the cached viewport of the scroll pane, even if the animated node is scrolled off the screen. Animations therefore stop when they have done their job, and an idle ripple is not drawn. A page that is still shows 0 frames per second in the frame counter.

## Touch and scrolling

JavaFX turns touches into mouse events. On a phone those are not enough to move content the way the system does, because the events have no timestamps. Android also delivers whole pixels, and several samples that the system collected within one frame arrive as one event. A fling computed from such events feels wrong.

The host therefore keeps the touch samples of the system with the time and the sub-pixel position of each one, going back at least a tenth of a second. `mobilefx-controls` reads them through `SystemServices` when a drag ends. The release speed comes from a least-squares fit over the last samples, with the time window of each platform. On the desktop and in tests, the same code uses the times at which the handlers ran.

`FingerScroller` is the one engine behind scroll panes, lists, and menus. It starts to scroll once the finger moves past the touch slop, and it continues with the fling of the platform when the finger lifts:

- iOS: the fling decays like UIScrollView, and the content rubber-bands at the edge.
- Android: the fling follows the spline of the Android scroller, and the content stretches at the edge.

Nested scrollers hand a drag over to each other by claiming it. _Scrolling_ has the public helpers for scroll panes and lists. _Gestures_ and _Drag_ are the smaller pieces for taps, long presses, swipes, and following a finger. They are public as well, so apps can use them for custom controls.

## Text input

Text fields keep the text model and the behavior of JavaFX and add what a phone needs. `CaretTextFieldSkin` and `CaretTextAreaSkin` draw the caret in the tint color and add the selection handles, the magnifier, and the edit menu, which are on the layers of the root.

### Keyboard of the system

The software keyboard of Android and iOS does not send keys. The host gives the system an editor with a copy of the text, the selection, and the composed text of the focused node. On Android the editor is the input connection of `FxActivity`, and on iOS it is a `UITextInput` view in the native code of the image.

Every change of the keyboard reaches the node as a JavaFX input method event, like with an input method on the desktop. Changes in JavaFX go back to the editor, so the keyboard knows when the user moves the caret. This is what makes predictions, corrections of earlier words, composed text, and non-Latin keyboards work. The mobile ports of JavaFX only support key-by-key input, which limits the keyboard to ASCII on iOS.

_InputTraits_ sets the keyboard, the return key, and the autofill hints per node. A node with a custom text model takes part through _EditableText_, as [The JavaFX host](host.md#custom-text-nodes) describes.

On iOS, glass would make the JavaFX window the first responder for a text control. The host prevents this and makes the editor the first responder instead. The JavaFX window also keeps the focus when the keyboard closes. Otherwise, a menu opened by a tap while the keyboard was up would close again once the keyboard is down.

Focus alone does not open the keyboard, because JavaFX also moves the focus to the first control when the focus owner leaves the scene. The host uses `SystemServices` to tell the controls which node currently has the keyboard open.

### Keyboard animation

The height of the keyboard arrives together with the duration and the curve of the system animation. _MobileRoot_ applies the height once per frame before layout. This way sheets lift, pages pad or pan, and the focused field scrolls into view in step with the keyboard.

## The hosts

The `main` method of an app is ordinary Java. On a phone it runs inside the native library produced by the build. A small host on each system loads that library and gives JavaFX a surface:

```mermaid
sequenceDiagram
    participant OS as Android or iOS
    participant Host as Host (FxActivity or MobileFxHost)
    participant Image as Native image
    participant App as The app's main
    OS->>Host: start the activity or the scene
    Host->>Image: load the library, create the isolate,<br/>pass directories, locale and time zone
    Host->>Image: mobilefx_host_launch(main class), on its own thread
    Image->>Image: set up glass for the phone,<br/>install keyboard and screen reader support
    Image->>App: main(args)
    App->>Image: MobileFxLauncher.launch(app)
    Image->>Image: fill SystemServices, install the theme,<br/>create the scene with a MobileRoot
    Image->>App: start(root)
    Image->>Host: first frame presented
    Host->>OS: remove the launch cover
```

- **Android.** `FxActivity` owns a `SurfaceView` and hands its window to the Monocle glass of JavaFX, which renders with the OpenGL ES pipeline of Prism over EGL. The activity draws edge to edge, reports the insets, and forwards touches. It covers the window with the background of the theme until JavaFX has presented the first frame, so users don't see a black screen at launch. Pulses follow the `Choreographer` of the system.
- **iOS.** The Swift package `MobileFxHost` provides the app and scene delegates. It starts the library when the app launches, and it starts the launch thread once the scene comes to the foreground. The iOS glass of JavaFX creates the view, and Prism renders with OpenGL ES. The host then presents each frame through a `CAMetalLayer`, because the OpenGL layer only reached about 80 frames per second on a 120 Hz screen under load. The display link of glass pauses while nothing is drawn.
- **Desktop.** The same _MobileApplication_ opens a phone-sized window with the theme. Escape acts as back, and `-Dmobilefx.safeArea` pads the content like the bars of a phone.

_MobileFx_ has the properties that an app binds to on the FX thread, such as the app state, dark mode, the orientation, the safe area, and the keyboard. The back handler is set there as well. Everything else that the controls need from the system goes through `SystemServices`, which the launcher fills on a phone.

### Hooks into glass

The host changes the glass layer of JavaFX in a few places that are not public API. All of these changes are in the native code of `mobilefx-host`, under `src/main/resources/META-INF/mobile/native/`. They depend on the JavaFX version of the release (see [Your own project](your-own-project.md)), so each JavaFX update needs a check on both phones.

On Android, `android/mobilefx_host.c` replaces `eglSwapBuffers`. `EGL.c` of glass links the version of the host before the one in libEGL. The replacement does three things:

- It counts the presented frames for the frame counter.
- It removes the launch cover of `FxActivity` after the first frame.
- It asks glass for one more redraw if the size of a frame did not match the window. Android's EGL resizes the buffers of a surface only after the next swap, so the old frame would stay on the screen after a rotation.

On iOS, all changes are in `ios/mobilefx_host.m`:

- **Presenting through Metal.** Prism still draws with OpenGL ES, but into an IOSurface instead of the renderbuffer. The host replaces `presentRenderbuffer:` as well as `layoutSubviews` and `didMoveToSuperview` of `GlassViewGL`, so it can copy the surface into a `CAMetalLayer`. Setting `MOBILEFX_EAGL=1` in the environment keeps the original present of glass for comparison.
- **Render thread.** `begin` of `GlassViewGL` runs directly on the thread of the renderer, as before JDK-8377706. Since that change glass waits for the main thread there, which can cause a deadlock when a popup resizes.
- **Window and status bar.** On `GlassViewController` the host handles changes of the safe area, the bounds of the stages after an iPad window was resized, and `prefersStatusBarHidden`.
- **Screen bounds.** The host replaces `applicationFrame` of `UIScreen`, because its height is NaN in an app with a scene.

### Checks after a JavaFX update

After a JavaFX update, check the following on an Android phone and on an iPhone:

- The app starts, and the launch cover goes away with the first frame, without a black or stuck frame.
- With the frame counter on, a scrolling list shows the refresh rate of the screen (120 on an iPhone 14 Pro), and a still page shows 0.
- A JavaFX popup window, such as a _ChoiceBox_ outside a _MobileRoot_, opens below its control and clear of the status bar, and closes again.
- Rotating the phone moves the content clear of the cutout and the home indicator.
- After a rotation, a still page fills the screen.
- The _PhotoViewer_ hides the iOS status bar together with the bars of the viewer.
- On an iPad, the app follows a window resized in Stage Manager.

## Fixes of JavaFX

The mobile ports of JavaFX have bugs and slow paths that never show on a desktop. The fixes are GraalVM substitutions that stay in place until JavaFX has a fix. A substitution replaces one method of JavaFX and only applies inside a native image.

The fixes for the code of JavaFX are in `jfx-static-feature`, in the package `us.hebi.graalvm.jfx.bugfixes`. Each one mentions the bug, the replaced line in the JavaFX source, and when it can be removed. The fixes that call into Android (fonts, the shaper, and color glyphs) are part of the host, in the package `us.hebi.mobilefx.host.internal.bugfixes`.

Most of the fixes are in one of three groups:

- **Text:** emoji and characters missing from the app font on Android, complex scripts and emoji sequences on both systems, and the weights and kerning of the system font on iOS.
- **Drawing cost:** nodes far outside the clip are skipped, a cached scroll viewport does not draw the whole page, fills with unequal corner radii and shaped regions under a scale stay on the fast path, and fully transparent fills are skipped.
- **Image size:** the image loader does not pull AWT into the image.

The desktop JVM still has these bugs, since the fixes only exist in the native images. A test on the JVM therefore counts the drawing cost the way the phones draw, which can differ from what the JVM does. Each substitution is written for one JavaFX version and has to be checked again when JavaFX is upgraded.

## Performance

A phone redraws a scrolling page on every frame, at up to 120 Hz. The GPU pipeline has a fast path for rectangles with one corner radius, cached glyphs, and images. Everything else costs extra time on every frame, such as paths rasterized on the CPU, offscreen passes, and masks. The design addresses this in four ways:

1. **The themes stay on the fast path.** [Performance](performance.md) lists what to avoid and what to use instead. The list applies to the CSS of an app as well.
2. **A test keeps it that way.** `SlowPaths` walks a scene with the rules of the phones and lists every node and rule that would draw slowly. The build of the sampler runs it over every page in every state.
3. **Caches for content at rest.** A card with a shadow, a chip, or a carousel item is cached while it is still, and the cache is dropped while it changes. The viewport of a scroll pane stays cached on Android and is drawn directly on iOS. Measurements showed that each is the faster way on that system.
4. **Nothing runs at rest**, as described in [Motion](#no-redraws-at-rest). Code that runs on every frame also avoids allocation, because a collection by the serial garbage collector stops the UI thread for a frame or two.

## Accessibility

A screen reader cannot see into a scene that draws itself, so the host describes the scene to VoiceOver and TalkBack. The host walks the scene after layout and reads the standard JavaFX accessibility attributes of each control (role, text, value, and state). It then sends a flat list of elements to the system, which the reader presents and acts on.

Each control is one element, and a modal layer hides the page below it. The walk only runs while a reader is on. [Limitations](limitations.md#screen-reader-deviations-from-native) lists where the result differs from a native app.

## Languages

The controls come with translations for the built-in words (Cancel, Done, Search, and the spoken labels) in 31 languages. At launch the default locale is set to the first language in the list of the phone that the app declares, while dates and numbers keep the regional format of the phone. [The JavaFX host](host.md#time-zone-and-languages) has the details. A native image only contains the locales listed in the build.

## Debugging and testing

Most problems can be found on the desktop, where the app is a normal Java program. The following tools help with the rest:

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
| Snapshots of every page | sampler | the tests render each page in both themes, in light and dark. With `-Dmobilefx.fontScaleSnapshots=true` they also render the pages at three text sizes |
| Export on the device | sampler | writes every page as it is drawn on the phone into a zip file |
| Live CSS | sampler | reloads a stylesheet pushed to the phone without a rebuild |

The tools marked with "sampler" are part of the sampler and not library API.

Tests in `mobilefx-controls` check behavior and structure on stepped time and avoid the wall clock. A second run with the touch properties of JavaFX (`-Ptouch`) covers the branches that the JavaFX skins take on a touch screen. JVM tests do not cover the native code of the hosts. It is checked on the phones.

## What to keep in mind when changing things

- JavaFX is pinned. The [fixes of JavaFX](#fixes-of-javafx) and the [hooks into glass](#hooks-into-glass) are written for one JavaFX version, and an upgrade means going through all of them.
- The controls must keep working without a host, so every call into `SystemServices` has a fallback for the desktop.
- A new control only gets a separate skin per platform where the platforms differ. Check the styles against [Performance](performance.md) and add the control to the sampler, whose tests then cover the drawing cost. The pictures at larger text sizes are only written on request (see [Testing](testing.md#pictures-and-measurements-of-this-repository)).
- A new platform call belongs in `mobilefx-platform`, without JavaFX and with a Java fallback for the JVM.
