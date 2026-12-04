# Architecture

Notes for maintainers on where in a JavaFX pulse the controls do their work. Users of the library rarely need them. An app that changes its nodes in event handlers and lays them out in `layoutChildren` already follows them.

## Where work happens in a pulse

JavaFX draws in pulses, at most one per frame and only when something changed. A pulse first runs the animations (Timelines, transitions and AnimationTimers) and the `Platform.runLater` actions queued since the last pulse. Then each scene goes through its phases in a fixed order (`Scene.ScenePulseListener`):

1. The pre-layout listeners.
2. The CSS pass, which styles every node marked dirty. If a control gets its skin here, from `-fx-skin` or `createDefaultSkin()`, the skin's parts are styled in the same pass, since a parent styles itself before its children.
3. The layout pass, which runs `layoutChildren` down from every node that asked for a layout.
4. The post-layout listeners.
5. The bounds are updated and the changes go to the render thread.

The controls keep to this order, so that every frame is consistent and no phase runs twice:

- **Nodes and state change before the CSS pass.** Nodes are added and removed, and pseudo-classes, style classes and values are set, in event handlers, `runLater` actions, animations or pre-layout hooks. The pulse's own CSS pass then styles all of it. Nothing calls `applyCss()` on a node styled by the next CSS pass anyway. It would run the pass out of order and style an already clean node a second time.
- **Sizes and the positions of managed children are set in `layoutChildren`.** Sizes are read in the same method, and so are the start values of a motion. A layout never adds or removes nodes and never sets a pseudo-class. A node added during the layout pass missed the CSS pass and shows unstyled for a frame.
- **Unmanaged nodes are placed in the layout where their position is known, otherwise in a post-layout hook.** Overlays, menus, popovers, selection handles and the magnifier sit over nodes laid out by other parents, and those positions are only final after the layout pass. Moving an unmanaged node in a post-layout hook causes no new layout and shows in the same frame. An overlay with its own children gets its size in the layout pass, so the hook only moves it. A leaf such as the caret may also change its size in the hook.
- **Post-layout hooks also draw and observe.** A `Canvas` is drawn there from the final geometry, as `Skeleton` draws its placeholders and the shimmer. The screen reader's tree and the frame counter only read.
- **Hooks are cheap when nothing changed.** A hook checks a flag and returns. It never requests a pulse itself. Whatever made it dirty already did, by calling `requestLayout()` or changing a property.

chart-fx splits its charts' work the same way (its [Architecture](https://github.com/fair-acc/chart-fx/blob/main/docs/Architecture.md)), to keep the drawn data consistent with the axes in every frame. The controls also place overlays in post-layout.

## MobileRoot's hooks

`MobileRoot` registers one pre-layout and one post-layout listener with its scene and calls its own hooks from them, in the order they were added (`addPreLayoutHook`, `addPostLayoutHook` and their `remove` methods). A hook may add or remove hooks while they run. Adding or removing a listener on the scene copies the scene's whole list. The root's own lists avoid that for the overlays and skins that come and go.

A node gets its scene as soon as it is added to a parent in a scene. That can happen after the pulse's pre-layout listeners ran, for example for a skin part created in the CSS pass or a node added during the layout. The root therefore runs its pre-layout hooks once when it gets its scene. That needs the root's own list, since a scene has no public way to list or run its listeners.

Controls register through `LayoutHooks`. It follows a node from scene to scene and uses the hooks of the root above it. Where there is no root, as in a `Popup` or a plain desktop scene, it uses the scene's own listeners. It runs a control's pre-layout hook when the control joins a scene, unless the control's root joins with it and runs the hook.

## The exceptions

These sites force CSS or layout, run late, or defer to a later pulse. Each is listed with the phase it runs in and what it costs. Unless the Impact column says otherwise, none of them shows anything a frame late. Plain `requestLayout()` calls from setters and events are normal and not listed (about 55 of them over 30 classes, most in `SceneMenu`, `MenuRows` and `CarouselSkin`).

