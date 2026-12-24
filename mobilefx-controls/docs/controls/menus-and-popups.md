# Menus and popups

Menus and lists let users pick an action or a value from a popup, so the choices take no space on the page.

Each picture shows iOS and Android, light and dark.

`ChoiceBox`, `ComboBox`, `MenuButton`, `SplitMenuButton`, and `ContextMenu` get the menus of the platform. On iOS the menus look like UIMenu, and on Android they look like the menus of Material 3:

| | iOS | Android |
|---|---|---|
| Rows | 42 pt, with 10 pt of space above the first and below the last row | 48 dp |
| Between groups | a band | a divider |
| Selected item | a checkmark before the text | a container color |

![Menus and popups](../images/controls/dialogs-and-snackbars--menus.png)

`Menus.createTitle("Appearance")` creates a caption above a section of a menu. It is a `MenuItem` with the style class `title`. UIMenu has the same captions, while the menu of Material does not.

## Menus in the scene

Inside a `MobileRoot`, the menus are drawn in the scene instead of in a separate window. They stay inside the safe area and above the keyboard. This applies to:

- the menus of `MenuButton`, `SplitMenuButton`, and `ChoiceBox`
- the list of a `ComboBox`
- the `ContextMenu` of a control
- the calendar of a `DatePicker` in the iOS theme

### Opening and closing

On iOS a menu opens from the control with the spring of UIMenu, and shrinks back toward the control within 100 ms.

On Android a menu opens and fades out like the DropdownMenu in Compose. If the motion scheme is `MobileTheme.AndroidMotion.VIEWS`, it unfolds vertically, a menu fades out over 230 ms, and the list of a `ChoiceBox` or a `ComboBox` fades out over 85 ms. Both times were measured on a Galaxy S20.

A press outside closes the menu and does nothing else. The exception is the list of a `ChoiceBox` or a `ComboBox` on Android, where the press also reaches the control below, like for the exposed dropdown menu of Material. `back()` on the root or on the shell closes the menu as well.

### Scrolling and submenus

Long menus scroll like a native scroll view, including the fling and the effect past an end. Lifting the finger after scrolling does not pick a row.

A row that is a `Menu` opens the submenu in place. The items of the submenu replace the rows, and a row at the top leads back.

### ContextMenu

_ContextMenu_ is the JavaFX control for a menu with actions for another control. It opens at the point of the right click or, on Android, of the long press. On iOS a long press lifts the control out of the page, and the menu opens next to it. After a long press, the control under the finger does not fire when the finger lifts. Text fields show their edit menu instead.

Apps can also show a `ContextMenu` from code:

- `Menus.show(menu, node, sceneX, sceneY)` shows it at a point in the scene.
- `Menus.show(menu, node)` places it at the node, like the menu of a `MenuButton`.
- `menu.show(node, screenX, screenY)` is the method of JavaFX, which still opens a separate window.

The `onShowing`, `onShown`, `onHiding`, and `onHidden` handlers run the same way for all of them. However, `isShowing()` stays false for a menu in the scene.

## Menus in a window

In some cases JavaFX opens a regular popup window with the style of the theme:

- There is no `MobileRoot` above the control.
- The app calls `menu.show`.
- A `DatePicker` has a day cell factory or a different chronology.
- The control is inside the window of a JavaFX `Dialog`.

JavaFX positions these windows and handles touches. They open and close without an animation. Escape and `back()` of the shell or of a `MobileApplication` close them, but `back()` of the root does not. This is meant for the desktop. On a phone the root of the scene should be a `MobileRoot`.

## ChoiceBox and ComboBox

_ChoiceBox_ and _ComboBox_ are the JavaFX controls to pick one of several values. They use `DropDownChoiceBoxSkin` and `ScrollingComboBoxSkin`. A finger can scroll the list of a `ComboBox` without closing it.

The position depends on the platform:

- iOS: the menu covers the box. It opens down from the top of the box in the upper half of the screen, and up from the bottom of the box in the lower half. The list of a `ComboBox` is always 250 pt wide. The rows use `CheckmarkListCellSkin`, which adds a column for the checkmark.
- Android: the menu opens below the box, or above it if there is no room below.

The width of the closed box is different as well. On iOS it is as wide as the selected item, like the pop-up button of UIKit. On Android it is as wide as the widest item, like a Spinner. Setting `-mobile-sizing-strategy` to `selected` or `widest` changes this for a control.

An editable `ComboBox` is as wide as the widest item on both platforms. Picking an item from the list puts the caret after the text.

A `ChoiceBox` can show titles for groups of items. A title is a `SeparatorMenuItem` with a content that has the style class `title`. `-mobile-group-titles: false` hides the titles and only shows the line between the groups, as in the menu of Material.

## MenuButton and SplitMenuButton

_MenuButton_ is the JavaFX control to open a menu of actions. _SplitMenuButton_ opens the menu from the arrow, and the label is a separate button for the main action. Both use `TouchMenuButtonSkin`, which does not support the accelerators and mnemonics of desktop menu items.

The menu opens differently on the two platforms:

- iOS: the menu opens on press and follows the same finger, so users can slide to a row and lift to pick it. If the finger lifts anywhere else, the menu stays open. The menu of a `MenuButton` covers the button, so another tap at the same position picks the row there. The menu of a `SplitMenuButton` opens below the button.
- Android: the menu opens when the finger lifts on the button.

On iOS a `MenuButton` is a plain capsule, like the pull-down button of UIKit. The style class `arrow` adds a chevron. On Android the button always shows the caret of Material. A `SplitMenuButton` has an arrow on both platforms.

A `MenuButton` that only has an icon should use the style class `button-icon` of AtlantaFX. It then has the touch target of an `IconButton`, which is 44 pt on iOS and 48 dp on Android, and no arrow.

## Apps without a shell

Apps without a shell have to handle the back action themselves. `back()` on the root closes whatever is open on the root. `MobileTheme.hidePopup(window)` closes a popup window or the window of a JavaFX `Dialog`.
