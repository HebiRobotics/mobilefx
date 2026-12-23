# Menus and popups

The menus and lists opened by the stock JavaFX controls to pick from.

Each picture shows iOS and Android, light and dark.

`ChoiceBox`, `ComboBox`, `MenuButton`, `SplitMenuButton` and `ContextMenu` stay the stock controls. On iOS their menus look like UIMenu, with 42 pt rows, 10 pt of space above the first and below the last row, a band between groups and a checkmark before the selected item. On Android they are Material 3's menus, with 48 dp rows, a divider between groups and the selected item in a container color. A `MenuItem` with the style class `title` is a section caption. `Menus.title("Appearance")` creates one. UIMenu has section captions. Material's menu does not.

![Menus and popups](../images/controls/dialogs-and-snackbars--menus.png)

Inside a `MobileRoot`, the menus of a `MenuButton`, a `SplitMenuButton` and a `ChoiceBox`, the list of a `ComboBox` and, in the iOS theme, the calendar of a `DatePicker` are drawn in the scene on the root's menu layer. They stay inside the root and the safe area, and above the keyboard. On iOS they open from the control with UIMenu's spring. On Android they open with Material's vertical expansion. Closing is animated too:

- On Android a menu fades out over 230 ms, and the list of a `ChoiceBox` or a `ComboBox` over 85 ms, as measured on a Galaxy S20.
- On iOS the menu shrinks back toward its control over 100 ms. This is not yet measured against UIMenu.

A row that is a `Menu` opens its submenu in place. The submenu's items replace the rows, under a row that leads back. Moving a finger in a menu scrolls it, and the lift then picks nothing. The menu scrolls like a native scroll view. A flick keeps going after the finger lifts, with the rubber band or the stretch past an end, and touching the moving rows stops them without picking one.

A press outside an open menu or an iOS `DatePicker`'s calendar only closes it. On iOS the same holds for the list of a `ChoiceBox` or a `ComboBox`. On Android a press outside such a list also reaches what is under it, as with Material's exposed dropdown menu. The root's `back()` closes the menu, and so does the shell's.

The `ContextMenu` of a control inside a root is also drawn in the scene. It opens at the point of the long press or right click that requested it. The root detects a long press itself, so the control under the finger does not fire when the finger lifts. To show a `ContextMenu` from app code, call `Menus.show(menu, node, sceneX, sceneY)`. `menu.show(node, screenX, screenY)` still opens a separate window. `Menus.show(menu, node)` places the menu at the node, like the menu of a `MenuButton`. The `onShowing`, `onShown`, `onHiding`, and `onHidden` handlers of the menu run as they would for a window, but `isShowing()` stays false. A text field still shows its edit menu.

Without a root above the control, each of these opens a JavaFX popup window instead, as in a plain desktop app with the stylesheet. So do an app's own `menu.show`, a `DatePicker` with a day cell factory or another chronology, and the controls inside a stock `Dialog`'s window. The theme styles that window, and the library does nothing else with it. JavaFX places it, it opens and closes in one frame, JavaFX handles a touch outside it and a drag inside it, and Escape and `back()` close it. This is meant for the desktop. On a phone the scene's root is a `MobileRoot`.

A `ChoiceBox` gets `DropDownChoiceBoxSkin`. In the scene its menu drops below the box like a combo box's list, where the stock skin covers the box, or opens above the box when there is no room below. A `ComboBox` gets `ScrollingComboBoxSkin`, whose list a finger can scroll without closing it. On iOS the list is a UIMenu as well, 250 pt wide regardless of the box's width, with the checkmark in a column before the rows (`CheckmarkListCellSkin`). On iOS the list and a `ChoiceBox`'s menu both cover the box in the scene. In the upper half of the root they open down from the top of the box's capsule, in the lower half up from its bottom.

On iOS the closed box of both is as wide as its selected item, like UIKit's pop-up button. On Android it is as wide as its widest item, like a Spinner. An app changes this per control with `-mobile-width: selected` or `widest`. A `ChoiceBox` shows its group titles (a `SeparatorMenuItem` whose content has the style class `title`) under the line between the groups, like a menu's section titles. With `-mobile-group-titles: false` its menu leaves the titles out and only the line separates the groups, as in Material's menu. An editable `ComboBox` keeps the width of its widest item on both platforms, and picking from its list puts the caret after the text.

A `MenuButton` and a `SplitMenuButton` get `TouchMenuButtonSkin`, which has the label and the arrow button of the stock skins, without the accelerators and mnemonics of desktop menu items. A `SplitMenuButton` opens its menu from the arrow, and its label stays a button.

On iOS the menu opens on press and keeps tracking the same finger. In the scene it highlights the row the finger slides over and picks the row the finger lifts on. If the finger lifts anywhere else, the menu stays open. On Android the button stays pressed while held and opens the menu when the finger lifts on it. On iOS a `MenuButton`'s menu in the scene covers its button like the lists do, so a tap where the button was picks the row under it. A `SplitMenuButton`'s menu drops below it, as on Android.

On iOS a `MenuButton` is a plain capsule like UIKit's pull-down button, as with AtlantaFX's style class `no-arrow`. The style class `arrow` adds a chevron that marks the menu, and a `SplitMenuButton` always has one. On Android both show Material's caret. An icon-only `MenuButton` takes AtlantaFX's style class `button-icon`. It then has the touch target of an `IconButton` around its icon, 44 pt on iOS and 48 dp on Android, with no arrow on either platform.

An app without a shell handles back itself. The root's `back()` closes what shows on the root, and `MobileTheme.hidePopup(window)` closes a popup window or a stock `Dialog`'s window.