| Site | Phase | Why it is needed | Impact |
|---|---|---|---|
| `MobileRoot.setContent` and `MobileRoot.show` (menus, tooltips, the edit menu, an app's overlays), `Shell` page push (`showView`) and the views it fills anew (a detail into its pane in `showDetail`, a page shown anew in `retile`, a FAB or bottom bar set while the page shows in `onBarsChanged`), overlay show in `ModalSheet`, `SideSheet`, `Snackbar`, `SceneDialog`, `SearchView`, `PhotoViewer`: `applyCss()` | event, before the pulse | The content is styled as it joins. A `-fx-skin` skin would otherwise be styled a pulse late (`Control.doProcessCSS`). The motion style decides how the content appears, and a keyboard frame in the same event lays it out before the CSS pass | One CSS pass over the new subtree, once per push or show. It keeps the content from being styled a frame late |
| `Shell` size-class listeners (`compact`, width class) when the shell sits in a smaller frame, such as a sampler page: the pseudo-classes, `retile()`, `applyChrome()` and `applyCss()` | layout pass | Such a shell only learns its size in the layout, after the frame's CSS pass, and its bars would draw with the old styles for a frame. A shell that fills its scene, through the root, its full-screen layer or a `StackPane`, sets its classes from the scene's `width` and `height` before the pulse and needs none of this | A CSS pass on the shell per class that flips, only in the frame where it flips. Where a list-detail page starts or stops tiling, the page is also shown anew |
| `MobileRoot.layKeyboardOut`: `layout()` on the root | pre-layout, once per frame of the keyboard | The keyboard listeners only mark the root's overlays and shells. A focus change while the keyboard is up marks the content's plain `ScrollPane` for padding. After the pulse's animations the hook pads them all, lays the root out once, and then sets the scroll positions and the pan, which need the new range. This runs before the CSS pass, because sticky headers and `TopAppBar` `:scrolled` follow the `vvalue` | One layout of the root per keyboard frame, two when a page is at its minimum height, then the pulse's own relayout of the scrolled panes. A height or chrome change pads at once, during the layout it arrives in |
| `Shell.applyKeyboard` and `padPages`: `layout()` on the shell | layout pass, from the shell's height listener, or an event that changes the chrome | While a keyboard shows, the pages pad up to it from the positions of the bars at the new height, which only a layout of the shell gives. At their minimum height the pages are measured once more without the padding. The focused field is revealed from the padded layout | Only while a keyboard shows and until its padding is undone: up to three layouts of the shell within the pass |
| `ClockDialSkin`, `SegmentedControlSkin`, `OneTimeCodeField`, `CalendarViewSkin` (year list), `SceneDialog` (pane): `layout()` on a child | inside the own `layoutChildren` | The child's geometry is read right after, in the same pass. `DialogPane` takes its preferred height back in its own layout (JavaFX 27) | Cheap, the child is laid out once more in the same pass |
| `ScrollingComboBoxSkin.revealSelected`: `layout()` | event | The list makes its cells only in its layout, and the popup scrolls to the selected one | One layout per popup show |
| `ScrollingVirtualFlow.showBelowViewport`: cells added in `layoutChildren` | layout pass | The rows below the viewport, under a floating bar, are separate cells that only the layout can count. `setCellIndex` styles each one as stock `VirtualFlow` styles its own cells (`applyCss()` per new cell, VirtualFlow.java:1851) | Only while an end inset is set. Cells are reused |
| `Skeleton`, `Magnifier`, `SelectionHandles`, `TextMenu` (host and bar), `IndicatorTabPaneSkin`: pre- or post-layout hooks | pre-layout (flag checks, fill) and post-layout (placement, drawing) | Unmanaged parts and canvases are placed or drawn from the final geometry. `IndicatorTabPaneSkin` follows the header area, which lays out its tabs without a layout of the pane | A flag check per pulse when nothing changed |
| `Skeleton.place`: `applyCss()` on each text or image it redacts | post-layout | Text a skin creates in this pulse's CSS pass and cells a list adds in its layout arrive after the pre-layout redaction, and would show for a frame | A CSS pass of those nodes only, which changes their opacity and no geometry. An ancestor still marked for CSS (such as a row whose `:canceled` was just removed) is styled with them, as the next pulse would style it |
| `SelectionHandles.host`: `applyCss()` on the root's one set of text handles as it is made | post-layout, the first placement under a root | The unmanaged handles are added to the root's layer once and placed in the same frame, so they need their styles before they draw | One CSS pass of the handle panes, once per root |
| `MobileRoot.afterNextLayout`, used by `Gestures` for `:canceled` and by `TextTouch.selectAll` | post-layout | A canceled press sets `:canceled` for the pulse's own CSS pass, whose iOS row rules skip the release fade. The root removes it after that pass, when the row is at rest. After select all, a text area scrolls the caret into view in its layout, which would close the edit menu, so the menu shows after that layout | One more pulse with a CSS pass of the row per cancel. Without a root, `:canceled` stays until the next press. After select all the menu shows one layout later |
| `TextMenu`: `Platform.requestNextPulse()` | event, then next pulse | The popup is its own window and its styled bar fills it in the next pulse | One extra pulse per show, and the popup can be a frame late (see below) |
| `Shell.layoutChildren`: `setContentInset`, `chrome.padSnackbar` | layout pass | The page and snackbar follow the height of the floating bar, which is only known in the layout | Both skip equal values, so only a changed bar height lays the page out again, in the same pass. A snackbar gets `:safe-area` when it shows, so the layout sets no style |
| `TextMenu` host's `layoutChildren`: `fill` shows and hides the bar's items | layout pass | Which items fit follows the sizes from this pulse's CSS pass | Only when the menu shows or pages (its `paging` flag). Visibility changes no style |
| `TopAppBar.layoutChildren`: `fitActions` shows and hides the actions and the overflow button, and sets the menu's items | layout pass | Which actions fit follows the bar's width and the sizes from this pulse's CSS pass. The overflow button is a child while there are actions or menu items, so the CSS pass styles it even while it is hidden | Only when the actions that fit change. Visibility changes no style, and the menu's items are in the menu's own window |
| `Shell`: `Platform.runLater(applyChrome)` | next pulse | The theme's paddings can only be read once the bars are in the scene, which happens after the shell joins it | Once, at startup |
| `CalendarDatePickerSkin`, `SearchView.caretToEnd`, `TextTouch.edited`: `Platform.runLater` | next pulse | The action must run after the behavior or focus change still running in this event (hiding the keyboard after the touch that opened the picker, select-all of `TextFieldBehavior`, a text check after all edits of the event) | Delays the effect by one pulse on purpose. `TextTouch.edited` coalesces to one run per event |
| `ControlClock`: `Platform.runLater` | timer thread to FX thread | Scheduled actions come from a timer thread | None |

- State derived from a property set by CSS is a pulse late, or lost, if it is set while the node's own CSS is being applied. The controls avoid this. Where they cannot, one `applyCss()` on that node is the only correct forced pass.
- A listener on a node's `width`, `height` or `layoutBounds` runs during the layout pass. It may request a layout, but it may not add nodes or set pseudo-classes. A decision based on the screen size listens to the scene's `width` and `height` instead, which change before the pulse. `TimePickerDialog` switches to its horizontal layout that way. It checks both values each time, since a rotation sets one after the other.
- A `Popup` has its own scene, and the order in which scenes pulse is not defined. Placing a popup from another scene's post-layout hook can therefore be a frame late. This is one reason the library's overlays live on the root's layers inside the app's scene.

## What used to break the order

Some code used `applyCss()` to read a style back. Those cases now work differently:

- `Chrome` padded a bar for the safe area with an inline `-fx-padding` set to the larger of the stylesheet's padding and the inset. To read the stylesheet's padding it removed the inline style and forced a CSS pass on every call. Now the safe area is kept as a separate value and applied over the stylesheet's padding each time CSS sets it, with an inline style's origin. The next pass that styles the bar sets the stylesheet's padding again.
- `Gestures` skipped the release fade of a canceled press by setting `:canceled`, forcing a pass, and removing it again in the same event. Now the pulse's own pass sees `:canceled`, and the root removes it after that pass.
- `Skeleton` created a region per placeholder inside its layout and forced a pass to read their corner radii back. Now it draws them on a canvas after the layout.

## Pulses in the tests

A test marked `@FxTest` runs on the FX thread and steps the pulses itself, frame by frame. Each step advances the controls' `ControlClock` (the timers of `Delay`, the caret blink, the touch handlers' time) and the animations by 1/60 s. It then runs what `runLater` queued and the requested pulse, in the same order as above.

The animations step with `com.sun.scenario.animation.fixed.pulse.length`. `FxTester` sets it before the toolkit starts, and the module's pom sets it as well. The toolkit's own pulses are held while the test runs. A drag steps a frame between its events, so a fling's velocity also comes from stepped time. A test that counts pulses against the wall clock stays a plain `@Test` on real time.
