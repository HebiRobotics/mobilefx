# Inputs

Text fields and the controls that set a value: switches, sliders, joysticks, spinners, segmented controls and chips.

Each picture shows iOS and Android, light and dark.

## Text fields

Plain `TextField`, `PasswordField` and `TextArea` get the caret in the accent with the platform's blink and the phones' handles at the ends of a selection. On the phones the caret shows and blinks only while the keyboard is up for the field (`MobileTheme.Host.setSystemKeyboardOwner`), as a native field that is not the first responder has none, so a field that keeps the focus with the keyboard down draws nothing at rest.

- On iOS that is `CaretTextFieldSkin` and `CaretTextAreaSkin`, with UIKit's blink and lollipop handles. The field's outline there is a third of a point, which is one device pixel on 3x iPhones and a lighter single pixel on 2x devices (iPads, older iPhones).
- On Android a text field gets `MaterialTextFieldSkin`, Material 3's outlined field whose prompt text is the label that floats onto the outline once the field has focus or text, with Material's blink and teardrop handles.

![Text fields](../images/controls/text-fields--fields.png)

Under a `MobileRoot` the handles of the focused field are drawn on a layer of the root above the app, as the platforms draw theirs in windows of their own, so a finger takes a knob that hangs over the field below. They take the theme's `-color-primary`, or that of the field's `dark-scheme` or `light-scheme` container, not one that is set on a single field. A handle that is dragged past the other one takes the selection to its far side, as in UIKit and in Android's browser text, and with `-mobile-handles-cross: false` on a field it stops one character before the other, as in Android's EditText.

A lens shows the text under the finger there too, larger: UIKit's loupe while a finger rests on the text or drags an end of the selection, Android's magnifier while a finger drags a handle or, after resting on the text, moves over it.

A finger that rests on the text of an iOS field takes the caret along under the loupe, and where it rests near the caret the caret stays and the edit menu comes up when it lifts. On Android it selects the word, or puts the caret on the empty space after the text, and the handles and the toolbar come when it lifts. A double tap selects the word, and a second tap that stays down and drags takes whole words along, up to the one under the finger. A triple tap selects the paragraph, which is all of a single-line field.

The edit menu is drawn on the root's menu layer, above the handles, at UIKit's distances from the line and the handles on iOS, where it fades in and the one after a tap on the caret waits out a double tap. Without a `MobileRoot` it is a popup window. A finger gives a text field or area the focus when it lifts as a tap, so a scroll of the page or of an area that starts on it leaves the keyboard down.

A `PasswordField` shows the character just typed for a second and a half before masking it, as Compose's secure field and UIKit's secure entry do, on Android while the system's Show passwords setting is on and always on iOS, which has no such setting. On iOS a character typed over a selection is masked at once, as UIKit's is (`-mobile-reveal-over-selection`). `-mobile-reveal-last-typed: false` on a field turns the reveal off, and on the desktop and in kiosk mode it is off unless the app turns it on with `MobileFx.setShowPasswords(true)`.

The software keyboard and its input come from `mobilefx-host`.

```java
var name = new TextField("Ada Lovelace");
name.setPromptText("Name");
```

## OnScreenKeyboard

The phone's software keyboard drawn in the scene, for a desktop without one: the iPhone's keyboard on the iOS platform and Gboard's on Android, with their pages of digits and symbols. It is only the keys. It hands what they type to `onType`, `onDelete`, `onReturn` and `onDone` and leaves the text, the focus and its motion to its host, as the desktop keyboard of `mobilefx-host` does. `setKeys` takes the `InputTraits.Keys` of a field, `setReturnKey` the return key, and `setLocale` the language whose letters it shows, e.g. German's QWERTZ.

```java
var keyboard = new OnScreenKeyboard();
keyboard.setKeys(InputTraits.Keys.NUMBER);
keyboard.setOnType(key -> field.appendText(key));
keyboard.setOnDelete(() -> field.deletePreviousChar());
```

![OnScreenKeyboard](../images/controls/on-screen-keyboard--layout-and-return-key.png)

## FormField

A text field with its label above it and a problem below it, e.g. a malformed address. `setProblem` shows the message and marks the field `:invalid`, null clears it. `getText()` is the text as typed, empty for none. The field takes the focus only on a tap, so a form does not open the keyboard when it shows.

![FormField](../images/controls/text-fields--form-fields.png)

