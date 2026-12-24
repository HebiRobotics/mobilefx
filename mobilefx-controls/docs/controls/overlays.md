# Overlays

Sheets, dialogs, popovers, snackbars, and the photo viewer, which show over the page.

Each picture shows iOS and Android, light and dark.

The seven overlays (`BottomSheet`, `ActionSheet`, `SceneDialog`, `Popover`, `Snackbar`, `SideSheet`, `PhotoViewer`) implement `Overlay`, modeled on JavaFX's `PopupWindow`: `show`, `hide`, `isShowing`, `showingProperty`, `onShown` and `onHidden`. Callbacks come in three kinds:

- A control's event is an `EventHandler<ActionEvent>` property (`onAction`).
- An overlay's `onShown` and `onHidden` are `Runnable` properties, set with `() ->` like a builder step's `Runnable`.
- A result is a `Consumer<T>` passed to `show`.

`onHidden` runs whenever an overlay closes, whatever closed it. `BottomSheet`, `SideSheet`, and `Popover` also have `onDismissed`. It runs just before `onHidden`, and only when the user closed the overlay by a drag, a tap on the scrim, or back. It matches Compose's `onDismissRequest` and UIKit's `presentationControllerDidDismiss`.

## BottomSheet

A sheet at the bottom of the screen. `show` slides it up over a fading scrim, through the shell above the node if there is one. Dragging it down or back closes it. It holds grouped actions with an optional hint, choices with a check on the current one, a message with buttons, or a list in a `scrollArea` that scrolls below a fixed top. `ActionStyle.DESTRUCTIVE` marks an action as destructive and `ActionStyle.DISABLED` grays it out. An action closes the sheet and runs once the sheet is gone. On a docked sheet, which stays open, it runs immediately.

![BottomSheet](../images/controls/dialogs-and-snackbars--custom-content-in-a-sheet.png)

A sheet shown while another is showing stacks on top of it with its own scrim, like UIKit's sheet presented from a sheet. Compose's ModalBottomSheets stack the same way. Closing it returns to the sheet below, unchanged.

In a window at least 600 px wide and 480 px high, such as an iPad's, the iOS sheet is UIKit's form sheet, a card 580 px wide. With `Detent.CONTENT` or `Detent.LARGE` alone it sits in the middle, as tall as its content or 660 px high. With a choice of detents it sits just above the bottom of the window. In a phone's landscape a sheet with a large detent covers the whole screen, and any other stays at the bottom. The sheet changes its form when the window changes, for example on a rotation. A card that is too tall for the space above the keyboard gets lower and scrolls, where UIKit's would go under the keyboard. On Android it is a bottom sheet in every window.

`setSizing(Sizing.PAGE)` makes it UIKit's page sheet, 936 px wide and up to 770 px high. In a window narrower than 1000 px, such as an iPad's in portrait, the page sheet is as wide as the window. One as tall as its content stays a card in the middle there, 32 px from the sides. The default is `Sizing.FORM`, named after SwiftUI's `presentationSizing`.

On iOS the sheet moves with UIKit's spring. On Android with the Standard and Expressive motion schemes it moves like Compose's ModalBottomSheet. It slides up from the bottom edge on the DefaultSpatial spring and goes back down on FastEffects. A drag that dismisses it flings it away on DefaultSpatial with the finger's speed. With the Views scheme it moves like Views' BottomSheetDialog, whose window rises a little while it fades in.

By default the sheet rests at its full height, as tall as its content up to most of the screen. `detents(Detent.MEDIUM, Detent.LARGE)` also lets it rest at part of its height, like the detents of UISheetPresentationController. Compose's ModalBottomSheet calls this its partially expanded state. The medium detent is:

- about half the screen on iOS,
- half the sheet, at most half the screen, with Compose's motion schemes on Android,
- BottomSheetBehavior's peek height with the Views scheme.

