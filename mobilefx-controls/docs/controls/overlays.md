# Overlays

Sheets, dialogs, popovers, snackbars and the photo viewer, which show over the page.

Each picture shows iOS and Android, light and dark.

The seven overlays (`BottomSheet`, `ActionSheet`, `SceneDialog`, `Popover`, `Snackbar`, `SideSheet`, `PhotoViewer`) implement `Overlay`, as JavaFX's `PopupWindow`: `show`, `hide`, `isShowing`, `showingProperty`, `onShown` and `onHidden`. Callbacks follow one rule: a control's event is an `EventHandler<ActionEvent>` property (`onAction`), an overlay's `onShown` and `onHidden` are `Runnable` properties, set with `() ->` as a builder step's `Runnable`, and a result is a `Consumer<T>` passed to `show`.

## BottomSheet

A sheet over the bottom of the screen that `show` brings up over a fading scrim, through the shell above the node where there is one, and that a drag down or back closes. It holds grouped actions with an optional hint, choices with a check on the current one, a message with buttons, or a list in a `scrollArea` that scrolls below a fixed top. `ActionStyle.DESTRUCTIVE` marks an action as destructive and `ActionStyle.DISABLED` grays it out. An action closes the sheet and runs once it has gone. On a docked sheet, which stays, it runs at once.

![BottomSheet](../images/controls/dialogs-and-snackbars--custom-content-in-a-sheet.png)

A sheet shown while another shows stacks on top of it with its own scrim, as UIKit's sheet presented from a sheet and Compose's stacked ModalBottomSheets, and closing it returns to the one below as it was.

On iOS the sheet moves with UIKit's spring. On Android it moves as Compose's ModalBottomSheet with the Standard and Expressive motion schemes: it slides up from the bottom edge on the DefaultSpatial spring, goes back down on FastEffects, and a drag that lets it go flings it away on DefaultSpatial with the finger's speed. With the Views scheme it moves as Views' BottomSheetDialog, whose window rises a little while it fades in.

By default the sheet rests at its whole height, as tall as its content up to most of the screen. `detents(Detent.MEDIUM, Detent.LARGE)` lets it rest at part of its height as well, as the detents of UISheetPresentationController and the partially expanded state of Compose's ModalBottomSheet: about half the screen on iOS, half the sheet and at most half the screen with Compose's motion schemes on Android, BottomSheetBehavior's peek height with the Views scheme. `Detent.height(240)` rests it at a fixed height, as UIKit's custom detent and Compose's peek height, at most the whole sheet, and the sheet orders its detents by the height each has on the screen.

It opens at the smallest, a drag or a fling moves it between them or away from the smallest, and a drag up below the largest moves the sheet before its content scrolls. `selectedDetentProperty()` is where it rests, which the app can set to move it or, before the sheet shows, to open it at another detent. It goes back to null when the sheet closes, so the next show opens it at the smallest again, as Compose's show().

On Android with Compose's schemes back first takes it from the largest down to the medium one. Where Compose's spring overshoots the largest detent the sheet stops at its top, while Compose stretches the sheet over the gap.

`closeAction` adds a close button to the title row and `headerAction` an action such as Done at its trailing end, which moves the close button to the leading end, as an iOS sheet's navigation bar and Material's full-screen dialog have them. `footer` keeps the main buttons at the bottom, above the safe area and the keyboard, while the content scrolls on under them.

```java
new BottomSheet("Arm")
        .section("Actions")
        .action(Icons.REFRESH, "Restart", "takes a few seconds", this::restart)
        .action(Icons.CLOSE, "Remove", null, this::remove, ActionStyle.DESTRUCTIVE)
        .show(shell);

new BottomSheet("Modules").detents(Detent.MEDIUM, Detent.LARGE).scrollArea(modules).show(shell);
```

`page.setBottomSheet(sheet)` docks a standard bottom sheet on a page instead, as Compose's BottomSheetScaffold and UIKit's sheet up to its `largestUndimmedDetentIdentifier`. It shows with the page without a `show` and without a scrim, rests at its smallest detent as a peek, often a `Detent.height`, and a drag moves it between its detents as the modal sheet's does but never away. The content above it takes taps, a tap there leaves the sheet where it is, and `hide()` does not close it. It rests where it was when the page shows again, and `setBottomSheet(null)` takes it off, after which it reports `onHidden`. Over a floating tab bar it rests above the bar.

```java
page.setBottomSheet(new BottomSheet("Nearby modules").detents(Detent.height(96), Detent.MEDIUM, Detent.LARGE));
```

## ActionSheet

A choice among a few actions for what the user just did. On iOS it is UIAlertController's action sheet of iOS 27. `show(button)` presents it from a source as a popover pointing at the button, 240 pt wide and without Cancel, which grows out of the arrow and shrinks back into it while it fades, a tap outside or back dismiss it. A centered one, `setCentered(true)`, shows without a source as the alert's card in the middle of the screen with the title, the message and the actions as stacked capsules, Cancel the last of them, and it zooms in from 120 % and fades as the alert does. Under Reduce Motion both only fade.

![ActionSheet](../images/controls/dialogs-and-snackbars--sheets.png)

On Android both are Material's modal bottom sheet with the actions as rows and no Cancel, the scrim, a drag or back dismiss it instead. A tapped action closes it, then runs.