`FormField.multiline()` makes one whose field is a `TextArea`, one row tall until its text grows it, without a limit by default, so `getField()` is a `TextInputControl`. `setMinRows` and `setMaxRows` bound its rows as Compose's `minLines` and `maxLines`, the minimum winning over a lower maximum. A single-line field ignores both.

`onAction` runs on Return as a `TextField`'s on every kind of field, and on a multiline one, as Compose's `TextField` with an `imeAction`, only once `InputTraits.setReturnKey` on its field sets an action key. Until then Return is a new line.

On Android it is an outlined field whose label rests on the first line and floats to the outline, as Compose's `OutlinedTextField` with several lines.

```java
var address = new FormField("Address", "10.0.0.");
address.setProblem("Not an IP address");
```

## OneTimeCodeField

A box per digit of a code sent by message, six by default (`length`), as Apple's two-factor sign-in shows them. Neither UIKit nor Compose has one. The boxes show one text field laid over them, so the keyboard, paste and the edit menu work as in any field: a digit goes after the last one wherever the caret was, backspace takes the last one, and a whole code pasted or filled in replaces the digits there.

![OneTimeCodeField](../images/controls/text-fields--one-time-code-000000-is-wrong.png)

It sets `InputTraits.Keys.ONE_TIME_CODE` on its field, the number pad (on the iPad the full keyboard, whose bar has room for the code) with the code that iOS (`textContentType` `oneTimeCode`) and Android (the autofill hint `smsOTPCode`) offer from a message, as far as the platform library's host passes it on. Reading the SMS itself needs Google Play services and is not part of the library. `onComplete` is called once the last box is filled, and `setInvalid(true)` marks a wrong code until the next edit.

```java
var code = new OneTimeCodeField();
code.setOnComplete(event -> verify(code.getCode()));
```

## Input masks

`InputMasks` makes `TextFormatter`s that put a pattern's separators into a field while it is typed in, for card numbers, IBANs or a national form such as `pattern("(###) ###-####")` for one country. In a pattern `#` takes a digit, `A` a letter and `*` either, letters in upper case, and anything else is a separator that shows once a character after it is typed. Pasted text keeps what fits, a backspace over a separator takes the character before it, and the formatter's value is the text without separators.

![Input masks](../images/controls/text-fields--input-masks.png)

`install` sets one on a field, a `FormField`'s too, keeps the text that is there and asks for the number keyboard where the pattern takes digits only, and for `Keys.CHARACTERS` (upper case letters and digits without corrections) where it takes letters. `card()` switches to American Express' groups of four, six and five digits for a number that starts with 34 or 37.

`phone()` has no pattern and takes a number of any country the way the field of iOS Contacts does: digits, a `+` in front, and spaces, dashes, dots and parentheses where they are typed, at most 15 digits. It asks for the phone pad, whose number from the contact card the system offers to fill in and which lands unchanged. Its value is the `+` and the digits, with no validation, so an app that checks the number shows its problem with `setProblem`.

```java
var card = new FormField("Card number", "");
InputMasks.install(card.getField(), InputMasks.card());
InputMasks.install(phone.getField(), InputMasks.phone());
```

## SearchBar

A field for a search query with a magnifying-glass icon in front and a clear button behind the text, which expands into a search view over the `MobileRoot` while the search is active. A tap on the field or typing into it starts the search, the focus alone does not, since JavaFX focuses a scene's first control when its window shows.

![SearchBar](../images/controls/text-fields--search-bars.png)

On Android it is Compose Material 3's SearchBar: the view grows from the bar to the whole screen with the field at the top, a back arrow in place of the magnifying glass, a divider and the results below it, on Compose's motion scheme springs or with Views' timings under the Views scheme. On iOS it is UISearchController with the UISearchBar of iOS 27: the field moves to the top of the bar, the shell's page goes up with it, a round close button labeled Close appears beside the field, and the results show over the page once there is text. Without results the page stays live under the field, for a page that filters itself.

Back, Escape and a navigation end the search and keep the text, the close button also clears it. The app listens to the text, to Enter through the editor's action and to `expandedProperty()`, and may set it itself.

`getScopes()` adds UISearchBar's scope bar from two titles on, a segmented control below the field on iOS and a row of filter chips above the results on Android, where Material has none. `getActions()` takes nodes inside the field's end, e.g. a microphone.

