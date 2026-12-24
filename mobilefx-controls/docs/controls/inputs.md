# Inputs

Inputs let users enter text or set a value. Besides the text fields, these are switches, sliders, joysticks, spinners, segmented controls, and chips.

Each picture shows iOS and Android, light and dark.

## Text fields

_TextField_, _PasswordField_, and _TextArea_ are the JavaFX controls to enter text. They get the look and the touch editing of the platform without any special setup:

```java
var name = new TextField("Ada Lovelace");
name.setPromptText("Name");
```

![Text fields](../images/controls/text-fields--fields.png)

The skin depends on the platform:

- iOS: the fields use `CaretTextFieldSkin` and `CaretTextAreaSkin`. The outline is as thin as in UIKit.
- Android: a text field uses `MaterialTextFieldSkin`, which is the outlined text field of Material 3. The prompt text is the label, and it moves up onto the outline once the field has focus or text.

The software keyboard comes from `mobilefx-host`. A field only gets the focus when a tap lifts, so scrolling a page with a drag that starts on a field does not open the keyboard.

### Caret and selection handles

The caret has the accent color and blinks like on the platform. On the phones it only shows while the keyboard is up for the field, the same as in native apps.

A selection has a handle at both ends. On iOS the handles are the lollipops of UIKit, and on Android they are the teardrops of Material. The handles have the color `-color-primary` of the theme, or of a surrounding container with the style class `dark-scheme` or `light-scheme`. A color that is set on a single field has no effect.

Inside a `MobileRoot` the handles are drawn above the app, so they can be dragged even where they overlap the next field. Without a root there are no handles.

Users can drag a handle past the other one, which moves the selection to the other side. This matches UIKit and the text in Android browsers. With `-mobile-handles-cross: false` on a field, the handle stops one character before the other one, like in the EditText of Android.

### Selecting text

| | iOS | Android |
|---|---|---|
| Rest a finger on the text | moves the caret with the finger | selects the word, or puts the caret in the empty space after the text |
| Rest a finger near the caret | keeps the caret in place, and shows the edit menu when the finger lifts | the same as anywhere else on the text |
| Double tap | selects the word | selects the word |
| Double tap and drag | extends the selection word by word | extends the selection word by word |
| Triple tap | selects the paragraph | selects the paragraph |

In a single-line field the paragraph is the whole text.

A magnifier shows the text under the finger while the finger covers it. On iOS it is the loupe of UIKit, which shows while a finger rests on the text or drags an end of the selection. On Android it shows while a finger drags a handle, or moves over the text after resting on it.

### Edit menu

The edit menu shows actions such as Copy and Paste. On Android it appears together with the handles when the finger lifts. On iOS a tap on the caret also opens the menu, after a short delay that rules out a double tap.

Inside a `MobileRoot` the menu is drawn in the scene. Without a root it is a popup window.

### Password fields

_PasswordField_ shows the last typed character for 1.5 s before masking it, the same as the secure fields in Compose and UIKit. When it does this depends on the platform:

- iOS: always. There is no system setting for it.
- Android: while the system setting "Show passwords" is on.
- Desktop and kiosk mode: off by default. `MobileFx.setShowPasswords(true)` turns it on.

`-mobile-reveal-last-typed: false` turns it off for a field. The property `-mobile-reveal-over-selection` determines whether this includes a character that replaces a selection. It is false on iOS, which matches UIKit.

## OnScreenKeyboard

_OnScreenKeyboard_ is a phone keyboard drawn by JavaFX, for a desktop without a software keyboard. It looks like the iPhone keyboard on iOS and like Gboard on Android, including the pages with digits and symbols.

The control only provides the keys. The app or a host has to handle the text, the focus, and the motion of the keyboard. It shows no keys until `setKeyboardType` sets the type:

```java
var keyboard = new OnScreenKeyboard();
keyboard.setKeyboardType(InputTraits.KeyboardType.NUMBER);
keyboard.setOnType(key -> field.appendText(key));
keyboard.setOnDelete(() -> field.deletePreviousChar());
```

![OnScreenKeyboard](../images/controls/on-screen-keyboard--layout-and-return-key.png)

- `onType`, `onDelete`, `onReturn`, and `onDone` are called when the user presses a key.
- `setReturnKey` sets the type of the return key.
- `setLocale` sets the language of the letters, for example German for a QWERTZ layout.

Most apps don't need to use this control directly, because `mobilefx-host` already has a desktop keyboard that is built on it.

## FormField

_FormField_ is a text field with a label above it and an error message below it. `setProblem` shows the message and marks the field as `:invalid`, and null clears it:

```java
var address = new FormField("Address", "10.0.0.");
address.setProblem("Not an IP address");
```

![FormField](../images/controls/text-fields--form-fields.png)