`Detent.height(240)` rests it at a fixed height, at most the full sheet, like UIKit's custom detent. On Android it matches Compose's peek height. The sheet sorts its detents by their height on the screen.

It opens at the smallest detent. A drag or a fling moves it between detents, or closes it from the smallest one. Below the largest detent, a drag up moves the sheet before its content scrolls. `selectedDetentProperty()` is the detent it rests at. The app can set it to move the sheet, or set it before the sheet shows to open it at another detent. It goes back to null when the sheet closes, so the next show opens at the smallest detent again, like Compose's show().

On Android with Compose's schemes, back first moves it from the largest detent down to the medium one. Where Compose's spring overshoots the largest detent, the sheet stops at its top, while Compose stretches the sheet over the gap.

`closeAction` adds a close button to the title row. `headerAction` adds an action such as Done at the row's trailing end and moves the close button to the leading end, as in an iOS sheet's navigation bar. Material's full-screen dialog places them the same way. `footer` keeps the main buttons at the bottom, above the safe area and the keyboard, while the content scrolls under them.

```java
new BottomSheet("Arm")
        .addSection("Actions")
        .addAction(Icons.REFRESH, "Restart", "takes a few seconds", this::restart)
        .addAction(Icons.CLOSE, "Remove", null, this::remove, ActionStyle.DESTRUCTIVE)
        .show(shell);

new BottomSheet("Modules").setDetents(Detent.MEDIUM, Detent.LARGE).addScrollArea(modules).show(shell);
```

![BottomSheet](../images/controls/dialogs-and-snackbars--sheets.png)

### Content

A sheet is put together with the following methods:

- `addAction` adds a row that closes the sheet and runs the action once the sheet is gone. `ActionStyle.DESTRUCTIVE` marks the action as destructive, and `ActionStyle.DISABLED` grays it out.
- `addChoice` adds a row for one of several values, with a check mark on the selected one.
- `addSection`, `addMessage`, and `addButtons` add a heading, a text, and a row of buttons.
- `add` adds any other node.
- `addScrollArea` adds a list that scrolls while the content above it stays in place.
- `setFooter` sets the main buttons at the bottom. They stay above the safe area and the keyboard while the content scrolls behind them.
- `setCloseAction` shows a close button at the end of the title row and sets what runs after the sheet is closed.
- `setHeaderAction` sets an action such as Done at the end of the title row. The close button then moves to the start, as in the navigation bar of an iOS sheet and in the full-screen dialog of Material.

### Several sheets

A sheet can be opened while another one is showing. It goes on top with a separate scrim, and closing it returns to the sheet below. Sheets presented from a sheet in UIKit and ModalBottomSheets in Compose stack the same way.

