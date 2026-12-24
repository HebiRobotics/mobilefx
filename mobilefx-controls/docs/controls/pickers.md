# Pickers

Pickers let users select a time, a date, or a color instead of typing it. There are wheels, calendars, and a grid of colors.

Each picture shows iOS and Android, light and dark.

## WheelPicker

_WheelPicker_ shows one column of values on a wheel that can be spun with a finger. It looks like UIPickerView on both platforms, because Material has no wheel:

```java
var hours = new WheelPicker<>(IntStream.range(0, 24).boxed().toList());
hours.setSelectedIndex(9);
hours.selectedIndexProperty().addListener(obs -> setHour(hours.getSelectedItem()));
```

![WheelPicker](../images/controls/pickers--wheel-pickers.png)

After a flick the wheel coasts like UIPickerView on iOS and like NumberPicker on Android, and stops at the nearest row. A tap on a row turns the wheel to that row. The selection changes when the wheel stops.

A `StringConverter` provides the text of the rows. The wheel ends at the first and the last row, unless `setWrapAround(true)` makes it endless. Several wheels side by side can be combined into a custom picker.

## TimePicker

_TimePicker_ picks a time of day without seconds:

```java
var alarm = new TimePicker(LocalTime.of(21, 45));
alarm.setUse24Hour(true);
alarm.setMinuteStep(5);
```

![TimePicker](../images/controls/date-and-time--the-locale-s-clock.png)

The look depends on the platform:

- iOS: the wheels of UIDatePicker for the hour, the minute, and, on a 12-hour clock, AM or PM
- Android: a field with the time. A tap opens the time picker dialog of Compose Material 3 (`TimePickerDialog`), and OK sets the time.

### Clock and minute step

The clock and the order of the wheels follow the format locale, including the hour cycle in locales such as `en-US-u-hc-h23`. The 24-hour setting of the phone reaches the app this way. `setUse24Hour` overrides the clock.

`setMinuteStep` sets the step of the minute wheel and of a drag on the dial. It must divide 60 and be at most 30.

### Wheels on iOS

The value changes when a wheel stops. The hour and minute wheels are endless, and turning the minute wheel does not change the hour. The AM/PM wheel already switches when the hour wheel passes between 11 and 12, but the value still only changes once the hour wheel stops.

### Dialog on Android

The dial picks the hour first and then switches to the minutes. A tap selects the nearest hour or the nearest five minutes, and a drag selects any minute in the step. A 24-hour clock shows the hours 12 to 23 on an inner ring. The keyboard button at the bottom left switches to two text fields.

`TimePickerDialog` can also be shown without a `TimePicker`.

## WheelDatePicker

_WheelDatePicker_ picks a date on wheels for the month, the day, and the year, like the wheels of UIDatePicker on iOS. It is a compact alternative to a calendar. On Android, `DatePicker` is the better choice because it opens the date picker of Material 3:

```java
var date = new WheelDatePicker(LocalDate.now());
date.setMin(LocalDate.now().minusMonths(6));
date.setMax(LocalDate.now());
```

![WheelDatePicker](../images/controls/date-and-time--date-wheels.png)

The wheels are in the order of the format locale and list only the months and days between `min` and `max`. The month and day wheels are endless as long as they list a whole year and a whole month.

The value changes when a wheel stops. If the day does not exist in the selected month, the date moves to the last day of the month.

## CalendarView

_CalendarView_ shows the days of a month to pick a date from:

```java
var calendar = new CalendarView(LocalDate.now());
calendar.setMin(LocalDate.now());
calendar.setOnAction(event -> book(calendar.getValue()));
```

![CalendarView](../images/controls/date-and-time--inline-calendar.png)

The arrows and a sideways swipe change the month. Days outside `min` and `max` are disabled. `onAction` is called when the user picks a day, even if the day was already selected.

The first day of the week follows the format locale. The rest of the look depends on the platform:

| | iOS | Android |
|---|---|---|
| Style | UICalendarView and the inline UIDatePicker | the date picker of Material 3 |
| Tap on the month and year | shows wheels for both | shows a grid of the years |
| Labels of the weekdays | MON | M |
| Rows | five with square cells | six |

Every month has the same height. On iOS the height depends on the width, and a month with six weeks fits into the height of five rows. The calendar stops growing at a width of 391, like in UIKit, and a wider one has space on both sides.

The CSS property `-mobile-weekday-style` (`short-standalone` or `narrow-standalone`) changes the labels of a single calendar.

## DatePicker

_DatePicker_ is the JavaFX control for a date in a field. It gets a skin (`CalendarDatePickerSkin`) that replaces the calendar of JavaFX:

- iOS: a tap on the field opens a `CalendarView` in the scene, and picking a day closes it. The field takes no text, like the compact style of UIDatePicker.
- Android: a tap on the calendar icon opens a `DatePickerDialog`, which is the date picker of Material 3. A tap on the text only focuses the field, so users can type a date. In the dialog, a tap on a day only selects the day, and OK sets the date.

![DatePicker](../images/controls/date-and-time--date-picker.png)

On iOS the calendar opens below the field where it fits, otherwise above. If it fits neither below nor above, it opens on the side with more room and covers the field. It never shrinks, and it stays clear of the keyboard and the system bars.

On Android the text field requests a keyboard for dates (see `InputTraits.setKeyboardType`). The dialog hides this keyboard when it opens, and the field keeps the focus.

There are a few limits:

- The calendar has no week numbers.
- A `DatePicker` with a day cell factory or another chronology keeps the stock calendar in a popup window, because only the stock calendar supports them.
- Without a `MobileRoot`, the calendar opens in a popup window of JavaFX.

## ColorGridPicker

_ColorGridPicker_ picks a color from a grid of swatches. It looks like the grid of UIColorPickerViewController on both platforms:

```java
var color = new ColorGridPicker();
color.setValue(ColorGridPicker.SWATCHES.get(4 * ColorGridPicker.COLUMNS + 2));
color.valueProperty().addListener((obs, old, value) -> paint(value));
```

![ColorGridPicker](../images/controls/pickers--color-grid.png)

Each row has 12 swatches. The first row has the grays from white to black, and the rows below have the hues from dark to light. A thin outline keeps the white and the black swatch visible on a page of the same color.

`SWATCHES` lists the colors row by row, and `SWATCH_NAMES` contains the text that a screen reader reads for each color. If the value is not one of the swatches, no swatch is selected.