`getText()` returns the text as typed, or an empty string. JavaFX does not focus the field when a form first shows. The field gets the focus from a tap, from the Next key of the previous field, or from the app.

`onAction` runs when the user presses Return, the same as for a `TextField`.

### Several lines

`FormField.multiline()` creates a field with a `TextArea`. This is why `getField()` returns a `TextInputControl`. The field starts with one row and grows with the text. On Android the label sits on the first line and moves up onto the outline, like in the OutlinedTextField of Compose.

`setMinRows` and `setMaxRows` limit the number of rows, similar to minLines and maxLines in Compose. There is no maximum by default. The minimum wins if it is higher than the maximum, and single-line fields ignore both.

Return adds a new line in a multiline field. To run `onAction` instead, set an action key on the field with `InputTraits.setReturnKey`. This is similar to setting an imeAction in Compose.

## OneTimeCodeField

_OneTimeCodeField_ is a field for a code that was sent by message. It shows one box per digit, similar to the two-factor sign-in of Apple. There are six boxes by default, and `length` changes the number. UIKit and Compose have no component for this.

`onComplete` is called once the last box is filled:

```java
var code = new OneTimeCodeField();
code.setOnComplete(event -> verify(code.getCode()));
```

![OneTimeCodeField](../images/controls/text-fields--one-time-code-000000-is-wrong.png)

`setInvalid(true)` marks a wrong code until the next edit.

The boxes belong to a single text field, so the keyboard, paste, and the edit menu work as usual. New digits always go after the last one, and backspace removes the last digit. A pasted code replaces all digits.

The field uses the keyboard type `InputTraits.KeyboardType.ONE_TIME_CODE`. This shows the number pad, or the full keyboard on an iPad, where the bar has room for the code. The keyboard can offer the code from a message if the host supports it, based on the content type `oneTimeCode` on iOS and the autofill hint `smsOTPCode` on Android. Reading the SMS directly requires Google Play services and is not part of the library.

## Input masks

_InputMasks_ adds separators to the text while the user types, for example for card numbers, IBANs, or national phone numbers. `install` sets a mask on a text field or on the field of a `FormField`:

```java
var card = new FormField("Card number", "");
InputMasks.install(card.getEditor(), InputMasks.card());
InputMasks.install(phone.getEditor(), InputMasks.phone());
```

![Input masks](../images/controls/text-fields--input-masks.png)

`install` keeps the text of the field and also sets a matching keyboard. The masks are regular JavaFX `TextFormatter` objects, and the value of the formatter is the text without separators.

- `card()` adds the spaces of a card number. American Express numbers, which start with 34 or 37, have groups of four, six, and five digits.
- `iban()` adds the spaces of an IBAN.
- `pattern(...)` uses a custom pattern, such as `pattern("(###) ###-####")`.
- `phone()` accepts a phone number from any country.

### Patterns

In a pattern, `#` accepts a digit, `A` accepts a letter, and `*` accepts either of them. Letters are converted to upper case. Any other character is a separator, which appears once the character after it is typed.

Pasted text keeps the characters that fit the pattern. A backspace over a separator deletes the character before the separator.

The keyboard is the number pad if the pattern only accepts digits. Otherwise it is `KeyboardType.CHARACTERS`, which has upper case letters and digits without autocorrect.

### Phone numbers

`phone()` does not use a pattern, because the format depends on the country. It accepts up to 15 digits, a leading `+`, and spaces, dashes, dots, and parentheses wherever the user types them. The field in iOS Contacts works the same way.

The keyboard is the phone pad, and the system can fill in the phone number of the user without changing it. The value of the formatter is the `+` and the digits. It is not validated, so apps that check the number should show the error with `setProblem`.

## SearchBar

_SearchBar_ is a field for a search query, with a magnifying glass at the start and a clear button after the text. It is typically set as the search of a `TopAppBar`:

```java
var search = new SearchBar();
search.setResults(resultsList);
search.getScopes().setAll("All", "Connected", "Offline");
search.textProperty().addListener((obs, old, text) -> filter(text));
search.getEditor().setOnAction(event -> submit(search.getText()));
page.getTopAppBar().setSearch(search);
```

![SearchBar](../images/controls/text-fields--search-bars.png)

- `setResults` sets the node that shows the results. It can be left out if the page filters the content itself.
- `getScopes()` sets the titles of the filters below the field. They show if there are at least two. On iOS they are a segmented control, like the scope bar of UISearchBar. Material has no scope bar, so on Android they are a row of filter chips.
- `getActions()` adds nodes at the end of the field, such as a microphone button.

### While the search is active

The search starts when the user taps on the field or types into it. Focus alone is not enough, because JavaFX focuses the first control of a scene when the window shows. The app can also read and set the state with `expandedProperty()`.

