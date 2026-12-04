# Inputs

Text fields and the controls that set a value: switches, sliders, joysticks, spinners, segmented controls and chips.

Each picture shows iOS and Android, light and dark.

## Text fields

Plain `TextField`, `PasswordField` and `TextArea` get a caret in the accent color with the platform's blink, and the phones' handles at the ends of a selection. On the phones the caret shows and blinks only while the keyboard is up for the field (`MobileTheme.Host.setSystemKeyboardOwner`). A focused field with the keyboard down shows no caret, like a native field that is not the first responder.

- On iOS they get `CaretTextFieldSkin` and `CaretTextAreaSkin`, with UIKit's blink and lollipop handles. The field's outline is a third of a point, which is one device pixel on 3x iPhones and a lighter single pixel on 2x devices (iPads, older iPhones).
- On Android a text field gets `MaterialTextFieldSkin`, Material 3's outlined field with Material's blink and teardrop handles. Its prompt text is the label, which floats onto the outline once the field has focus or text.

![Text fields](../images/controls/text-fields--fields.png)

Inside a `MobileRoot` the handles of the focused field are drawn on a layer of the root above the app, as the platforms draw theirs in separate windows. That way a handle can be dragged even where it overlaps the next field. They use the theme's `-color-primary`, or the color of the `dark-scheme` or `light-scheme` container around the field, but not a color set on a single field. Dragging a handle past the other one moves the selection to the other side, as in UIKit and in Android's browser text. With `-mobile-handles-cross: false` on a field it stops one character before the other handle, as in Android's EditText.

A magnifier also shows the text under the finger, enlarged. On iOS it is UIKit's loupe, shown while a finger rests on the text or drags an end of the selection. On Android it is the magnifier, shown while a finger drags a handle, or moves over the text after resting on it.

On iOS, resting a finger on the text shows the loupe and moves the caret with the finger. Resting near the caret leaves the caret in place and shows the edit menu when the finger lifts. On Android a resting finger selects the word, or puts the caret in the empty space after the text, and the handles and the toolbar appear when it lifts. A double tap selects the word. If the second tap stays down and drags, the selection extends word by word up to the word under the finger. A triple tap selects the paragraph, which is all of a single-line field.

The edit menu is drawn on the root's menu layer, above the handles. On iOS it sits at UIKit's distances from the line and the handles and fades in. After a tap on the caret it waits until a double tap is ruled out. Without a `MobileRoot` it is a popup window. A text field or area gets the focus only when a tap lifts, so scrolling the page or the area with a drag that starts on it does not bring up the keyboard.

A `PasswordField` shows the character just typed for a second and a half before masking it, as Compose's secure field does. UIKit's secure entry does the same. On Android it does so while the system's Show passwords setting is on. On iOS, which has no such setting, it always does. On iOS a character typed over a selection is masked at once, as in UIKit (`-mobile-reveal-over-selection`). `-mobile-reveal-last-typed: false` on a field turns the reveal off. On the desktop and in kiosk mode it is off unless the app turns it on with `MobileFx.setShowPasswords(true)`.

The software keyboard and its input come from `mobilefx-host`.

```java
var name = new TextField("Ada Lovelace");
name.setPromptText("Name");
```

## OnScreenKeyboard

A phone's software keyboard drawn in the scene, for a desktop without one. It shows the iPhone's keyboard on the iOS platform and Gboard on Android, with their pages of digits and symbols. It only provides the keys. It passes what they type to `onType`, `onDelete`, `onReturn` and `onDone`, and its host handles the text, the focus and the keyboard's motion, as the desktop keyboard of `mobilefx-host` does. `setKeys` takes the `InputTraits.Keys` of a field, `setReturnKey` the return key, and `setLocale` the language whose letters it shows, for example German's QWERTZ.

```java
var keyboard = new OnScreenKeyboard();
keyboard.setKeys(InputTraits.Keys.NUMBER);
keyboard.setOnType(key -> field.appendText(key));
keyboard.setOnDelete(() -> field.deletePreviousChar());
```

![OnScreenKeyboard](../images/controls/on-screen-keyboard--layout-and-return-key.png)

## FormField

A text field with a label above it and an error message below it, for example for a malformed address. `setProblem` shows the message and marks the field `:invalid`, and null clears it. `getText()` is the text as typed, or empty. The field gets the focus only on a tap, so a form does not open the keyboard when it shows.

![FormField](../images/controls/text-fields--form-fields.png)

