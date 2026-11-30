# Buttons and cards

Buttons, icon buttons and the cards that group content.

Each picture shows iOS and Android, light and dark.

## Button and ToggleButton

Plain `Button` and `ToggleButton` take the theme's touch size and shapes, and AtlantaFX's variants `accent`, `success`, `destructive` and `flat` as style classes. `tonal`, `elevated` and `outlined` are Compose's filled tonal, elevated and outlined buttons on Android, the elevated one with a shadow while the button caches itself, and UIKit's tinted, gray and bordered buttons on iOS. On Android they get `RippleButtonSkin` and `RippleToggleButtonSkin`, which play Android's touch ripple from the touch point, on iOS a press dims them.

![Button and ToggleButton](../images/controls/buttons--button-styles.png)

![Button and ToggleButton](../images/controls/buttons--toggles.png)

The style classes `small` and `large` are one step around the default size, which the platforms name differently:

| Style class | iOS | Android |
|---|---|---|
| `small` | UIButton's small (28 pt) | Compose's ExtraSmall (32 dp) |
| none, the default | UIButton's medium (34 pt) | Compose's Small (40 dp) |
| `large` | UIButton's large (50 pt) | Compose's Medium (56 dp) |

There is no `mini`, `medium` or `extra-large`, and a size class the theme does not know gives the default size.

`CheckBox`, `RadioButton`, `MenuButton`, `SplitMenuButton` and `Hyperlink` are themed the same way, a hyperlink on Android as an underlined text in the accent since Material 3 has no links. On iOS a `RadioButton` gets `CheckmarkRadioButtonSkin` and is a row of a list with a single choice: as wide as its parent lets it, the text at the start and a checkmark at the end of the selected one.

On iOS a `Button`, `ToggleButton`, `CheckBox`, `RadioButton` or `Hyperlink` that the finger slid off keeps its pressed look and still acts when the finger lifts within about 70 pt of it, as a UIControl does, unless a scroll or another gesture took that touch. On Android it lets go at its own edge.

## IconButton

`IconButton` is a 48x48 touch target around a 24x24 icon, for the bars and rows, and a screen reader says the icon's text. It runs its action on a tap and looks the same on both platforms apart from the theme's colors and fonts. An action that takes the button gets it, e.g. to show a sheet from it. `setBadge` puts a badge at the icon's top trailing corner as Compose's BadgedBox, `""` for a dot or a text such as a count, and null takes it away.

```java
var refresh = new IconButton(Icons.REFRESH, this::refresh);
var more = new IconButton(Icons.MORE, button -> actions.show(button));
```

![IconButton](../images/controls/buttons--icon-buttons.png)

## Cards

A `Card` is a `VBox` with the style class `card`: Material 3's filled card on Android and a grouped surface on iOS, both with the medium radius. `Card.Kind.OUTLINED` puts it on the page color with a border, `ELEVATED` raises it with a shadow, as the style classes `outlined` and `elevated` do on any region. While it has a shadow the card caches itself, so that a scrolling page does not draw the shadow again in every frame.

```java
var card = new Card(Card.Kind.ELEVATED, heading, body);
```

![Cards](../images/controls/cards-and-sections--elevated-card.png)

A `CardGrid` puts cards in as many columns as fit, each at least `minColumnWidth` wide (160 by default) as Compose's `GridCells.Adaptive`, so a phone shows two and a tablet more; a single column is narrower only when the grid is. Each card fills its column, and a row is as tall as its tallest card. With an `aspectRatio` all cards take that shape instead, and with the style class `photos` the gaps shrink to the hairline of a photo app. The grid lays out every card, also those out of view, so it suits a few dozen. A photo library needs a virtualized grid, which the library does not have yet.

```java
var products = new CardGrid(arm, gripper, base);
var photos = new CardGrid(thumbnails);
photos.setAspectRatio(1);
photos.getStyleClass().add(Styles.PHOTOS);
```

![Cards](../images/controls/cards-and-sections--card-grid.png)