- iOS: the field moves to the top of the screen, and the page moves up with it, like UISearchController in iOS 27. A round close button appears next to the field. The results cover the page once there is text. Without results, the page stays usable below the field.
- Android: the field grows into a view that covers the whole screen, like the SearchBar of Material 3 in Compose. The field is at the top with a back arrow in place of the magnifying glass, and the results are below a divider. The motion follows the scheme in `MobileTheme.AndroidMotion`.

On iOS this only happens for the search of a `TopAppBar`. A search bar inside the content of a page stays in place, only shows the close button, and does not show results or scopes.

Back, Escape, and navigation end the search and keep the text. The close button on iOS also clears the text. Pushing a page from a result ends the search as well, while UIKit keeps it active below the pushed page.

### In a TopAppBar

On Android the field replaces the title, like the AppBarWithSearch in Compose. On iOS the field sits below a medium or large title and scrolls away together with the title. With a small title, iOS does not show the search bar.

## Switch

_Switch_ turns a setting on or off:

```java
var wifi = new Switch();
wifi.setOnAction(event -> setWifi(wifi.isSelected()));
```

![Switch](../images/controls/selection--switches.png)

- iOS: UISwitch at 51x31 pt. The thumb moves with a spring, and a quick second tap reverses it midway.
- Android: the switch of Material 3 at 52x32 dp. The thumb moves with a spring as in Compose, or in 250 ms like MaterialSwitch if the motion scheme is `MobileTheme.AndroidMotion.VIEWS`.

The switch does not show its text, because the row around it typically says what it does. It is a `ToggleButton` with the style class `switch` and uses `SwitchSkin`. Any other `ToggleButton` with this style class looks the same.

## Slider

_Slider_ is the JavaFX control to pick a value by dragging a thumb. It gets the look and behavior of the platform:

- iOS: `CupertinoSliderSkin` matches UISlider. Only the thumb changes the value, so a tap on the track does nothing. The track is tinted from the minimum to the thumb. When the app sets a value, the thumb moves there with a spring.
- Android: `MaterialSliderSkin` matches the slider of Material 3, with a gap around the handle and a dot at the end of the track. A tap on the track jumps to that value. If the motion scheme is `MobileTheme.AndroidMotion.VIEWS`, a slider that snaps to ticks also shows the value in a bubble above the pressed handle.

![Slider](../images/controls/sliders-and-joysticks--continuous-and-discrete.png)

Sliders can also be vertical, with the minimum at the bottom. Dragging the thumb does not scroll the page. This is similar to VerticalSlider in Compose (public since material3 1.5):

```java
var volume = new Slider(0, 100, 40);
volume.setOrientation(Orientation.VERTICAL);
```

To show icons at the ends of a slider, put them next to the slider in an `HBox`. The newer style of the iOS Control Center with icons inside the track is not part of the library.

## RangeSlider

_RangeSlider_ selects the range between a low and a high value, for example a filter from 20 to 80 %. It has a thumb for each value:

```java
var range = new RangeSlider(0, 100, 20, 70);
range.lowProperty().addListener(obs -> filter(range.getLow(), range.getHigh()));
```

![RangeSlider](../images/controls/sliders-and-joysticks--range-slider.png)

- iOS: there is no native range slider, so the control has two UISlider thumbs on one track. The thumbs follow the finger from where it grabbed them.
- Android: the control matches the range slider of Material 3, with handles that get narrower while pressed. A tap moves the closer handle to that point. The value bubble works the same as for a `Slider`.

The low value stays between `min` and the high value, and the high value stays between the low value and `max`. A value that would go past the other one stops there. If both values increase, set the high value first.

`snapToTicks`, `majorTickUnit`, and `blockIncrement` work the same as for a `Slider`.

## Joystick

_Joystick_ is an on-screen stick, for example for driving a robot with a thumb. `x` and `y` go from -1 to 1, and up is positive like on a game controller:

```java
var drive = new Joystick();
var steer = new Joystick();
steer.setAxis(Joystick.Axis.HORIZONTAL);
drive.yProperty().addListener(obs -> robot.setSpeed(drive.getY()));
```

![Joystick](../images/controls/sliders-and-joysticks--both-axes-horizontal-and-large.png)

The thumb follows the finger up to the rim of the base. When the finger lifts, both values immediately go to 0 and the thumb returns to the center with a spring. Under reduced motion it jumps back.

`active` is true while a finger holds the stick, so a robot can use it as a deadman switch. The base and the thumb are highlighted during this time.

- `deadZone` is the area around the center where the values are 0. The default is 10 % of the reach.
- `axis` limits the thumb to horizontal or vertical movement. The base is then shaped like a pill.
- `dynamic` hides the stick until a finger touches the area of the control. The stick appears below the finger and disappears when it lifts.
- `hapticFeedback` plays a tick when the thumb leaves the dead zone and when it reaches the rim. It is on by default.