```java
var search = new SearchBar();
search.setResults(resultsList);
search.getScopes().setAll("All", "Connected", "Offline");
search.textProperty().addListener((obs, old, text) -> filter(text));
search.getEditor().setOnAction(event -> submit(search.getText()));
page.getTopAppBar().setSearch(search);
```

In a `TopAppBar` it takes the title's place on Android, as Compose's AppBarWithSearch, and on iOS it sits below the medium or large title as UINavigationItem's stacked search bar, scrolls away with the title and snaps with it at rest. iOS leaves it out below a small title. A result that pushes a page ends the search, where UIKit keeps it active under the pushed page.

## Switch

The on and off state of a setting, a `ToggleButton` with the style class `switch` that `SwitchSkin` draws as a track with a thumb. On iOS it is UISwitch at 51x31 pt, its thumb moves with a spring that a quick second tap turns around midway. On Android it is MaterialSwitch at 52x32 dp, which moves in 250 ms. The text does not show, the row around the switch says what it does. Any `ToggleButton` with the style class looks the same.

```java
var wifi = new Switch();
wifi.setOnAction(event -> setWifi(wifi.isSelected()));
```

![Switch](../images/controls/selection--switches.png)

## Slider

A plain `Slider`. On iOS it gets `CupertinoSliderSkin`, a UISlider where only the thumb moves the value, a tap on the track does nothing, a value set by code springs the thumb there and the track is tinted from its minimum up to the thumb. On Android it gets `MaterialSliderSkin`, Material 3's slider with the active track up to the handle, a gap on either side of it and a stop dot at the end. There a tap on the track jumps the value, and a slider that snaps to its ticks shows the value in a bubble over the pressed handle.

![Slider](../images/controls/sliders-and-joysticks--continuous-and-discrete.png)

Icons at a slider's ends are an `HBox` with the icons beside the slider, as UISlider's value images were only decorative. The newer Control Center form with the icons inside the track is not part of the library. A vertical slider, as Compose's `VerticalSlider` (public from material3 1.5), is a `Slider` with `Orientation.VERTICAL`, which both skins draw with the minimum at the bottom, and a drag of its thumb is the slider's, not the page's scroll.

```java
var volume = new Slider(0, 100, 40);
volume.setOrientation(Orientation.VERTICAL);
```

## RangeSlider

A range between a low and a high value with a thumb for each, e.g. a filter from 20 to 80 %. On Android it is Material 3's range slider, whose handles narrow while pressed, a tap jumps the nearer thumb there and a snapping slider shows the value over the pressed handle. iOS has no range slider and gets two UISlider thumbs on one track, which follow the finger from where it grabbed them. Low stays between min and high and high between low and max, so a value past the other stops there: raise high before low when both move up. `snapToTicks`, `majorTickUnit` and `blockIncrement` work as on `Slider`.

```java
var range = new RangeSlider(0, 100, 20, 70);
range.lowProperty().addListener(obs -> filter(range.getLow(), range.getHigh()));
```

![RangeSlider](../images/controls/sliders-and-joysticks--range-slider.png)

## Joystick

An on-screen stick for driving a robot with a thumb. Neither platform has one in its controls, so it looks like the thumbstick of Apple's `GCVirtualController` on both: a translucent base in a hairline ring, so it also shows on a card, and a thumb disc of half its size, no text, with Material 3's colors on Android. The thumb follows the finger up to the base's rim and springs back to the middle when it lifts, under reduced motion it jumps back. While a finger holds it the base fills a step stronger and the thumb grows a little, and `active` is true, which a robot can take as its deadman.

![Joystick](../images/controls/sliders-and-joysticks--both-axes-horizontal-and-large.png)

`x` and `y` go from -1 to 1, with up positive as on a game controller, and drop to 0 the moment the finger lifts. A dead zone around the middle gives 0 (`deadZone`, 10 % of the reach by default), an axis lock moves the thumb only sideways or only up and down in a pill-shaped base, and a dynamic stick appears where a thumb goes down anywhere in its area and is gone when it lifts. A finger feels a tick where it leaves the dead zone and at the rim, unless `hapticFeedback` is off.

Each stick follows its own finger by its touch point, so two of them work at once, and a drag that starts on one never scrolls the page around it. The style classes `small` and `large` size it, and `on-media` draws it in white for a stick over a camera view.

```java
var drive = new Joystick();
var steer = new Joystick();
steer.setAxis(Joystick.Axis.HORIZONTAL);
drive.yProperty().addListener(obs -> robot.setSpeed(drive.getY()));
```

