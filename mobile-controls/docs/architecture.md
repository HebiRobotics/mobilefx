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

A node gets its scene as soon as it is added to a parent in a scene, which can be after that pulse's pre-layout listeners, e.g. a skin's part created in the CSS pass or a node added during the layout. The root therefore runs its pre-layout hooks once when it gets its scene. That needs the root's own list: a scene has no public way to list or run its listeners. Controls register through `LayoutHooks`, which follows a node from scene to scene, uses the hooks of the root above it and falls back to the scene's own listeners where there is no root, as in a `Popup` or a plain desktop scene. It runs a control's pre-layout hook when the control joins, unless the control's root joins with it and runs it.

## The exceptions

- **State that follows a property CSS sets.** A pseudo-class set while the node's own CSS is being applied, from a listener on a property that the stylesheet set, comes too late for that pass and is a pulse late or lost. The controls avoid deriving state that way. Where it cannot be avoided, one `applyCss()` on that node is the only forced pass that is right.
- **Listeners on the results of a layout.** A listener on a node's `width`, `height` or `layoutBounds` runs during the layout pass. It may ask for a layout, but it may not add nodes or set pseudo-classes, for the reason above. A decision that follows the size of the screen listens to the scene's `width` and `height` instead, which change before the pulse: `TimePickerDialog` switches to its horizontal layout that way, from both values each time, since a rotation sets one after the other.
- **Popups are windows of their own.** A `Popup` has its own scene, and the order in which scenes pulse is not defined, so placing one from another scene's post-layout can be a frame late. The library's overlays live on the root's layers inside the app's scene for this reason, among others.

## What used to break the order

Some code reached for `applyCss()` to read a style back. Those cases now go another way:

- `Chrome` padded a bar for the safe area with an inline `-fx-padding` of the larger of the stylesheet's padding and the inset, and to learn the stylesheet's padding it removed the inline style and forced a CSS pass on every call. The safe area is kept as a value of its own now and applied over the stylesheet's padding each time CSS sets it, with an inline style's origin, so the next pass that styles the bar sets the stylesheet's again.
- `Gestures` let go of a cancelled press without the release's fade by setting `:canceled`, forcing a pass and removing it again in the same event. `:canceled` now stays until the next press, and the pulse's own pass sees it.
- `Skeleton` created a region per placeholder inside its layout and forced a pass to read their corners back. It draws them on a canvas after the layout now.

## Pulses in the tests

A test marked `@TestFx` runs on the FX thread and steps the pulses itself, frame by frame: each step moves the controls' `Clock` (the timers of `Delay`, the caret's blink, the touch handlers' time) and the animations on by 1/60 s, runs what `runLater` queued and then the pulse that was asked for, in the same order as above. The animations step with `com.sun.scenario.animation.fixed.pulse.length`, set in the module's pom, and the toolkit's own pulses are held while the test runs. A test that counts pulses against the wall clock, or a drag that needs time between its events for a fling, stays a plain `@Test` on real time.
