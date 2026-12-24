# Coming from desktop JavaFX

MobileFX is JavaFX. The scene graph, properties and bindings, CSS, FXML, the stock controls, and the application thread are the ones you already know, so the views and models of a desktop app carry over. This page lists what is different on a phone, so that the first port has no surprises.

## What stays the same

- Nodes, layouts, properties, bindings, `ObservableList`, `Task`, and `Platform.runLater`.
- The stock controls. `Button`, `TextField`, `ListView`, `ComboBox`, `DatePicker`, `Slider`, and the others get the platform's look and touch behavior from the theme without any code. [Components](components.md#which-skin-a-stock-control-gets) lists them.
- CSS and FXML. Every MobileFX control has a no-argument constructor and bean properties, so `FXMLLoader` builds them like stock ones.
- The desktop. The same app runs on the desktop JVM with either theme, so most of the port can happen before a phone is involved.

## The window

| Desktop | Phone |
|---|---|
| `Application.start(Stage)`, the app builds its `Scene` | `MobileApplication.start(MobileRoot)`. The host owns the one stage and scene, and the app fills the root |
| several stages | one window. A second view is a page of the `Shell`, a sheet or full-screen content of the root |
| the window has a title bar, and the app gets the whole client area | the scene covers the whole screen, under the status bar and the home indicator. A `Shell` keeps its bars and pages clear of them. Content outside a shell pads itself with `MobileFx.safeAreaProperty()` |
| the user resizes the window | the size changes on rotation, in split screen and on a foldable. Lay out for width classes, as `Shell` does with its compact, medium and expanded widths |
| a scene pixel is a pixel times the screen's scale | the same: a scene pixel is a point on iOS and a dp on Android, and JavaFX draws at the screen's scale, 2x to 3x on phones |

## Popups, dialogs and menus

A phone has only one surface, so nothing opens in a window of its own.

- Use `SceneDialog` instead of an `Alert` or `Dialog`. It takes a JavaFX `DialogPane` and reports a `ButtonType`, so the code for the content stays the same.
- `ContextMenu`, `MenuButton`, `ChoiceBox`, `ComboBox`, `DatePicker`, and `Tooltip` keep their API. When there is a _MobileRoot_ above them, they show inside the scene by themselves. Their `isShowing()` then stays false, but the handlers from `onShowing` to `onHidden` still run.
- The app's own `Popup` or `PopupControl` becomes an overlay on the root (`MobileRoot.showOverlay`) or a `Popover`.
- There is no `MenuBar`. Actions go into a `TopAppBar` or into a `BottomAppBar`. A `TopAppBar` moves whatever does not fit into an overflow menu.
- `ToolBar`, `SplitPane`, and `ColorPicker` are not styled. Instead, `TopAppBar` and `BottomAppBar`, `ListDetailPage`, and `ColorGridPicker` take their places.

## Input

- **There is no hover.** A finger is either on the screen or not, so nothing can depend on a pointer resting over a node. Whatever a desktop shows on hover needs another place. For example, a tooltip shows on a long press, and a row's actions go behind a swipe (`SwipeRow`) or into its menu.
- **A right click is a long press.** A control's `ContextMenu` opens on a long press.
- **Touches arrive as mouse events**, so `setOnAction` and `setOnMouseClicked` keep working. For a tap, a long press, or a swipe on your own node, use `Gestures`. It also handles a finger that slides off. Use `Drag` to follow a finger.
- **Scrolling is handled by the skins.** `ScrollPane` and `ListView` scroll with the finger, with the platform's fling and its edge effect. Code that moved content from scroll events or dragged a scroll bar's thumb is no longer needed.
- **The keyboard is on the screen.** It comes up when the user taps a field, but not for `requestFocus()`. It covers the lower part of the scene, and the pages of a _Shell_ and the sheets move out of its way by themselves. `InputTraits` picks the keys (`NUMBER`, `EMAIL`), the return key, and autofill for each field. Accelerators and mnemonics have no keys to press.
- **Touch targets are larger.** The themes give controls the minimum sizes of the platforms, and rows are taller than on a desktop. A dense desktop form needs fewer fields per screen, not smaller controls.

## Lifecycle

A desktop app runs until the user closes it. A phone app is put into the background all the time, and the system may end a background app without notice.

