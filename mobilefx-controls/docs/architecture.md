# Architecture

Notes for maintainers on where the controls do their work within a JavaFX pulse. Users of the library rarely need them: an app that changes its nodes in event handlers and lays them out in `layoutChildren` already follows them.

## Where work happens in a pulse

JavaFX draws in pulses, at most one per frame and only when something changed. A pulse runs the animations first, Timelines, transitions and AnimationTimers, together with the `Platform.runLater` actions that came in since the last one. Then each scene goes through its phases in a fixed order (`Scene.ScenePulseListener`):

1. The pre-layout listeners.
2. The CSS pass, which styles every node that is marked dirty. A control that gets its skin here, from `-fx-skin` or `createDefaultSkin()`, has the skin's parts styled in the same pass, since a parent styles itself before it goes through its children.
3. The layout pass, which runs `layoutChildren` down from every node that asked for a layout.
4. The post-layout listeners.
5. The bounds are updated and the changes go to the render thread.

The controls keep to this order, so that every frame is consistent within itself and no phase runs twice:

- **Nodes and state change before the CSS pass.** Nodes are added and removed, and pseudo-classes, style classes and values are set, in event handlers, `runLater` actions, animations or pre-layout hooks. The pulse's own CSS pass then styles all of it. Nothing calls `applyCss()` to style a node that the next CSS pass would style anyway: it runs the pass out of order, and on a node that is already clean it styles it a second time for nothing.
- **Sizes and the places of managed children are decided in `layoutChildren`.** Sizes are read there, and so are the start values of a motion. A layout never adds or removes nodes and never sets a pseudo-class, since a node added during the layout pass missed the CSS pass and shows unstyled for a frame.
- **Unmanaged nodes are placed in the layout where their place is known, otherwise in a post-layout hook.** Overlays, menus, popovers, selection handles and the magnifier sit over nodes that other parents lay out, and only after the layout pass are those places final. Moving an unmanaged node there lays nothing out again and shows in the same frame. An overlay with children of its own gets its size in the layout pass, so the hook only moves it. A leaf such as the caret may also change its size there.
- **Post-layout hooks also draw and observe.** A `Canvas` is drawn there from the final geometry, as `Skeleton` draws its placeholders and the shimmer. The screen reader's tree and the frame counter only look.
- **Hooks are cheap when nothing changed.** A hook checks a flag and returns. It never asks for a pulse by itself: whatever made it dirty calls `requestLayout()` or changes a property, which does.

