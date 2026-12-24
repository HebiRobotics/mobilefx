# Overlays

Overlays show content on top of the current page. They are used for questions, actions, short messages, and details that do not need a separate page.

Each picture shows iOS and Android, light and dark.

`BottomSheet`, `ActionSheet`, `SceneDialog`, `Popover`, `Snackbar`, `PhotoViewer`, [SideSheet](navigation.md#sidesheet), and [Tip](feedback.md#tip) open and close the same way, similar to `PopupWindow` in JavaFX. Each class has a `show(from)` method, and the interface `Overlay` contains the other methods in this list:

- `show(from)` opens the overlay, and `hide()` closes it.
- `isShowing()` and `showingProperty()` tell whether the overlay is open. The value turns false as soon as the overlay starts to close, even if the animation is still running.
- `onShown` is called once the overlay is open, before the entrance animation ends.
- `onHidden` is called once the overlay is gone, after the exit animation. This happens no matter what closed the overlay.

`BottomSheet`, `SideSheet`, and `Popover` also have `onDismissed`. It is only called when the user closes the overlay by a drag, a tap on the dimmed background (scrim), or back, and it runs right before `onHidden`. This is similar to onDismissRequest in Compose and presentationControllerDidDismiss in UIKit.

There are three types of callbacks:

- The event of a control is an `EventHandler<ActionEvent>` property, such as `onAction`.
- `onShown`, `onHidden`, and `onDismissed` are `Runnable` properties, so they can be set with `() ->`.
- A result is passed to a `Consumer<T>` argument of `show`.

## The node passed to show

`show(from)` takes a node that is already on the screen, such as the shell or the button that was tapped. The overlay needs this node for several things:

- Place: the overlay opens on the [MobileRoot](navigation.md#mobileroot) that contains the node. The position of the node does not matter for most overlays, so passing the shell is fine. However, a `Popover` opens next to the node, and an `ActionSheet` on iOS points at it, so these need the button. A `Page` is not a node, so code inside a page passes `getShell()` or a control of the page.
- Colors: the overlay uses the stylesheets, the accent color, and the light or dark scheme that apply to the node.
- Lifetime: nothing is shown if the node has been removed in the meantime, for example because the page was closed.

A node in a scene without a `MobileRoot` throws an `IllegalStateException`.

## BottomSheet

_BottomSheet_ shows actions, choices, or other content on top of the current page. It slides up from the bottom of the screen and can be dismissed by dragging it down, by tapping on the dimmed background (scrim), or by navigating back.

For most sheets, create a `BottomSheet`. `Shell.showSheet(content)` is a shortcut that shows a plain `Region` in the same kind of sheet, without a title, rows, detents, or `onDismissed`.

The snippet below shows a sheet with two actions and a sheet with a scrolling list:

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

A docked sheet shows together with the page, without a call to `show` and without a scrim. It rests at the smallest detent, which is often a `Detent.height`, and above a floating tab bar if there is one. The page above the sheet still takes taps, and such a tap does not move the sheet.

Users can drag the sheet between the detents but not close it, and `hide()` does not close it either. Actions run immediately because the sheet stays open. The sheet keeps the detent when the page shows again. `setBottomSheet(null)` removes the sheet, which also calls `onHidden`.

### Styling

The style classes, stylesheets, and accent color of a `BottomSheet` apply to the whole sheet. For example, the style class `dark-scheme` makes a single sheet dark.

The surface, the handle, and the footer stay in place while the content scrolls, so they are not part of the content. They are in the scroll pane around it, which also has the style classes of the sheet. The snippet below changes the look of a single sheet:

```css
.bottom-sheet-scroll.my-sheet > .surface { -fx-background-color: -color-surface-container; }
.bottom-sheet-scroll.my-sheet > .handle > .grab { -fx-background-color: -color-primary; }
.bottom-sheet-scroll.my-sheet > .footer { -fx-background-color: -color-surface-container; }
```

A rule for only the content starts with `.bottom-sheet.my-sheet`. A rule with only `.my-sheet` also applies to the scroll pane, which has no round corners. On Android `> .handle` needs the same color as the surface, because it hides the content that scrolls behind it.

## A page in a sheet

`MobileRoot.showSheet(page)` shows a whole page on top of the app, such as the settings. This is similar to a sheet with a NavigationStack in SwiftUI. The page gets a separate `Shell`, so the top app bar, pushed pages, dialogs, and sheets work the same way as in the app:

```java
var root = MobileRoot.of(button);
root.showSheet(settingsPage, this::applySettings);
```

The second argument is optional. It runs once the sheet is gone, after the exit animation.

The form depends on the size of the window:

| Window | iOS | Android |
|---|---|---|
| narrower than 600 px | a sheet up to the status bar | the whole window, as a full-screen dialog |
| at least 600 px wide and 480 px high | a card in the middle, 580 px wide and up to 660 px high | a dialog in the middle, 560 px wide and up to 660 px high |
| lower than 480 px | the whole window | the whole window |

When the window changes, for example on a rotation, the page switches to the other form and keeps the state. `MobileRoot.showFullScreen` covers the whole root in every window instead.

### Closing the page

The top app bar of the page shows a close button as the navigation while the sheet is open. If the app has already set a navigation, it stays, and the page has to close the sheet with `hideSheet(page)`.

Back and Escape first go back in the shell of the sheet, and then close the sheet. A tap on the scrim also closes it. On iOS the sheet can be dragged down when the page is scrolled to the top.

### Orientation and screen

When the sheet opens, it takes over the orientation lock and the keep-screen-on setting of the page below. They stay the same while the sheet is open, unless the page in the sheet sets other values.

## ActionSheet

_ActionSheet_ shows a choice among a few actions that follow from what the user just did. A tap on an action closes the sheet and then runs the action. A tap outside of the sheet or navigating back dismisses it. The snippet below shows two actions for the button that was tapped:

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

_SceneDialog_ shows a message or asks a question that needs an answer before the app goes on. It shows a `DialogPane` over a scrim inside the scene, while `Dialog` and `Alert` in JavaFX open a separate window. Inside the scene the dialog can move like the alert of the platform, and on the phones it stays within the bounds of the app:

```java
SceneDialog.confirm(shell, "Delete arm?", "Its modules stay connected.", this::delete);
```

![SceneDialog](../images/controls/dialogs-and-snackbars--dialogs.png)

The most common dialogs have static methods that show the dialog immediately and return it:

- `alert` shows a message that needs no answer. It uses the given buttons, or OK if there are none.
- `confirm` asks before an action runs.
- `prompt` asks for a text, and `promptPassword` for a password.
- `choose` offers several choices.

For other cases, `new SceneDialog(title, message, buttons...)` creates a dialog like the constructor of `Alert`, and `new SceneDialog(pane)` creates one for a custom `DialogPane`. `show(from, onResult)` then shows the dialog.

A button closes the dialog with the `ButtonType` of the button. Back closes it with the type of the cancel button, or with null if there is none. On Android a tap on the scrim does the same. With `setCancelable(false)`, only the buttons and `hide()` close the dialog.

### Platform differences

- iOS: the alert of UIAlertController in iOS 27, a 320 pt wide card that fades in while it shrinks from 120 %. The buttons are capsules (`CupertinoButtonBarSkin`). Two buttons are side by side with Cancel first, and three or more are stacked with Cancel last.
- Android: the basic dialog of Material 3, which grows from 86 %. The buttons are text buttons (`MaterialButtonBarSkin`), with the dismissing action before the confirming one.

An app can change this by setting an order on the button bar, which takes precedence on both platforms.

While the keyboard is up, the dialog is centered in the space above the keyboard. A card that is taller than this space sits directly on the keyboard and extends past the top of the root, so the buttons stay visible.

### Stock dialogs

An existing `Dialog` or `Alert` can be shown inside the scene with `SceneDialog.show(shell, dialog, result -> ...)`. The pane, the buttons, the result converter, and the filters keep working, and the callback gets the result.

Calling `show()` or `showAndWait()` on the `Dialog` itself still opens a desktop window, which on a phone is a bare panel without a scrim or an animation. There is also a known problem on Android: if such a window is open while the app goes to the background and the phone is rotated, the screen turns black in landscape until the phone is rotated back. `SceneDialog.show` is not affected.

### Blocking progress

`SceneDialog.showProgress(shell, text)` shows a spinner next to a text while the user has to wait. There are no buttons, and back and a tap on the scrim do not close the dialog, so the app has to call `hide()` when the work is done:

```java
var progress = SceneDialog.showProgress(shell, "Updating firmware");
update(() -> progress.hide());
```

This is similar to the deprecated ProgressDialog in Android and to an AlertDialog with a CircularProgressIndicator in Compose. UIKit has no such dialog.

Apps that need a different look, such as a spinner over the whole page without a card, can show a custom overlay with `MobileRoot.showOverlay`. Back does not close that overlay either, and it stays when the content of the root changes.

## Popover

_Popover_ shows content in a bubble that points at the control that opened it. A tap outside or navigating back closes it:

```java
var popover = new Popover(filters);
button.setOnAction(event -> popover.show(button));
```

![Popover](../images/controls/dialogs-and-snackbars--detents-and-popover.png)

The bubble opens below the control where it fits, otherwise above or beside it. The keyboard pushes the bubble up, and content that is taller than the bubble scrolls. The look depends on the platform:

- iOS: the popover of UIPopoverPresentationController, with an arrow
- Android: the surface of a menu without an arrow, because Material 3 has no popover

At the compact width, which includes most phones, both platforms show the content in a bottom sheet instead. UIKit adapts popovers on a phone the same way. An open popover switches between the bubble and the sheet when the width changes, for example when the phone is rotated.

## Snackbar

_Snackbar_ shows a short message about something that just happened, with an optional action. It goes away after 4 seconds, or after the time set with `duration`:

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

_PhotoViewer_ shows photos over the whole screen on a black background, like the Photos apps of both platforms. It supports the usual gestures:

- Pinch or double tap to zoom
- Drag to pan a zoomed photo
- Swipe sideways to get to the next photo
- Swipe down to close
- Tap to show or hide the bars

The snippet below opens the viewer from a grid of thumbnails:

```java
var viewer = new PhotoViewer(photos);
viewer.setBottomBar(actions);
viewer.setThumbnailLookup(grid.getChildren()::get);
viewer.setSelectedIndex(index);
viewer.show(thumbnail);
```

The bars consist of the `topBar`, which has a close button by default, an optional `bottomBar`, such as for share and delete, and the caption from the `captionFactory`.

`thumbnailLookup` returns the thumbnail on the screen for an index. The photo then grows out of the tapped thumbnail, and shrinks into the thumbnail of the current photo when the viewer closes, as in iOS Photos and Google Photos. Without a thumbnail the viewer fades.
