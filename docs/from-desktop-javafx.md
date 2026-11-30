# Coming from desktop JavaFX

MobileFX is JavaFX: the scene graph, properties and bindings, CSS, FXML, the stock controls and the application thread are the ones you know, and views and models of a desktop app carry over. This page lists what is different on a phone, so that the first port holds no surprises.

## What stays the same

- Nodes, layouts, properties, bindings, `ObservableList`, `Task` and `Platform.runLater`.
- The stock controls. `Button`, `TextField`, `ListView`, `ComboBox`, `DatePicker`, `Slider` and the others get the platform's look and touch behavior from the theme without code. [Components](components.md#which-skin-a-stock-control-gets) lists them.
- CSS and FXML. Every MobileFX control has a no-argument constructor and bean properties, so `FXMLLoader` builds them like stock ones.
- The desktop. The same app runs on the desktop JVM with either theme, so most of the port happens before a phone is involved.

## The window

| Desktop | Phone |
|---|---|
| `Application.start(Stage)`, the app builds its `Scene` | `MobileApplication.start(MobileRoot)`. The host owns the one stage and scene, and the app fills the root |
| several stages | one window. A second view is a page of the `Shell`, a sheet or full-screen content of the root |
| the window has a title bar and the app the whole client area | the scene covers the whole screen, under the status bar and the home indicator. A `Shell` keeps its bars and pages clear of them. Content outside a shell pads itself with `MobileFx.safeAreaProperty()` |
| the user resizes the window | the size changes on rotation, in split screen and on a foldable. Lay out for width classes, as `Shell` does with its compact, medium and expanded widths |
| a scene pixel is a pixel times the screen's scale | the same: a scene pixel is a point on iOS and a dp on Android, and JavaFX draws at the screen's scale, 2x to 3x on phones |

## Popups, dialogs and menus

A phone has one surface, so nothing opens in a window of its own.

- Use `SceneDialog` for an `Alert` or `Dialog`. It takes a JavaFX `DialogPane` and reports a `ButtonType`, so the content code stays.
- `ContextMenu`, `MenuButton`, `ChoiceBox`, `ComboBox`, `DatePicker` and `Tooltip` keep their API and show inside the scene by themselves when there is a `MobileRoot` above them. Their `isShowing()` then stays false, and the `onShowing` to `onHidden` handlers still run.
- A `Popup` or `PopupControl` of the app's own becomes an overlay on the root (`MobileRoot.showOverlay`) or a `Popover`.
- There is no `MenuBar`. Actions go into a `TopAppBar`, which moves what does not fit into an overflow menu, or into a `BottomAppBar`.
- `ToolBar`, `SplitPane` and `ColorPicker` are not styled. `TopAppBar` and `BottomAppBar`, `ListDetailPage` and `ColorGrid` take their places.

## Input

- **There is no hover.** A finger is either down or not there, so nothing can depend on a pointer that rests over a node. What a desktop shows on hover needs another place: a tooltip shows on a long press, a row's actions behind a swipe (`SwipeRow`) or in its menu.
- **A right click is a long press.** A control's `ContextMenu` opens on one.
- **Touches arrive as mouse events**, so `setOnAction` and `setOnMouseClicked` keep working. For a tap, a long press or a swipe on an own node use `Gestures`, which also handles a finger that slides off, and `Drag` to follow a finger.
- **Scrolling is the skins' business.** `ScrollPane` and `ListView` scroll with the finger, the platform's fling and its edge effect. Code that moved content from scroll events or dragged a scroll bar's thumb is not needed.
- **The keyboard is on the screen.** It comes up when the user taps a field, not for `requestFocus()`, and it covers the lower part of the scene: a `Shell`'s pages and the sheets move out of its way by themselves. `InputTraits` picks the keys (`NUMBER`, `EMAIL`), the return key and autofill per field. Accelerators and mnemonics have no keys to press.
- **Touch targets are larger.** The themes give controls the platforms' minimum sizes, and rows are taller than a desktop's. A dense desktop form needs fewer fields per screen, not smaller controls.