This is the split that chart-fx uses for its charts (its [Architecture](https://github.com/fair-acc/chart-fx/blob/main/docs/Architecture.md)), there to keep the drawn data consistent with the axes in every frame. The controls take the same idea, with overlays placed in post-layout as well.

## MobileRoot's hooks

`MobileRoot` registers one pre-layout and one post-layout listener with its scene and calls its own hooks from them, in the order they were added (`addPreLayoutHook`, `addPostLayoutHook` and their `remove` methods). A hook may add or remove hooks while they run. Adding or removing a listener on the scene copies the scene's whole list, which the root's own lists avoid for the overlays and skins that come and go.

A node gets its scene as soon as it is added to a parent in a scene, which can be after that pulse's pre-layout listeners, e.g. a skin's part created in the CSS pass or a node added during the layout. The root therefore runs its pre-layout hooks once when it gets its scene. That needs the root's own list: a scene has no public way to list or run its listeners.

Controls register through `LayoutHooks`, which follows a node from scene to scene, uses the hooks of the root above it and falls back to the scene's own listeners where there is no root, as in a `Popup` or a plain desktop scene. It runs a control's pre-layout hook when the control joins, unless the control's root joins with it and runs it.

## The exceptions

These sites force CSS or layout, run late, or defer to a later pulse. Each is listed with the phase it runs in and what it costs. Plain `requestLayout()` calls from setters and events are normal and not listed (about 55 of them over 30 classes, most in `SceneMenu`, `MenuRows` and `CarouselSkin`).

| Site | Phase | Why it is needed | Impact |
|---|---|---|---|
| `MobileRoot.setContent` and `MobileRoot.show` (menus, tooltips, the edit menu, an app's overlays), `Shell` page push (`showView`) and the views it fills anew (a detail into its pane in `showDetail`, a page shown anew in `retile`, a FAB or bottom bar set while the page shows in `onBarsChanged`), overlay show in `ModalSheet`, `SideSheet`, `Snackbar`, `SceneDialog`, `SearchView`, `PhotoViewer`: `applyCss()` | event, before the pulse | The content is styled as it joins, because a `-fx-skin` skin is styled a pulse late (`Control.doProcessCSS`), its motion style decides how it appears, and a keyboard frame in the same event lays it out before the CSS pass | One CSS pass over the new subtree, once per push or show. No frame-late risk, it removes one |
| `Shell` size-class listeners (`compact`, width class) of a shell inside a smaller frame, e.g. a sampler page's: the pseudo-classes, `retile()`, `applyChrome()` and `applyCss()` | layout pass | Such a shell learns its size only in the layout, after the frame's CSS pass, and the bars would draw in the old state's styles for a frame. A shell that fills its scene, through the root, its full-screen layer or a `StackPane`, sets its classes from the scene's `width` and `height` before the pulse and needs none of it | A CSS pass on the shell per class that flips, only in the frame where it flips, and a page shown anew where a list-detail page tiles or stops tiling |
| `MobileRoot.layKeyboardOut`: `layout()` on the root | pre-layout, once per frame of the keyboard | The keyboard's listeners only mark the root's overlays and shells, and a focus change while it is up the plain `ScrollPane` of the content to pad. After the pulse's animations the hook pads them all, lays the root out once and then writes the scroll positions and the pan, which need the new range. Before the CSS pass, as sticky headers and `TopAppBar` `:scrolled` follow the `vvalue` | One layout of the root per keyboard frame, two when a page sits at its minimum height, then the pulse's own relayout of the scrolled panes. A height or chrome change pads at once during the layout it comes in |
| `Shell.applyKeyboard` and `padPages`: `layout()` on the shell | layout pass, from the shell's height listener, or an event that changes the chrome | While a keyboard shows, the pages pad up to it from the bars' places at the new height, which only a layout of the shell gives. At their minimum height they are measured once more without the padding, and the focused field is revealed from the padded layout | Only while a keyboard shows and until its padding is undone: up to three layouts of the shell within the pass. No frame-late risk |
| `ClockDialSkin`, `SegmentedControlSkin`, `OneTimeCodeField`, `CalendarViewSkin` (year list), `SceneDialog` (pane): `layout()` on a child | inside the own `layoutChildren` | The child's geometry is read right after, in the same pass. `DialogPane` takes its preferred height back in its own layout (JavaFX 27) | Cheap, the child is laid out once more in the same pass. No frame-late risk |
| `ScrollingComboBoxSkin.revealSelected`: `layout()` | event | The list makes its cells only in its layout, and the popup scrolls to the selected one | One layout per popup show |
| `ScrollingVirtualFlow.showBelowViewport`: cells added in `layoutChildren` | layout pass | The rows below the viewport, under a floating bar, are cells of its own, which only the layout can count. `setCellIndex` styles each one as stock `VirtualFlow` does its own cells (`applyCss()` per new cell, VirtualFlow.java:1851) | Only while an end inset is set, cells are reused. No frame-late risk |
| `Skeleton`, `Magnifier`, `SelectionHandles`, `TextMenu` (host and bar), `IndicatorTabPaneSkin`: pre- or post-layout hooks | pre-layout (flag checks, fill) and post-layout (placement, drawing) | Unmanaged parts and canvases are placed or drawn from the final geometry. `IndicatorTabPaneSkin` follows the header area, which lays out its tabs without a layout of the pane | A flag check per pulse when nothing changed. No frame-late risk |
| `Skeleton.place`: `applyCss()` on each text or image it redacts there | post-layout | Text a skin makes in this pulse's CSS pass and cells a list adds in its layout come after the pre-layout redaction, and would show for a frame | A CSS pass of those nodes only, which changes their opacity and no geometry. An ancestor still marked for CSS (a row whose `:canceled` was just taken back) is styled with them, as the next pulse would |
| `SelectionHandles.host`: `applyCss()` on the root's one set of text handles as it is made | post-layout, the first placement under a root | The unmanaged handles are added to the root's layer once and placed in the same frame, so they need their styles before they draw | One CSS pass of the handle panes, once per root |
| `MobileRoot.afterNextLayout`, used by `Gestures` for `:canceled` and by `TextTouch.selectAll` | post-layout | A canceled press sets `:canceled` for the pulse's own CSS pass, whose iOS row rules leave the release's fade out, and the root takes it back after that pass, when the row is at rest. After select all, a text area scrolls the caret into view in its layout, which would take the edit menu away, so the menu shows after that layout | One more pulse with a CSS pass of the row per cancel. Without a root `:canceled` stays until the next press. The menu of a select all shows one layout later |
| `TextMenu`: `Platform.requestNextPulse()` | event, then next pulse | The popup is its own window and its styled bar fills it in the next pulse | One extra pulse per show, and the popup can be a frame late (see below) |
| `Shell.layoutChildren`: `setContentInset`, `chrome.padSnackbar` | layout pass | The page and snackbar follow the height of the floating bar, which is only known in the layout | Both skip equal values, so only a changed bar height lays the page out again, in the same pass. A snackbar has its `:safe-area` from its show, the layout sets no style |
| `TextMenu` host's `layoutChildren`: `fill` shows and hides the bar's items | layout pass | Which items fit follows the sizes of this pulse's CSS pass | Only when the menu shows or pages (its `paging` flag). Visibility changes no style |
| `TopAppBar.layoutChildren`: `fitActions` shows and hides the actions and the overflow button, and sets the menu's items | layout pass | Which actions fit follows the bar's width and the sizes of this pulse's CSS pass. The overflow button is a child from the change of the actions on, so the CSS pass styles it while it is hidden | Only when the actions that fit change. Visibility changes no style, and the menu's items are in the menu's own window |
| `Shell`: `Platform.runLater(applyChrome)` | next pulse | The theme's paddings can be read once the bars have the scene, which they get after the shell | Once, at startup |
| `CalendarDatePickerSkin`, `SearchView.caretToEnd`, `TextTouch.edited`: `Platform.runLater` | next pulse | The action must follow the behavior or the focus change that is still running in this event (a keyboard that goes after the opening touch, select-all of `TextFieldBehavior`, a text check after all edits of the event) | Delays the effect by one pulse on purpose. `TextTouch.edited` coalesces to one run per event |
| `ControlClock`: `Platform.runLater` | timer thread to FX thread | Scheduled actions come from a timer thread | None |

- State derived from a property that CSS sets is a pulse late or lost when it is set while the node's own CSS is being applied. The controls avoid it, and where they cannot, one `applyCss()` on that node is the only forced pass that is right.
- A listener on a node's `width`, `height` or `layoutBounds` runs during the layout pass. It may ask for a layout, but it may not add nodes or set pseudo-classes. A decision that follows the size of the screen listens to the scene's `width` and `height` instead, which change before the pulse: `TimePickerDialog` switches to its horizontal layout that way, from both values each time, since a rotation sets one after the other.
- A `Popup` has its own scene, and the order in which scenes pulse is not defined, so placing one from another scene's post-layout can be a frame late. The library's overlays live on the root's layers inside the app's scene for this reason, among others.

## What used to break the order

Some code reached for `applyCss()` to read a style back. Those cases now go another way:

- `Chrome` padded a bar for the safe area with an inline `-fx-padding` of the larger of the stylesheet's padding and the inset, and to learn the stylesheet's padding it removed the inline style and forced a CSS pass on every call. The safe area is kept as a value of its own now and applied over the stylesheet's padding each time CSS sets it, with an inline style's origin, so the next pass that styles the bar sets the stylesheet's again.
- `Gestures` let go of a canceled press without the release's fade by setting `:canceled`, forcing a pass and removing it again in the same event. The pulse's own pass sees `:canceled` now, and the root takes it back after that pass.
- `Skeleton` created a region per placeholder inside its layout and forced a pass to read their corners back. It draws them on a canvas after the layout now.

## Pulses in the tests

A test marked `@FxTest` runs on the FX thread and steps the pulses itself, frame by frame: each step moves the controls' `ControlClock` (the timers of `Delay`, the caret's blink, the touch handlers' time) and the animations on by 1/60 s, runs what `runLater` queued and then the pulse that was asked for, in the same order as above.

The animations step with `com.sun.scenario.animation.fixed.pulse.length`, set by `FxTester` before the toolkit starts and in the module's pom, and the toolkit's own pulses are held while the test runs. A drag steps a frame between its events, so a fling's velocity comes from stepped time too. A test that counts pulses against the wall clock stays a plain `@Test` on real time.