`FormField.multiline()` creates one whose field is a `TextArea`. That is why `getField()` returns a `TextInputControl`. A multiline field is one row tall and grows with its text, without a limit by default. `setMinRows` and `setMaxRows` limit its rows like Compose's `minLines` and `maxLines`. If the minimum is higher than the maximum, the minimum wins. A single-line field ignores both.

`onAction` runs on Return, like a `TextField`'s. On a multiline field it only runs once `InputTraits.setReturnKey` sets an action key on its field, like Compose's `TextField` with an `imeAction`. Until then Return adds a new line.

On Android a multiline field is an outlined field whose label sits on the first line and floats to the outline, like Compose's `OutlinedTextField` with several lines.

```java
var address = new FormField("Address", "10.0.0.");
address.setProblem("Not an IP address");
```

## OneTimeCodeField

One box per digit of a code sent by message, six by default (`length`), as in Apple's two-factor sign-in. Neither UIKit nor Compose has one. A single text field lies over the boxes, so the keyboard, paste, and the edit menu work as in any field. A digit is added after the last one, wherever the caret was. Backspace removes the last digit. A whole code pasted or filled in replaces the digits.

![OneTimeCodeField](../images/controls/text-fields--one-time-code-000000-is-wrong.png)

It sets `InputTraits.Keys.ONE_TIME_CODE` on its field. That shows the number pad (on the iPad the full keyboard, whose bar has room for the code). The keyboard offers the code from a message on iOS (`textContentType` `oneTimeCode`) and Android (the autofill hint `smsOTPCode`), if the host supports it. Reading the SMS itself needs Google Play services and is not part of the library. `onComplete` is called once the last box is filled, and `setInvalid(true)` marks a wrong code until the next edit.

```java
var code = new OneTimeCodeField();
code.setOnComplete(event -> verify(code.getCode()));
```

## Input masks

`InputMasks` creates `TextFormatter`s that insert a pattern's separators while the user types, for card numbers, IBANs or a national format such as `pattern("(###) ###-####")`. In a pattern `#` accepts a digit, `A` a letter and `*` either, with letters in upper case. Any other character is a separator, which shows once a character after it is typed. Pasted text keeps what fits. A backspace over a separator deletes the character before it. The formatter's value is the text without separators.

![Input masks](../images/controls/text-fields--input-masks.png)

`install` sets a mask on a field, including a `FormField`'s, and keeps the text the field already has. It requests the number keyboard where the pattern accepts only digits, and `Keys.CHARACTERS` (upper case letters and digits without corrections) where it accepts letters. `card()` switches to American Express' groups of four, six, and five digits for a number starting with 34 or 37.

`phone()` has no pattern and accepts a number from any country, as the field in iOS Contacts does: digits, a leading `+`, and spaces, dashes, dots, and parentheses where the user types them, up to 15 digits. It requests the phone pad. The system offers to fill in the number from the user's contact card, and that number is used as is. The formatter's value is the `+` and the digits, without validation. An app that checks the number shows the error with `setProblem`.

```java
var card = new FormField("Card number", "");
InputMasks.install(card.getField(), InputMasks.card());
InputMasks.install(phone.getField(), InputMasks.phone());
```

## SearchBar

A field for a search query with a magnifying-glass icon in front and a clear button after the text. While the search is active it expands into a search view over the `MobileRoot`. A tap on the field or typing into it starts the search. Focus alone does not, since JavaFX focuses a scene's first control when its window shows.

![SearchBar](../images/controls/text-fields--search-bars.png)

On Android it is Compose Material 3's SearchBar. The view grows from the bar to the whole screen, with the field at the top, a back arrow instead of the magnifying glass, and a divider with the results below. It moves on Compose's motion scheme springs, or with Views' timings under the Views scheme. On iOS it is UISearchController with the UISearchBar of iOS 27. The field moves to the top of the bar and the shell's page moves up with it. A round close button labeled Close appears beside the field, and the results show over the page once there is text. Without results the page stays usable under the field, for a page that filters itself.

Back, Escape and navigation end the search and keep the text. The close button also clears it. The app listens to the text, to Enter through the editor's action, and to `expandedProperty()`, which it can also set.

With two or more titles, `getScopes()` adds UISearchBar's scope bar. On iOS it is a segmented control below the field. Material has no scope bar, so on Android it is a row of filter chips above the results. `getActions()` takes nodes for the end of the field, such as a microphone.