## Spinner

A plain `Spinner`. It gets `StepperSkin` with the value at the start and both buttons side by side at the end, a button disabled while the value sits at its bound. On iOS that is a UIStepper with minus and plus. Material 3 has no stepper, so on Android it stays an outlined field with its arrow buttons, each a 48 dp target. On iOS a tap steps when the finger lifts and a held button repeats with UIStepper's delays, on Android a button steps at the press and repeats with the spinner's `initialDelay` and `repeatDelay`.

![Spinner](../images/controls/pickers--spinners.png)

An editable spinner types its value on both, with the number keys it sets through `InputTraits.setKeyboard`. The editor of a spinner of integers or doubles keeps what is typed or pasted to the characters of its number, as an Android `EditText` for numbers does on both platforms: digits, for doubles one decimal separator of the format locale, for a negative minimum one minus in front. The other characters of a pasted text are left out. It does so with a `TextFormatter` on the editor that goes with the skin. An editor that has the app's own `TextFormatter` keeps it and its rules. A finger on a button leaves the focus where it is, so the keyboard comes up only for a tap on the value.

## SegmentedControl

A row of mutually exclusive choices of equal width. The segments are `ToggleButton`s in the control's `ToggleGroup`, which keeps one selected once one is. On iOS it is UISegmentedControl, a gray track whose raised indicator springs to the new selection. On Android it is Material 3's outlined segmented buttons, whose tonal indicator jumps as Material's does.

```java
var period = new SegmentedControl("Day", "Week", "Month");
period.setSelectedIndex(1);
period.selectedIndexProperty().addListener(obs -> show(period.getSelectedIndex()));
```

![SegmentedControl](../images/controls/selection--segmented-control.png)

With the selection mode `MULTIPLE` the segments leave the group and each toggles on its own, Material 3's multi-choice segmented buttons with a check in each selected one on Android and on iOS, whose UISegmentedControl picks one only, each selected segment raised on its own. The app reads each segment's `selectedProperty()`, `selectedIndex` is the lowest selected one, and a limit on how many is the app's own.

```java
var views = new SegmentedControl("Charts", "3D", "Video");
views.setSelectionMode(SelectionMode.MULTIPLE);
views.getSegments().get(0).setSelected(true);
```

## Chips

`FilterChip` is a compact on and off filter, a `ToggleButton` with the style class `chip`: Material 3's filter chip on Android with a check in front while selected, a capsule on iOS, gray and in the tint while selected. `InputChip` is an entered value with a close button after the text, e.g. a recipient or a tag, Material 3's input chip on Android and a token like a mail recipient on iOS. `AssistChip` is a suggested action with an icon before the text, Material 3's outlined assist chip on Android and a plain capsule button on iOS. The last two are buttons with the style classes `chip` and `input` or `assist`. Without an icon an `AssistChip` is Material 3's suggestion chip.

![Chips](../images/controls/selection--filter-chips.png)

`MenuChip` is a filter of several values, a `MenuButton` with the style classes `chip` and `menu-chip`: Compose's filter chip with a drop-down arrow on Android, a pop-up capsule button with its chevrons on iOS. The app sets its text to the chosen value, and it shows selected while one of its `CheckMenuItem`s is. The style class `elevated` lifts a chip on Android with a fill and a shadow, as Compose's elevated chips, and changes nothing on iOS. Compose has no elevated input chip, so it has no effect on an `InputChip`.

```java
var grippers = new FilterChip("Grippers");
grippers.setSelected(true);
var tag = new InputChip("Arm", () -> removeTag("Arm"));
var add = new AssistChip(Icons.ADD, "Add module", this::addModule);
var size = new MenuChip("Any size", new CheckMenuItem("Small"), new CheckMenuItem("Large"));
```

A `ChipGroup` picks one of several values with `FilterChip`s, Material's choice chips: at most one chip is on, a tap on another moves the choice there and a tap on the selected one keeps it. On iOS, which has no chips, a `SegmentedControl` or a menu answers the same question. The chips go into the app's own row, e.g. a `FlowPane`, and the value starts as null, which can have a chip of its own such as "All".

```java
var sizes = new ChipGroup<>(Arrays.asList(null, "Small", "Large"), size -> size == null ? "All" : size);
sizes.valueProperty().subscribe(size -> filter(size));
var row = new FlowPane(8, 8, sizes.getChips().toArray(Node[]::new));
```