- `MobileApplication` has `onBackground()`, `onForeground()`, `onActive()`, and `onInactive()`. Save what must survive in `onBackground()`. `stop()` may never be called on a phone.
- Nothing runs in the background. There is no background service or fetch. iOS suspends the app soon after the user leaves it, and the app continues when the user comes back. On Android the process may keep running, but animations, an `AnimationTimer`, and layout pause until the app is visible again. `Platform.runLater` still runs.
- Animations continue where they stopped. The time in the background does not count for a `Timeline`, a transition, or the `now` of an `AnimationTimer`. Compare `now` with `MobileFx.animationNanos()`. `System.nanoTime()` does not stop when the app goes into the background. For a stopwatch or anything else that has to count the time in the background, use `Instant.now()`. `System.nanoTime()` stops while the phone sleeps.
- Android's back button or back gesture arrives at `MobileApplication.back(root)`, which by default closes the topmost overlay or pops a page.
- Files go where the system lets the app write, which is `MobilePlatform.getSupportDirectory()`, `getCacheDirectory()`, and `getDocumentsDirectory()`. They do not go into `user.home` or the working directory.

## Styling

- The theme replaces Modena. Modena's variables (`-fx-base`, `-fx-accent`, `-fx-control-inner-background`) do not exist, so a stylesheet written against them needs to use the color roles instead (`-color-surface`, `-color-primary`). [Theming](theming.md) has the vocabulary.
- Light and dark modes both exist from the start, and the system switches between them while the app runs. A color written as a number is wrong in one of the two.
- Text follows the system's text size when it has a `TextRole`, so a layout must still work with larger text.
- Some CSS that is free on a desktop GPU costs frames on a phone, such as effects, opacity, clips, and corners with different radii. [Performance](performance.md) lists them, and `SlowPaths.assertNone(root)` finds them in a test.

## The image

On a phone the app does not run on a JVM. Instead, GraalVM compiles it ahead of time into a native library. The library contains only the code the build could see being used.

- **Reflection, resources, and `Class.forName` need metadata.** This affects, for example, the controller classes of FXML, a stylesheet or a picture loaded with `getResource`, and a class named in a configuration file. The usual way to add the metadata is the `@Reachable` annotation on the class that uses them. The metadata for JavaFX itself and for the controls comes with the libraries.
- **No classes are loaded at run time**, so there are no plugins, no scripting engines, and no agents.
- **Missing** are AWT and Swing (and with them `SwingFXUtils` and `ImageIO`), JavaFX's `WebView`, and image formats beyond PNG, JPEG, GIF, and BMP. Instead, `mobilefx-host` has a `WebView` built on the platform's own web view, and `MobilePlatform.openUrl` opens a page in the browser.
- **Locales and languages are chosen at build time.** The image includes only English (US) unless the build adds more.
- **Startup and memory are those of a native app.** There is no warm-up and no JIT. The garbage collector is the serial one, and its pauses stop the UI thread, so code that runs every frame should not allocate.

Because of these differences, test the behavior on the desktop JVM, and test on a phone for what only the image has, such as the metadata above, the system's keyboard, fonts, and speed.

## Controls that behave differently

- `TableView` and `TreeView` are styled but keep JavaFX's skins, so they have no fling and no edge effect. `TreeTableView` is not styled. A phone rarely has room for a table anyway. The usual form is a `ListView` of `ListItem`s, with the secondary columns shown as a subtitle or a value.
- `Spinner` is a stepper with minus and plus buttons, like `UIStepper`.
- On iOS, `RadioButton` is a row with a checkmark, as wide as its parent allows.
- `TabPane` provides the tabs inside a page. The app's main tabs belong to the _Shell_.
- `Pagination` is styled for iOS only. The mobile form is a `Pager` with a `PageIndicator`.
- On Android, `Hyperlink` is underlined accent text, because Material has no link component.

## A way to port

1. Keep models, services and view models as they are.
2. Replace the main window with a `MobileApplication` and a `Shell`. Each top-level view becomes a tab, and each drill-down becomes a pushed `Page`.
3. Run the app on the desktop JVM in the phone-sized window and fix whatever does not fit the width.
4. Replace `Alert`, `Dialog`, and your own popups with `SceneDialog`, `BottomSheet`, and `ActionSheet`.
5. Replace font sizes with `TextRole`s and color numbers with color roles, then check dark mode and the largest text size.
6. Move whatever was behind hover and right click.
7. Build an image and check it on a phone.
