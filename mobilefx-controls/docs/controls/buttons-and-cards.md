# Buttons and cards

Buttons, icon buttons and the cards that group content.

Each picture shows iOS and Android, light and dark.

## Button and ToggleButton

Plain `Button` and `ToggleButton` get the theme's touch size and shapes. They take AtlantaFX's variants `accent`, `success`, `destructive`, and `flat` as style classes. `tonal`, `elevated`, and `outlined` are Compose's filled tonal, elevated, and outlined buttons on Android. On iOS they are UIKit's tinted, gray, and bordered buttons. On Android they get `RippleButtonSkin` and `RippleToggleButtonSkin`, which play Android's touch ripple from the touch point. On iOS a press dims them.

![Button and ToggleButton](../images/controls/buttons--button-styles.png)

![Button and ToggleButton](../images/controls/buttons--toggles.png)

The style classes `small` and `large` are one step below and above the default size. The platforms name the sizes differently:

| Style class | iOS | Android |
|---|---|---|
| `small` | UIButton's small (28 pt) | Compose's ExtraSmall (32 dp) |
| none, the default | UIButton's medium (34 pt) | Compose's Small (40 dp) |
| `large` | UIButton's large (50 pt) | Compose's Medium (56 dp) |

There is no `mini`, `medium` or `extra-large`. A size class the theme does not know gives the default size.

`CheckBox`, `RadioButton`, `MenuButton`, `SplitMenuButton` and `Hyperlink` are themed the same way. Material 3 has no links, so a hyperlink on Android is underlined text in the accent color. On iOS a `RadioButton` gets `CheckmarkRadioButtonSkin` and looks like a row in a single-choice list. It is as wide as its parent allows, with the text at the start and a checkmark at the end of the selected one.

On iOS a `Button`, `ToggleButton`, `CheckBox`, `RadioButton` or `Hyperlink` stays pressed when the finger slides off it. It still fires if the finger lifts within about 70 pt of it, as a UIControl does, unless a scroll or another gesture took over the touch. On Android the press ends when the finger leaves the control.

## IconButton

`IconButton` is a 48x48 touch target around a 24x24 icon, for bars and rows. A screen reader reads the icon's text. The button runs its action on a tap and looks the same on both platforms apart from the theme's colors and fonts. An action that takes a parameter receives the button, for example to show a sheet from it. `setBadge` puts a badge at the icon's top trailing corner, like Compose's BadgedBox. Pass `""` for a dot, a text such as a count, or null to remove it.

```java
var refresh = new IconButton(Icons.REFRESH, this::refresh);
var more = new IconButton(Icons.MORE, button -> actions.show(button));
```

![IconButton](../images/controls/buttons--icon-buttons.png)

## Cards

A `Card` is a `VBox` with the style class `card`: Material 3's filled card on Android and a grouped surface on iOS, both with the medium radius. `Card.Kind.OUTLINED` puts it on the page color with a border, and `ELEVATED` raises it with a shadow. The style classes `outlined` and `elevated` do the same on any region.

```java
var card = new Card(Card.Kind.ELEVATED, heading, body);
```

![Cards](../images/controls/cards-and-sections--elevated-card.png)

A `CardGrid` puts cards in as many columns as fit, each at least `minColumnWidth` wide (160 by default), like Compose's `GridCells.Adaptive`. A phone shows two columns and a tablet more. A column is only narrower than `minColumnWidth` if the whole grid is. Each card fills its column, and a row is as tall as its tallest card. With an `aspectRatio` all cards take that shape instead. With the style class `photos` the gaps shrink to thin lines, as in a photo app. The grid lays out every card, including those out of view, so it suits a few dozen cards. A photo library needs a virtualized grid, which the library does not have yet.

```java
var products = new CardGrid(arm, gripper, base);
var photos = new CardGrid(thumbnails);
photos.setAspectRatio(1);
photos.getStyleClass().add(Styles.PHOTOS);
```

![Cards](../images/controls/cards-and-sections--card-grid.png)