Several sticks can be used at the same time, because each one follows a specific finger. A drag that starts on a stick never scrolls the page.

The style classes `small` and `large` change the size, and `on-media` draws the stick in white, for example on top of a camera view. No platform has a native joystick. The look is based on the thumbstick of GCVirtualController by Apple, with the colors of Material 3 on Android.

## Spinner

_Spinner_ is the JavaFX control to change a value in steps. It gets `StepperSkin`, which shows the value at the start and both buttons next to each other at the end. A button is disabled if the value can't go any further in that direction.

![Spinner](../images/controls/pickers--spinners.png)

- iOS: the buttons are a UIStepper with minus and plus. A tap changes the value when the finger lifts, and a held button repeats with the delays of UIStepper.
- Android: Material 3 has no stepper, so the spinner is an outlined field with a minus and a plus button, each with a 48 dp touch target. A button changes the value on press and repeats with the `initialDelay` and `repeatDelay` of the spinner.

Users can type the value of an editable spinner. The keyboard only opens when they tap on the value, and not for a tap on the buttons.

If the spinner has integer or double values, it requests a number keyboard and only accepts characters that are valid for the number: digits, one decimal separator for doubles, and a leading minus if the minimum is negative. Other characters in pasted text are dropped. This is done with a `TextFormatter` on the editor. If the app sets a different `TextFormatter`, only the rules of that one apply.

## SegmentedControl

_SegmentedControl_ is a row of choices with the same width, where one choice is selected at a time:

```java
var period = new SegmentedControl("Day", "Week", "Month");
period.setSelectedIndex(1);
period.selectedIndexProperty().addListener(obs -> show(period.getSelectedIndex()));
```

![SegmentedControl](../images/controls/selection--segmented-control.png)

- iOS: UISegmentedControl, a gray track with a raised indicator that moves to the new selection with a spring.
- Android: the outlined segmented buttons of Material 3, with a check before the selected label. The new selection is highlighted immediately.

The segments are `ToggleButton` controls in the `ToggleGroup` of the control. Nothing is selected at first. Once there is a selection, users can change it but not clear it.

With `SelectionMode.MULTIPLE` each segment can be turned on and off separately:

```java
var views = new SegmentedControl("Charts", "3D", "Video");
views.setSelectionMode(SelectionMode.MULTIPLE);
views.getSegments().get(0).setSelected(true);
```

On Android the selected segments show a check, like the multi-choice segmented buttons of Material 3. UISegmentedControl only allows one selection, so on iOS each selected segment is raised separately.

In this mode the app reads the `selectedProperty()` of each segment, and `selectedIndex` is the lowest selected index. The app has to limit the number of selected segments itself if needed.

## Chips

Chips are compact buttons for filters, entered values, and suggestions:

| Chip | Purpose | iOS | Android |
|---|---|---|---|
| `FilterChip` | turns a filter on or off | gray capsule that turns to the tint color while selected | filter chip of Material 3, with a check while selected |
| `InputChip` | an entered value with a close button, such as a recipient or a tag | token like a mail recipient | input chip of Material 3 |
| `AssistChip` | a suggested action with an icon | plain capsule button | outlined assist chip of Material 3, or the suggestion chip if there is no icon |
| `MenuChip` | selects one of several values from a menu | pop-up button with chevrons | filter chip with a drop-down arrow, as in Compose |

![Chips](../images/controls/selection--filter-chips.png)

The code below creates one of each:

```java
var grippers = new FilterChip("Grippers");
grippers.setSelected(true);
var tag = new InputChip("Arm", () -> removeTag("Arm"));
var add = new AssistChip(Icons.ADD, "Add module", this::addModule);
var size = new MenuChip("Any size", new CheckMenuItem("Small"), new CheckMenuItem("Large"));
```

The app has to set the text of a `MenuChip` to the chosen value. The chip shows as selected while one of the `CheckMenuItem` items is selected.

All chips have the style class `chip` for custom styling. The other style classes are `input`, `assist`, and `menu-chip`. On Android the style class `elevated` adds a fill and a shadow, like the elevated chips in Compose. It has no effect on iOS or on an `InputChip`, because Compose has no elevated input chip.

### ChipGroup

_ChipGroup_ uses `FilterChip` controls to pick one of several values, similar to the choice chips of Material. The app adds the chips to a layout, for example a `FlowPane`:

```java
var sizes = new ChipGroup<>(Arrays.asList(null, "Small", "Large"), size -> size == null ? "All" : size);
sizes.valueProperty().subscribe(size -> filter(size));
var row = new FlowPane(8, 8, sizes.getChips().toArray(Node[]::new));
```

The value is null at first, and null can have a separate chip such as "All". A tap on another chip changes the value. A tap on the selected chip does nothing.

iOS has no chips, so native iOS apps typically use a segmented control or a menu instead.
