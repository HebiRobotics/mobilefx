# Buttons and cards

Buttons start an action or switch an option, and cards group related content on a page.

Each picture shows iOS and Android, light and dark.

## Button and ToggleButton

_Button_ is the JavaFX control to start an action, and _ToggleButton_ turns an option on or off. They get the touch size and shape of the platform from the theme. On iOS a press dims the button. On Android a ripple spreads from the touch point, which is drawn by `RippleButtonSkin` and `RippleToggleButtonSkin`.

![Button and ToggleButton](../images/controls/buttons--button-styles.png)

![ToggleButton](../images/controls/buttons--toggles.png)

The style classes `accent`, `success`, `destructive`, and `flat` are the same as in AtlantaFX. The following style classes match native buttons:

| Style class | iOS | Android |
|---|---|---|
| `tonal` | tinted button in UIKit | filled tonal button in Compose |
| `elevated` | gray button in UIKit | elevated button in Compose |
| `outlined` | bordered button in UIKit | outlined button in Compose |

The style classes `small` and `large` are one step below and above the default size. The platforms use different names for the sizes:

| Style class | iOS | Android |
|---|---|---|
| `small` | small in UIKit (28 pt) | ExtraSmall in Compose (32 dp) |
| none, the default | medium in UIKit (34 pt) | Small in Compose (40 dp) |
| `large` | large in UIKit (50 pt) | Medium in Compose (56 dp) |

There is no `mini`, `medium`, or `extra-large`. Buttons with an unknown size class get the default size.

`CheckBox`, `RadioButton`, `MenuButton`, `SplitMenuButton`, and `Hyperlink` are themed as well. Two of them look different than on the desktop:

- iOS: a `RadioButton` looks like a row in a single-choice list, with the text at the start and a checkmark at the end of the selected row. It is as wide as the parent allows, and uses `CheckmarkRadioButtonSkin`.
- Android: a `Hyperlink` is underlined text in the accent color, because Material 3 has no links.

On iOS buttons stay pressed when the finger slides off, and they still fire if the finger lifts within about 70 pt. This matches UIControl, and applies to `Button`, `ToggleButton`, `CheckBox`, `RadioButton`, and `Hyperlink`. The button does not fire if a scroll or another gesture took over the touch. On Android the press ends as soon as the finger leaves the control.

## IconButton

_IconButton_ is a button for bars and rows that shows a 24x24 icon inside a larger touch target (44 pt on iOS and 48 dp on Android). Screen readers read the text of the icon. The button looks the same on both platforms, except for the colors and fonts of the theme.

The action can have a parameter that receives the button, for example to show a sheet from it:

```java
var refresh = new IconButton(Icons.REFRESH, this::refresh);
var more = new IconButton(Icons.MORE, button -> actions.show(button));
```

![IconButton](../images/controls/buttons--icon-buttons.png)

`setBadge` shows a badge at the top trailing corner of the icon, similar to BadgedBox in Compose. The badge can be a text such as a count, or `""` for a dot. Null removes the badge.

## Cards

_Card_ groups content in a box with a background and rounded corners. It extends `VBox`. By default it is the filled card of Material 3 on Android and a grouped surface on iOS. There are two other kinds:

- `Card.Kind.OUTLINED` has a border and the color of the page.
- `Card.Kind.ELEVATED` has a shadow.

The kind can be passed to the constructor:

```java
var card = new Card(Card.Kind.ELEVATED, heading, body);
```

![Cards](../images/controls/cards-and-sections--elevated-card.png)

The style class `card` turns any other region into a card, together with `outlined` or `elevated` for the other kinds.

### CardGrid

_CardGrid_ puts cards into as many columns as fit, so a phone typically shows two columns and a tablet shows more. Each column is at least `minColumnWidth` wide (160 by default). It is only narrower if the whole grid is narrower than that. This is similar to GridCells.Adaptive in Compose.

The cards fill the width of the column, and the tallest card determines the height of the row. An `aspectRatio` gives all cards the same shape instead. For photos, the style class `photos` shrinks the gaps to thin lines:

```java
var products = new CardGrid(arm, gripper, base);
var photos = new CardGrid(thumbnails);
photos.setAspectRatio(1);
photos.getStyleClass().add(Styles.PHOTOS);
```

![CardGrid](../images/controls/cards-and-sections--card-grid.png)

The grid lays out all cards, including the ones that are out of view, so it is meant for a few dozen cards. A photo library needs a virtualized grid. MobileFX does not have one yet.