If the node passed to `show` is inside a [Shell](navigation.md#shell), the shell keeps track of the sheet. `Shell.hideSheets()` then closes it together with all other sheets of the shell.

### Detents

A detent (`BottomSheet.Detent`) is a height where the sheet can rest. By default the sheet is as tall as the content, up to most of the screen. `setDetents(Detent.MEDIUM, Detent.LARGE)` also lets the sheet rest at a part of the height, like the detents of UISheetPresentationController and the partially expanded state of ModalBottomSheet in Compose. The height of `MEDIUM` depends on the platform:

- iOS: about half of the screen
- Android: half of the sheet, but at most half of the screen
- Android with the Views motion scheme: the peek height of BottomSheetBehavior

`Detent.height(240)` is a fixed height, like a custom detent in UIKit and the peek height in Compose. A sheet that is shorter than this height is shown completely. On Android a small sheet at `MEDIUM` can cut off the first row, so use fixed heights there, such as `setDetents(Detent.height(160), Detent.height(320))`.

The order of the detents does not matter, because the sheet sorts them by the height on the screen.

The sheet opens at the smallest detent. Users can drag or fling it to another detent, or close it from the smallest one. Dragging up expands the sheet to the largest detent before the content scrolls.

`selectedDetentProperty()` is the detent where the sheet currently rests. Setting it moves an open sheet, and setting it before `show` opens the sheet at that detent. The value is reset to null when the sheet closes, so the next `show` starts at the smallest detent again.

### Sizes on the iPad

On an iPad the sheet is a card, like the form sheet in UIKit. `setSizing` selects one of two sizes, which are named after presentationSizing in SwiftUI:

- `Sizing.FORM` (default): 580 px wide, like the form sheet in UIKit
- `Sizing.PAGE`: 936 px wide, like the page sheet in UIKit. In a window narrower than 1000 px, such as on an iPad in portrait, the sheet is as wide as the window. If `CONTENT` is the only detent, the sheet stays a card in the middle with a margin of 32 px on each side.

The detents determine the position and the height of the card:

- Only `CONTENT`: in the middle of the window, as tall as the content, but at most 660 px (`FORM`) or 770 px (`PAGE`)
- Only `LARGE`: in the middle of the window, 660 px or 770 px high, or less in a small window
- Any other detents: just above the bottom of the window

These sizes apply to iOS in windows that are at least 600 px wide and 480 px high, and the sheet changes the form when the window changes, for example on a rotation. On a phone in landscape, a sheet with a `LARGE` detent covers the whole screen, and any other sheet stays at the bottom. On Android it is a bottom sheet in every window.

While the keyboard is up, a card that is too tall for the space above the keyboard gets shorter and scrolls. In UIKit such a card would go under the keyboard.

### Platform differences

On iOS the sheet moves with the spring of UIKit. On Android the animation depends on the motion scheme:

- Standard and Expressive: the sheet moves like ModalBottomSheet in Compose. It slides up from the bottom edge with a spring and closes with a faster one. A drag that dismisses the sheet continues with the speed of the finger. Back moves the sheet from the largest detent to the next smaller one before it closes the sheet.
- Views: the sheet moves like BottomSheetDialog in Views, where the window rises a little while it fades in.

There is one difference to Compose. If the spring overshoots the largest detent, the sheet stops at the top, while Compose stretches the sheet over the gap.

### Docked sheets

`page.setBottomSheet(sheet)` docks a sheet at the bottom of a page instead, like BottomSheetScaffold in Compose. On iOS it is like a sheet without a dimmed background, which UIKit calls largestUndimmedDetentIdentifier:

```java
page.setBottomSheet(new BottomSheet("Nearby modules").setDetents(Detent.height(96), Detent.MEDIUM, Detent.LARGE));
```

The style classes, stylesheets, and accent of a `BottomSheet` apply to all of the sheet, so `dark-scheme` makes one sheet dark. Its surface, handle, and footer stay in place in the scroll pane around the content. That pane has the sheet's style classes too, which gives one sheet its own look:

```css
.bottom-sheet-scroll.my-sheet > .surface { -fx-background-color: -color-surface-container; }
.bottom-sheet-scroll.my-sheet > .handle > .grab { -fx-background-color: -color-primary; }
.bottom-sheet-scroll.my-sheet > .footer { -fx-background-color: -color-surface-container; }
```

A rule for the content alone starts with `.bottom-sheet.my-sheet`. One with only `.my-sheet` also applies to the pane, whose corners are not round. On Android, `> .handle` has the color of the surface as well, since it hides the content that scrolls under it.

## A page in a sheet

`MobileRoot.showSheet(page)` shows a whole page over the app, such as its settings, as SwiftUI's sheet with a NavigationStack in it. The page gets a `Shell`, so its top app bar, pushes, dialogs, and sheets work as in the app. The form follows the window:

| Window | iOS | Android |
|---|---|---|
| narrower than 600 px | a sheet up to the status bar | the whole window, as a full-screen dialog |
| at least 600 px wide and 480 px high | a card in the middle, 580 px wide and up to 660 px high | a dialog in the middle, 560 px wide and up to 660 px high |
| lower than 480 px | the whole window | the whole window |

When the window changes, for example on a rotation, the page moves to the other form and keeps its state. A close button is the navigation of the page's top app bar while the sheet shows. An app's own navigation stays, and that page closes the sheet with `hideSheet(page)`. Back and Escape first go back in the sheet's shell, then close the sheet. A tap on the scrim closes it, and so does a drag down on iOS when the page is scrolled to its top. The phone keeps the orientation lock and the screen-on of the page below unless the sheet's page sets its own. It takes both as they are when the sheet opens.

`showSheet(page, onHidden)` runs `onHidden` once the sheet has gone. `MobileRoot.showFullScreen` covers the whole root in every window instead.

```java
var root = MobileRoot.of(button);
root.showSheet(settingsPage, this::applySettings);
```

## ActionSheet

A choice among a few actions for what the user just did. On iOS it is UIAlertController's action sheet of iOS 27. `show(button)` presents it as a popover pointing at the button, 240 pt wide and without Cancel. It grows out of the arrow and shrinks back into it while fading. A tap outside or back dismisses it. With `setCentered(true)` it shows without a source, as the alert's card in the middle of the screen. The card has the title, the message and the actions as stacked capsules, with Cancel last. It zooms in from 120 % and fades, as the alert does. Under Reduce Motion both only fade.

![ActionSheet](../images/controls/dialogs-and-snackbars--sheets.png)

On Android both are Material's modal bottom sheet, with the actions as rows and no Cancel. Tapping the scrim, dragging the sheet down or back dismisses it. A tapped action closes the sheet, then runs.

The actions are the list `getActions()` of `Action`, and `action` adds to it. `ActionStyle.DESTRUCTIVE` draws an action red. `ActionStyle.DISABLED` grays it out and ignores its taps, like a disabled UIAlertAction. `ActionSheet.confirm(button, title, message, action, run, styles...)` shows a single action from the button, to confirm what the user just did. It takes the same arguments as `SceneDialog.confirm` and returns the `Overlay` it shows.

```java
new ActionSheet("Arm", "3 modules")
        .addAction("Share", this::share)
        .addAction("Delete", this::delete, ActionStyle.DESTRUCTIVE)
        .show(button);
```

![ActionSheet](../images/controls/dialogs-and-snackbars--sheets.png)

The look depends on the platform:

- iOS: a popover that points at the button, like the action sheet of UIAlertController in iOS 27. It is 240 pt wide and has no Cancel button. It grows out of the arrow and shrinks back into it while fading.
- iOS with `setCentered(true)`: a card in the middle of the screen with the title, the message, and the actions as stacked capsules, with Cancel last. The card zooms in from 120 % and fades, like an alert.
- Android: the modal bottom sheet of Material, with the actions as rows and without Cancel. It can also be dismissed by dragging it down.

With Reduce Motion both forms on iOS only fade.

`getActions()` is the list of the actions, and `addAction` adds to it. `ActionStyle.DESTRUCTIVE` draws an action in red. `ActionStyle.DISABLED` grays it out and ignores taps, like a disabled UIAlertAction.

`ActionSheet.confirm(button, title, message, action, run, styles...)` asks the user to confirm a single action. On iOS this is an action sheet that points at the button. Material has no action sheet, so on Android it is `SceneDialog.confirm`. The method returns the `Overlay` that was opened.

## SceneDialog

A `DialogPane` over a scrim inside the scene, instead of the window opened by `Dialog` and `Alert`. That way it moves like the platform's alert, and on the phones it stays within the app's bounds. On iOS it is UIAlertController's alert of iOS 27, a 320 pt wide card that fades in while it shrinks from 120 %. On Android it is Material 3's basic dialog, which grows from 86 %, and a tap on the scrim also cancels it. A button closes it with its `ButtonType`, back with the cancel button's type or null. With `setCancelable(false)` only the buttons and the app's `hide()` close it.

![SceneDialog](../images/controls/dialogs-and-snackbars--dialogs.png)

While the keyboard is up, the dialog is centered in the part of the root above the keyboard. A card taller than that space keeps its height and drops its margins. Its bottom sits on the keyboard, so its buttons stay visible, and its top goes past the top of the root.

`alert`, `confirm`, `prompt` and `choose` show the dialog at once and return it. `alert` is for a message that needs no answer and uses the given buttons, or OK if there are none. The constructors build a dialog without showing it: `new SceneDialog(title, message, buttons...)` like `Alert`'s, and `new SceneDialog(pane)` for the app's own `DialogPane`. `show(from, onResult)` then shows it.

An app's own `Dialog` or `Alert` shows the same way through `SceneDialog.show(shell, dialog, result -> ...)`, with its pane, buttons, result converter and filters, and gets its result in the callback. Its stock `show()` and `showAndWait()` still open a desktop window, which on a phone is a bare panel without scrim or motion. On Android, a stock `Dialog` left open while the app goes to the background and the phone is then rotated leaves a black landscape screen until the phone is rotated back. `SceneDialog.show` is not affected.

On Android every `DialogPane` ends in text buttons, with the dismissing action before the confirming one, through `MaterialButtonBarSkin`. On iOS its actions are capsules through `CupertinoButtonBarSkin`: two side by side with Cancel first, three or more stacked with Cancel last. On both platforms an order the app sets on the button bar wins.

```java
SceneDialog.confirm(shell, "Delete arm?", "Its modules stay connected.", this::delete);
```

### Blocking progress

`SceneDialog.showProgress(shell, text)` shows a spinner beside the text, without buttons, for work the user waits for. It matches Android's deprecated ProgressDialog and a Compose AlertDialog with a CircularProgressIndicator. UIKit has no such dialog. Back and a tap on the scrim do not close it. The app closes it with `hide()` when the work is done. For a spinner in the app's own look, for example over the whole page without a card, the app shows its own overlay with `MobileRoot.showOverlay` instead. Back does not close that overlay either, and it stays when the content of the root changes.

```java
var progress = SceneDialog.showProgress(shell, "Updating firmware");
update(() -> progress.hide());
```

## Popover

Content in a bubble that points at the control that opened it. It shows below the control where it fits, otherwise above or beside it. On iOS it is UIPopoverPresentationController's popover with its arrow. On Android, where Material 3 has no popover, it is a menu surface without an arrow. At the compact width both show the content in a bottom sheet instead, as UIKit adapts a popover on a phone. A showing popover switches between bubble and sheet when the width class crosses compact, for example on rotation. The root's keyboard pushes the bubble up, and content taller than the bubble scrolls inside it. A tap outside or back closes it.

```java
var popover = new Popover(filters);
button.setOnAction(event -> popover.show(button));
```

![Popover](../images/controls/dialogs-and-snackbars--detents-and-popover.png)

## Snackbar

A short message about something that just happened, with at most one action. It goes away by itself after 4 s or the time set with `duration`. On Android it is Material's snackbar, a dark bar above the tab bar or the FAB that fades in while it grows. iOS has no snackbar, so it is a light banner like a notification that slides down from under the status bar. A swipe dismisses it, and a finger on the bar keeps it showing until the finger lifts. A new snackbar on the same root waits until the current one and all earlier ones are gone, as Compose's SnackbarHostState queues them. Back does not dismiss it, as on Android. With the Views scheme on Android a new snackbar dismisses the current one instead, and only the newest waits, as in Views' SnackbarManager.

The CSS property `-mobile-side` (`top` or `bottom`) sets the edge. A snackbar takes the stylesheets of the node it is shown from and of that node's parents. A page with its own controls at the bottom can therefore set `.snackbar { -mobile-side: top; }` in its stylesheet. At the top on Android it sits under the page's top app bar, at the bottom on iOS above the tab bar, and the banner slides in from its edge. At the top it keeps the larger of its top and bottom padding from the edge, so an app's own larger top padding replaces Android's 16 px rather than adding to it.

![Snackbar](../images/controls/dialogs-and-snackbars--snackbars.png)

The action is a text button showing `actionText` that fires `onAction`. `action(text, runnable)` sets both. `dismissActionVisible` adds Compose's close icon after it. A tapped action closes the snackbar, then runs. `show(from, onResult)` also reports the outcome once, like Compose's SnackbarResult: `ACTION_PERFORMED` after the action ran, or `DISMISSED` when it timed out, was swiped away or hidden, or was replaced by another one. It reports when it starts to leave, before its exit animation. An undo can therefore delete for good on `DISMISSED` without a listener on the snackbar's parent.

```java
new Snackbar("Arm deleted").setAction("Undo", this::restore).show(shell, result -> {
    if (result == Snackbar.Result.DISMISSED) {
        deleteForGood();
    }
});
```

![Snackbar](../images/controls/dialogs-and-snackbars--snackbars.png)

The look depends on the platform:

- iOS: a light banner like a notification that slides down from below the status bar, because iOS has no snackbar
- Android: the snackbar of Material, a bar in the inverse colors above the tab bar or the floating action button (FAB). It fades in while it grows

A swipe dismisses the snackbar, and back leaves it open, as on Android. A finger on the bar keeps it open, and the time starts over once the finger lifts.

### Action and result

`setAction(text, runnable)` shows a text button and sets both `actionText` and `onAction`. `dismissActionVisible` adds a close icon after it, as in Compose. A tap on the action closes the snackbar and then runs the action.

`show(from, onResult)` also reports once how the snackbar went away, similar to SnackbarResult in Compose:

- `ACTION_PERFORMED`: the user tapped the action. The result is reported after the action has run.
- `DISMISSED`: the snackbar timed out, was swiped away, was hidden, or was replaced by another one.

The result arrives when the snackbar starts to close, before the exit animation. In the example above, the app deletes the arm for good once the user can no longer undo it.

### Several snackbars

A root shows only one snackbar at a time. A new one waits until all earlier ones are gone, like the queue of SnackbarHostState in Compose. With the Views motion scheme on Android, a new snackbar closes the current one instead, and only the newest one waits, like SnackbarManager in Views.

### Position

The CSS property `-mobile-snackbar-side` (`top` or `bottom`) selects the edge. The banner on iOS slides in from that edge. At the top on Android the snackbar sits below the top app bar of the page, and at the bottom on iOS it sits above the tab bar.

A snackbar uses the stylesheets of the node passed to `show` and of the parents of that node. For example, a page with controls at the bottom can move its snackbars with `.snackbar { -mobile-snackbar-side: top; }` in the stylesheet of the page.

A snackbar at the top uses the larger value of the top and the bottom padding as the distance to the edge. On Android the bottom padding is 16 px, so a top padding of 24 px results in a distance of 24 px, and a top padding of 8 px has no effect.

## PhotoViewer

Photos over the whole screen on a black background, modeled on the Photos apps of both platforms. Pinch or double tap to zoom, drag to pan, swipe between photos, and swipe down to close. A tap shows or hides the bars: the `topBar` with a close button by default, an optional `bottomBar`, for example with share and delete, and the caption from `captionFactory`. With a `thumbnailLookup` from an index to the thumbnail on screen, the photo grows out of the tapped thumbnail and shrinks into the thumbnail of the photo it closes on, as iOS Photos and Google Photos do. Without one it fades.

```java
var viewer = new PhotoViewer(photos);
viewer.setBottomBar(actions);
viewer.setThumbnailLookup(grid.getChildren()::get);
viewer.setSelectedIndex(index);
viewer.show(thumbnail);
```