The actions are the list `getActions()` of `Action`, which `action` adds to. `ActionStyle.DESTRUCTIVE` draws an action red and `ActionStyle.DISABLED` grays it out and ignores its taps, as a disabled UIAlertAction. `ActionSheet.confirm(button, title, message, action, run, styles...)` shows one action from the button that confirms what the user just did, with the arguments of `SceneDialog.confirm`, and returns the `Overlay` it shows.

```java
new ActionSheet("Arm", "3 modules")
        .action("Share", this::share)
        .action("Delete", this::delete, ActionStyle.DESTRUCTIVE)
        .show(button);
```

## SceneDialog

A `DialogPane` over a scrim inside the scene, instead of the window that `Dialog` and `Alert` open, so it moves like the platform's alert and stays within the app's bounds on the phones. On iOS it is UIAlertController's alert of iOS 27, a card 320 pt wide, which fades in while it shrinks from 120 %. On Android it is Material 3's basic dialog, which grows from 86 %, and a tap on the scrim cancels it as well. A button closes it with its `ButtonType`, back with the cancel button's type or null. `setCancelable(false)` leaves only the buttons.

![SceneDialog](../images/controls/dialogs-and-snackbars--dialogs.png)

While the keyboard is up it sits in the middle of what the keyboard leaves of the root. A card taller than that room keeps its height, gives up its margins and ends on the keyboard, so its buttons stay above it and its top is what leaves the root.

`alert`, `confirm`, `prompt` and `choose` show at once and return the dialog, `alert` with the buttons given, OK without any, for a message that needs no answer. The constructors build one without showing it, `new SceneDialog(title, message, buttons...)` as `Alert`'s and `new SceneDialog(pane)` for the app's own `DialogPane`, which `show(from, onResult)` shows.

An app's own `Dialog` or `Alert` shows the same way through `SceneDialog.show(shell, dialog, result -> ...)`, with its pane, buttons, result converter and filters, and gets its result in the callback. Its stock `show()` and `showAndWait()` still open the desktop's window, which on a phone is a bare panel without scrim or motion. On Android a stock `Dialog` that is left open while the app goes to the background and the phone is then rotated leaves a black landscape screen until the phone is rotated back. The adapter is not affected.

On Android every `DialogPane` ends in text buttons with the dismissing action before the confirming one, through `MaterialButtonBarSkin`, unless the app sets the button bar's own order. On iOS its actions are capsules through `CupertinoButtonBarSkin`, two side by side with Cancel first, three or more stacked with Cancel last, with the same exception.

```java
SceneDialog.confirm(shell, "Delete arm?", "Its modules stay connected.", this::delete);
```

## Popover

Content in a bubble that points at the control that opened it, below it where it fits, then above or beside it. On iOS it is UIPopoverPresentationController's popover with its arrow, on Android, where Material 3 has none, a menu's surface without an arrow. At the compact width both show the content in a bottom sheet instead, as UIKit adapts a popover on a phone, and one that shows moves between the bubble and the sheet when the width class crosses compact, e.g. on a rotation. The root's keyboard pushes the bubble up, and content taller than the bubble scrolls in it. A tap outside or back closes it.

```java
var popover = new Popover(filters);
button.setOnAction(event -> popover.show(button));
```

![Popover](../images/controls/dialogs-and-snackbars--detents-and-popover.png)

## Snackbar

A short message about something that just happened, with at most one action, that goes away by itself after 4 s or the time given to `duration`. On Android it is Material's snackbar, a dark bar above the tab bar or the FAB that fades in while it grows. iOS has no snackbar, so it is a light banner like a notification that slides down from under the status bar. A swipe dismisses it and a finger on the bar holds it until it lifts. A new one on the same root waits until the one showing and those before it have gone, as Compose's SnackbarHostState queues them, and back leaves it alone, as Android's does. With the Views scheme on Android it sends the one showing away instead and only the newest waits, as Views' SnackbarManager.

![Snackbar](../images/controls/dialogs-and-snackbars--snackbars.png)

The action is a text button with `actionText` that fires `onAction`, which `action(text, runnable)` sets both of, and `dismissActionVisible` adds Compose's close icon after it. A tapped action closes it, then runs. `show(from, onResult)` also reports once how it went, as Compose's SnackbarResult: `ACTION_PERFORMED` after the action has run, or `DISMISSED` when it timed out, was swiped or hidden, or another one sent it away. It reports as it starts to leave, not after its exit motion, so an undo deletes for good on `DISMISSED` and needs no listener on the snackbar's parent.

```java
new Snackbar("Arm deleted").action("Undo", this::restore).show(shell, result -> {
    if (result == Snackbar.Result.DISMISSED) {
        deleteForGood();
    }
});
```

## PhotoViewer

Photos over the whole screen on a black backdrop, after the Photos apps of both platforms: pinch or double tap to zoom, drag to pan, swipe between the photos and down to close. A tap shows or hides its bars, the `topBar` with a close button by default, an optional `bottomBar` with e.g. share and delete, and the caption of `captionFactory`. Given a `thumbnailLookup` from an index to the thumbnail on the screen, the photo grows out of the tapped thumbnail and shrinks into the one of the photo it closes on, as iOS Photos and Google Photos do, otherwise it fades.

```java
var viewer = new PhotoViewer(photos);
viewer.setBottomBar(actions);
viewer.setThumbnailLookup(grid.getChildren()::get);
viewer.setSelectedIndex(index);
viewer.show(thumbnail);
```