```java
var search = new SearchBar();
search.setResults(resultsList);
search.getScopes().setAll("All", "Connected", "Offline");
search.textProperty().addListener((obs, old, text) -> filter(text));
search.getEditor().setOnAction(event -> submit(search.getText()));
page.getTopAppBar().setSearch(search);
```

In a `TopAppBar` on Android it replaces the title, like Compose's AppBarWithSearch. On iOS it sits below the medium or large title, like UINavigationItem's stacked search bar. It scrolls away with the title and snaps with it when scrolling stops. With a small title iOS leaves it out. A result that pushes a page ends the search, while UIKit keeps it active under the pushed page.

## Switch

The on and off state of a setting. It is a `ToggleButton` with the style class `switch`, drawn by `SwitchSkin` as a track with a thumb. On iOS it is UISwitch at 51x31 pt. Its thumb moves with a spring, and a quick second tap reverses it midway. On Android it is MaterialSwitch at 52x32 dp, which moves in 250 ms. The text does not show, since the row around the switch says what it does. Any `ToggleButton` with the style class looks the same.

```java
var wifi = new Switch();
wifi.setOnAction(event -> setWifi(wifi.isSelected()));
```

![Switch](../images/controls/selection--switches.png)

## Slider

A plain `Slider`. On iOS it gets `CupertinoSliderSkin`, a UISlider. Only the thumb changes the value, and a tap on the track does nothing. A value set by code moves the thumb with a spring. The track is tinted from its minimum up to the thumb. On Android it gets `MaterialSliderSkin`, Material 3's slider with the active track up to the handle, a gap on either side of the handle and a stop dot at the end. A tap on the track jumps to that value. A slider that snaps to its ticks shows the value in a bubble over the pressed handle.

![Slider](../images/controls/sliders-and-joysticks--continuous-and-discrete.png)

For icons at a slider's ends, put the icons beside the slider in an `HBox`. The newer Control Center style with the icons inside the track is not part of the library. A vertical slider, like Compose's `VerticalSlider` (public from material3 1.5), is a `Slider` with `Orientation.VERTICAL`. Both skins draw it with the minimum at the bottom. Dragging its thumb moves the slider and does not scroll the page.

```java
var volume = new Slider(0, 100, 40);
volume.setOrientation(Orientation.VERTICAL);
```

## RangeSlider

A range between a low and a high value with a thumb for each, for example a filter from 20 to 80 %. On Android it is Material 3's range slider, whose handles narrow while pressed. A tap moves the nearer thumb to that point, and a snapping slider shows the value over the pressed handle. iOS has no range slider, so it gets two UISlider thumbs on one track. They follow the finger from where it grabbed them. Low stays between min and high, and high between low and max. A value set past the other value stops at that value, so raise high before low when both move up. `snapToTicks`, `majorTickUnit` and `blockIncrement` work as on `Slider`.

```java
var range = new RangeSlider(0, 100, 20, 70);
range.lowProperty().addListener(obs -> filter(range.getLow(), range.getHigh()));
```

![RangeSlider](../images/controls/sliders-and-joysticks--range-slider.png)

## Joystick

An on-screen stick for driving a robot with a thumb. Neither platform has one, so on both it looks like the thumbstick of Apple's `GCVirtualController`, with Material 3's colors on Android. It has a translucent base in a thin ring, so it also shows on a card, and a thumb disc half the base's size, with no text. The thumb follows the finger up to the base's rim and returns to the center with a spring when the finger lifts. Under reduced motion it jumps back. While a finger holds it, the base fill gets a step stronger, the thumb grows a little, and `active` is true. A robot can use `active` as its deadman switch.

![Joystick](../images/controls/sliders-and-joysticks--both-axes-horizontal-and-large.png)

`x` and `y` go from -1 to 1, with up positive as on a game controller, and drop to 0 as soon as the finger lifts. A dead zone around the center gives 0 (`deadZone`, 10 % of the reach by default). An axis lock moves the thumb only sideways or only up and down, in a pill-shaped base. A dynamic stick appears wherever a thumb touches down in its area and disappears when it lifts. A haptic tick marks leaving the dead zone and reaching the rim, unless `hapticFeedback` is off.

Each stick tracks its own finger by its touch point, so two sticks work at once. A drag that starts on a stick never scrolls the page around it. The style classes `small` and `large` size it, and `on-media` draws it in white for a stick over a camera view.

```java
var drive = new Joystick();
var steer = new Joystick();
steer.setAxis(Joystick.Axis.HORIZONTAL);
drive.yProperty().addListener(obs -> robot.setSpeed(drive.getY()));
```

## Spinner