## Lifecycle

A desktop app runs until the user closes it. A phone app is put into the background all the time and may be ended there without notice.

- `MobileApplication` has `background()`, `foreground()`, `active()` and `inactive()`. Save what must survive in `background()`. `stop()` may never be called on a phone.
- Nothing runs in the background. There is no background service or fetch, iOS suspends the app soon after the user left it, and the app continues when the user comes back.
- Android's back button or gesture arrives at `MobileApplication.back(root)`, which by default closes the topmost overlay or pops a page.
- Files go where the system lets the app write: `MobilePlatform.getSupportDirectory()`, `getCacheDirectory()` and `getDocumentsDirectory()`, not `user.home` or the working directory.

## Styling

- The theme replaces Modena. Modena's variables (`-fx-base`, `-fx-accent`, `-fx-control-inner-background`) do not exist, and a stylesheet written against them needs the color roles instead (`-color-surface`, `-color-primary`). [Theming](theming.md) has the vocabulary.
- Light and dark both exist from the start, and the system switches between them while the app runs. A color written as a number is wrong in one of the two.
- Text follows the system's text size when it has a `TextRole`. A layout must hold at larger text.
- Some CSS that is free on a desktop GPU costs frames on a phone: effects, opacity, clips, corners with different radii. [Performance](performance.md) lists them, and `SlowPaths.assertNone(root)` finds them in a test.

## The image

On a phone the app does not run on a JVM. GraalVM compiles it ahead of time into a native library that contains only what the build could see being used.

- **Reflection, resources and `Class.forName` need metadata.** Controller classes of FXML, a stylesheet or a picture loaded with `getResource`, a class named in a configuration file. The usual way is an annotation, `@Reachable`, on the class that uses them. JavaFX's own metadata and the controls' come with the libraries.
- **No classes are loaded at run time**: no plugins, no scripting engines, no agents.
- **What is missing**: AWT and Swing (and with them `SwingFXUtils` and `ImageIO`), JavaFX's `WebView`, and image formats beyond PNG, JPEG, GIF and BMP. `mobilefx-host` has a `WebView` on the platform's own instead, and `MobilePlatform.openUrl` opens a page in the browser.
- **Locales and languages are chosen at build time.** The image has English (US) unless the build names more.
- **Start and memory are those of a native app**: no warm-up and no JIT, and a serial garbage collector whose pauses fall on the UI thread, so code that runs every frame should not allocate.

Because of the image, test on the desktop JVM for behavior and on a phone for what only the image has: the metadata above, the system's keyboard, fonts and speed.

## Controls that behave differently

- `TableView` and `TreeView` are styled but keep JavaFX's skins: no fling, no edge effect. `TreeTableView` is not styled. A phone rarely has room for a table. A `ListView` of `ListItem`s, with the secondary columns as a subtitle or a value, is the usual form.
- `Spinner` is a stepper with minus and plus, as `UIStepper`.
- `RadioButton` on iOS is a row with a checkmark, as wide as its parent allows.
- `TabPane` is the tabs inside a page. The app's main tabs are the `Shell`'s.
- `Pagination` is styled for iOS only. `Pager` with a `PageIndicator` is the mobile form.
- `Hyperlink` on Android is underlined accent text, since Material has no link.

## A way to port

1. Keep models, services and view models as they are.
2. Replace the main window by a `MobileApplication` with a `Shell`: each top-level view becomes a tab, each drill-down a pushed `Page`.
3. Run on the desktop JVM in the phone-sized window and fix what does not fit the width.
4. Replace `Alert`, `Dialog` and own popups by `SceneDialog`, `BottomSheet` and `ActionSheet`.
5. Replace font sizes by `TextRole`s and color numbers by roles, then check dark and the largest text size.
6. Move what was behind hover and right click.
7. Build an image and check on a phone.
