# Coming from desktop JavaFX

MobileFX apps are written with JavaFX. The scene graph, properties and bindings, CSS, FXML, the stock controls, and the application thread work like on the desktop, so most views and models of a desktop app carry over. This page lists what is different on a phone.

## What stays the same

- Nodes, layouts, properties, bindings, `ObservableList`, `Task`, and `Platform.runLater`.
- The stock controls, such as `Button`, `TextField`, `ListView`, `ComboBox`, `DatePicker`, and `Slider`. The theme gives them the look and touch behavior of the platform without any code. [Components](components.md#which-skin-a-stock-control-gets) lists them.
- CSS and FXML. The MobileFX controls have a no-argument constructor and bean properties, so they can be used in an FXML file like a stock control. An exception is `PullToRefresh`, which wraps the scrolling node passed to the constructor.
- The desktop. The same app runs on the desktop JVM with either theme, so most of the port can be done before a phone is involved.

## The window

| Desktop | Phone |
|---|---|
| `Application.start(Stage)`, the app creates a `Scene` | `MobileApplication.start(MobileRoot)`. The host creates the only stage and scene, and the app fills the root |
| several stages | one window. A second view is a page of the `Shell`, a sheet, or full-screen content of the root |
| the window has a title bar, and the app gets the whole client area | the scene covers the whole screen, including the area under the status bar and the home indicator. A `Shell` keeps the bars and pages clear of them. Content outside a shell needs a padding from `MobileFx.safeAreaProperty()` |
| the user resizes the window | the size changes on rotation, in split screen, and on a foldable. Create layouts for width classes, like the compact, medium, and expanded widths of the `Shell` |
| the size of a scene pixel depends on the scale of the screen | the same. A scene pixel is a point on iOS and a dp on Android, and phones have a scale of 2x to 3x |

## Popups, dialogs, and menus

A phone has only one surface, so nothing can open in a separate window.

- Use `SceneDialog` instead of an `Alert` or `Dialog`. A `SceneDialog` takes a JavaFX `DialogPane` and reports a `ButtonType`, so the code for the content stays the same.
- `ContextMenu`, `MenuButton`, `ChoiceBox`, `ComboBox`, `DatePicker`, and `Tooltip` keep their API. Below a _MobileRoot_ they automatically show inside the scene. `isShowing()` of a `ContextMenu` or a `Tooltip` then stays false, but the handlers from `onShowing` to `onHidden` still run. To show a `ContextMenu` from code, call `Menus.show(menu, node)`, because `menu.show(...)` still opens a separate window.
- Replace a custom `Popup` or `PopupControl` with a `Popover` or with an overlay on the root (`MobileRoot.showOverlay`).
- There is no `MenuBar`. Actions go into a `TopAppBar` or a `BottomAppBar`. A `TopAppBar` moves actions that do not fit into an overflow menu.
- `ToolBar`, `SplitPane`, and `ColorPicker` are not styled. Use a `TopAppBar` or `BottomAppBar`, a `ListDetailPage`, and a `ColorGridPicker` instead.

## Input

- **There is no hover.** A finger is either on the screen or not, so nothing can depend on a pointer resting over a node. Anything that shows on hover needs another place. For example, a tooltip shows on a long press, and the actions of a row go behind a swipe (`SwipeRow`) or into a menu.
- **A right click is a long press.** The `ContextMenu` of a control opens on a long press.
- **Touches arrive as mouse events**, so `setOnAction` and `setOnMouseClicked` keep working. Use `Gestures` for a tap, a long press, or a swipe on a custom node. `Gestures` also handles a finger that slides off the node. Use `Drag` to follow a finger.
- **The skins handle scrolling.** `ScrollPane` and `ListView` scroll with the finger, including the fling and the edge effect of the platform. Code that moves content from scroll events or drags the thumb of a scroll bar is no longer needed.
- **The keyboard is on the screen.** The software keyboard opens when the user taps a field, but not for `requestFocus()`. It covers the lower part of the scene, and the pages of a _Shell_ and the sheets automatically move out of the way. `InputTraits` selects the keys (`NUMBER`, `EMAIL`), the return key, and autofill for each field. The software keyboard has no keys for accelerators and mnemonics.
- **Touch targets are larger.** The controls have the minimum sizes of the platforms, and rows are taller than on a desktop. A dense desktop form needs fewer fields per screen rather than smaller controls.

## Lifecycle

A desktop app runs until the user closes it. A phone app regularly goes to the background, and the system may end a background app without notice.

- `MobileApplication` has the callbacks `onBackground()`, `onForeground()`, `onActive()`, and `onInactive()`. Save important state in `onBackground()`, because `stop()` may never be called on a phone.
- Nothing runs in the background, and there is no background service or fetch. iOS suspends the app soon after the user leaves it, and the app continues when the user comes back. On Android the process may keep running, but animations, an `AnimationTimer`, and layout pause until the app is visible again. `Platform.runLater` still runs.
- Animations continue where they stopped. The time in the background does not count for a `Timeline`, a transition, or the `now` of an `AnimationTimer`. Compare `now` only with `MobileFx.animationNanos()`, because `System.nanoTime()` does not stop when the app goes to the background.
- Use `Instant.now()` for a stopwatch or anything else that has to count the time in the background. `System.nanoTime()` stops while the phone sleeps.
- The back button and the back gesture of Android call `MobileApplication.back(root)`. By default this closes the topmost overlay or goes back a page.
- Files go into `MobilePlatform.getSupportDirectory()`, `getCacheDirectory()`, or `getDocumentsDirectory()`, where the system allows the app to write. Do not rely on `user.home` or the working directory.

## Styling

- The theme replaces Modena. The variables of Modena (`-fx-base`, `-fx-accent`, `-fx-control-inner-background`) do not exist, so stylesheets that use them need to switch to the color roles (`-color-surface`, `-color-primary`). [Theming](theming.md) lists the roles.
- Every app has a light and a dark mode, and the system can switch between them while the app runs. A fixed color is typically wrong in one of the two.
- Text with a `TextRole` follows the text size of the system, so a layout also has to work with larger text.
- Some CSS that is free on a desktop GPU costs frames on a phone, such as effects, opacity, clips, and corners with different radii. [Performance](performance.md) lists the slow cases, and `SlowPaths.assertNone(root)` finds them in a test.

## The image

On a phone the app does not run on a JVM. GraalVM compiles it ahead of time (AOT) into a native library, which contains only the code that the build could see being used.

- **Reflection, resources, and `Class.forName` need metadata.** Typical examples are the controller classes of FXML, a stylesheet or a picture loaded with `getResource`, and a class name in a configuration file. The usual way to add the metadata is a `@Reachable` annotation on the class that uses them. The libraries already include the metadata for JavaFX and for the controls.
- **Classes can't be loaded at runtime**, so there are no plugins, scripting engines, or agents.
- **Some modules are missing.** There is no AWT or Swing (including `SwingFXUtils` and `ImageIO`), no JavaFX `WebView`, and no image format other than PNG, JPEG, GIF, and BMP. `mobilefx-host` has a `WebView` that shows the web view of the platform, and `MobilePlatform.openUrl` opens a page in the browser.
- **Locales and languages are chosen at build time.** The image includes only English (US) unless the build adds more.
- **Startup and memory are similar to a native app.** There is no warm-up and no JIT. The serial garbage collector stops the UI thread during a collection, so code that runs every frame should not allocate.

Because of these differences, test the behavior on the desktop JVM, and use a phone for everything that only exists there. This includes the metadata, the keyboard of the system, fonts, and speed.

## Controls that behave differently

- `TableView` and `TreeView` are styled but keep the skins of JavaFX, so they have no fling and no edge effect. `TreeTableView` is not styled. A phone rarely has room for a table, so the usual replacement is a `ListView` of `ListItem`s that show the secondary columns as a subtitle or a value.
- `Spinner` is a stepper with minus and plus buttons, similar to `UIStepper`.
- On iOS, `RadioButton` is a row with a checkmark that is as wide as the parent allows.
- `TabPane` is meant for tabs inside a page. The main tabs of the app belong to the _Shell_.
- `Pagination` is only styled for iOS. Use a `Pager` with a `PageIndicator` instead.
- On Android, `Hyperlink` is underlined text in the accent color, because Material has no link component.

## A way to port

1. Keep models, services, and view models as they are.
2. Replace the main window with a `MobileApplication` and a `Shell`. Each top-level view becomes a tab, and each detail view becomes a pushed `Page`.
3. Run the app on the desktop JVM in the phone-sized window, and fix whatever does not fit the width.
4. Replace `Alert`, `Dialog`, and custom popups with `SceneDialog`, `BottomSheet`, and `ActionSheet`.
5. Replace font sizes with `TextRole`s and fixed colors with color roles. Then check dark mode and the largest text size.
6. Find a new place for everything that needed hover or a right click.
7. Build an image and check it on a phone.