A plain `Spinner`. It gets `StepperSkin`, with the value at the start and both buttons side by side at the end. A button is disabled while the value is at its bound. On iOS the buttons are a UIStepper with minus and plus. Material 3 has no stepper, so on Android it stays an outlined field with its arrow buttons, each a 48 dp target. On iOS a tap steps when the finger lifts, and a held button repeats with UIStepper's delays. On Android a button steps on press and repeats with the spinner's `initialDelay` and `repeatDelay`.

![Spinner](../images/controls/pickers--spinners.png)

On both platforms the value of an editable spinner can be typed, with the number keys it requests through `InputTraits.setKeyboard`. For a spinner of integers or doubles, the editor only accepts characters valid for its number, as an Android `EditText` for numbers does, on both platforms. That means digits, for doubles one decimal separator of the format locale, and for a negative minimum one leading minus. Other characters in pasted text are dropped. The skin does this with a `TextFormatter` on the editor. An editor with the app's own `TextFormatter` keeps it and its rules. A finger on a button does not move the focus, so the keyboard comes up only for a tap on the value.

## SegmentedControl

A row of mutually exclusive choices of equal width. The segments are `ToggleButton`s in the control's `ToggleGroup`, which keeps one segment selected after the first selection. On iOS it is UISegmentedControl, a gray track whose raised indicator moves to the new selection with a spring. On Android it is Material 3's outlined segmented buttons, whose tonal indicator jumps, as in Material.

```java
var period = new SegmentedControl("Day", "Week", "Month");
period.setSelectedIndex(1);
period.selectedIndexProperty().addListener(obs -> show(period.getSelectedIndex()));
```

![SegmentedControl](../images/controls/selection--segmented-control.png)

With the selection mode `MULTIPLE` the segments leave the group and each toggles on its own. On Android they are Material 3's multi-choice segmented buttons, with a check in each selected one. UISegmentedControl only allows one selection, so on iOS each selected segment is raised separately. The app reads each segment's `selectedProperty()`, and `selectedIndex` is the lowest selected one. Limiting how many can be selected is up to the app.

```java
var views = new SegmentedControl("Charts", "3D", "Video");
views.setSelectionMode(SelectionMode.MULTIPLE);
views.getSegments().get(0).setSelected(true);
```

## Chips

`FilterChip` is a compact on and off filter, a `ToggleButton` with the style class `chip`. On Android it is Material 3's filter chip, with a check in front while selected. On iOS it is a gray capsule that turns to the tint color while selected. `InputChip` is an entered value with a close button after the text, such as a recipient or a tag. On Android it is Material 3's input chip. On iOS it is a token like a mail recipient. `AssistChip` is a suggested action with an icon before the text. On Android it is Material 3's outlined assist chip. On iOS it is a plain capsule button. The last two are buttons with the style classes `chip` and `input` or `assist`. Without an icon an `AssistChip` is Material 3's suggestion chip.

![Chips](../images/controls/selection--filter-chips.png)

`MenuChip` filters by one of several values. It is a `MenuButton` with the style classes `chip` and `menu-chip`. On Android it is Compose's filter chip with a drop-down arrow. On iOS it is a pop-up capsule button with its chevrons. The app sets its text to the chosen value. It shows as selected while one of its `CheckMenuItem`s is selected. On Android the style class `elevated` lifts a chip with a fill and a shadow, like Compose's elevated chips. On iOS the class changes nothing. Compose has no elevated input chip, so the class has no effect on an `InputChip`.

```java
var grippers = new FilterChip("Grippers");
grippers.setSelected(true);
var tag = new InputChip("Arm", () -> removeTag("Arm"));
var add = new AssistChip(Icons.ADD, "Add module", this::addModule);
var size = new MenuChip("Any size", new CheckMenuItem("Small"), new CheckMenuItem("Large"));
```

A `ChipGroup` picks one of several values with `FilterChip`s, like Material's choice chips. At most one chip is on. A tap on another chip moves the choice to that chip, and a tap on the selected chip keeps it. iOS has no chips, so on iOS a `SegmentedControl` or a menu is the usual choice. The app puts the chips into its own row, for example a `FlowPane`. The value starts as null, and null can have its own chip, such as "All".

```java
var sizes = new ChipGroup<>(Arrays.asList(null, "Small", "Large"), size -> size == null ? "All" : size);
sizes.valueProperty().subscribe(size -> filter(size));
var row = new FlowPane(8, 8, sizes.getChips().toArray(Node[]::new));
```
