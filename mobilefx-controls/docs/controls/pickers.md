# Pickers

Wheels, calendars, and a grid of colors to pick a time, a date, or a color.

Each picture shows iOS and Android, light and dark.

## WheelPicker

One column of values on a wheel that a finger spins. After a flick it coasts as far as a UIScrollView would and then snaps onto the nearest row. It looks like UIPickerView's wheel. Android has no wheel of its own, so it shows the same wheel as iOS. The selection changes when the wheel stops, a tap on a row turns the wheel to it, and a `StringConverter` gives the rows their text. The wheel ends at its first and last row unless `setWrapAround(true)` makes it endless. Several wheels side by side make a custom picker.

```java
var hours = new WheelPicker<>(IntStream.range(0, 24).boxed().toList());
hours.setSelectedIndex(9);
hours.selectedIndexProperty().addListener(obs -> setHour(hours.getSelectedItem()));
```

![WheelPicker](../images/controls/pickers--wheel-pickers.png)

## TimePicker

A time of day. On iOS it shows UIDatePicker's wheels. On Android it shows a field that opens Compose Material 3's time picker dialog. On iOS the wheels for the hour, the minute and, on a 12 hour clock, AM or PM sit under one band. On Android the field shows the time, a tap opens `TimePickerDialog` with the clock dial, and OK sets the time. The dial picks the hour first and then switches to the minutes. A tap selects the nearest hour or five minutes, and a drag selects any minute in the step. A 24 hour clock has the hours 12 to 23 on an inner ring. The keyboard button at the bottom left switches to two text fields. The dialog can also be shown on its own.

![TimePicker](../images/controls/date-and-time--the-locale-s-clock.png)

The clock and the order of the wheels follow the format locale unless `setUse24Hour` overrides it. `setMinuteStep` sets the step of the minute wheel and the dial's drag. It must divide 60 and be at most 30. The clock uses the locale's hour cycle where it has one, as in `en-US-u-hc-h23`. That is how the phone's 24 hour setting reaches the app. The hour and minute wheels are endless. AM or PM flips each time the hour wheel passes between 11 and 12, by finger or in a fling, and the value changes with it. The minute wheel turns on its own and does not change the hour. Otherwise the value changes when a wheel stops. The value has no seconds.

```java
var alarm = new TimePicker(LocalTime.of(21, 45));
alarm.setUse24Hour(true);
alarm.setMinuteStep(5);
```

## WheelDatePicker

A date on wheels for the month, the day and the year, in the order of the format locale, like UIDatePicker's wheels on iOS. On Android prefer `DatePicker`, which opens Material 3's date picker. The wheel picker is the compact alternative to a calendar. The wheels list only the months and days between `min` and `max`. A day past the end of the month moves to the month's last day. The value changes when a wheel stops. The month and day wheels are endless as long as they list a whole year and a whole month.

```java
var date = new WheelDatePicker(LocalDate.now());
date.setMin(LocalDate.now().minusMonths(6));
date.setMax(LocalDate.now());
```

![WheelDatePicker](../images/controls/date-and-time--date-wheels.png)

## CalendarView

A month of days to pick a date from. It is one control for both platforms. On iOS it is styled like UICalendarView and the inline UIDatePicker. On Android it is styled like Material 3's date picker. The chevrons and a sideways swipe change the month with a slide, and a tap on the month and year shows wheels for both. Days outside `min` and `max` are disabled. The weeks start on the first day of the format locale's week. The height is the same for every month. On iOS it depends on the width: the calendar has five rows of square cells, and a month with six weeks fits its rows into the same height. It stops growing at a width of 391, as UIKit's does, and a wider one has space on both sides. On Android it always has six rows. On iOS the weekdays are labeled as UIKit does (MON). On Android they are labeled as Material does (M). `-mobile-weekday-style: short-standalone` or `narrow-standalone` changes that per calendar. The action runs when the user picks a day, even the one already picked.

```java
var calendar = new CalendarView(LocalDate.now());
calendar.setMin(LocalDate.now());
calendar.setOnAction(event -> book(calendar.getValue()));
```

![CalendarView](../images/controls/date-and-time--inline-calendar.png)

## DatePicker

A plain `DatePicker` gets `CalendarDatePickerSkin`, which shows a `CalendarView` in its popup instead of the stock calendar. Picking a day closes it. Inside a `MobileRoot` the iOS theme draws the calendar in the scene like a menu. It drops below the field where it fits, otherwise it opens above. It stays clear of the keyboard and of the system bars passed to `SystemServices.setSystemSafeArea`. It keeps its height. If it fits neither below nor above, it opens where there is more room and covers the field. Inside a root the Android theme opens a `DatePickerDialog` instead, which is Material 3's date picker. There a tap on a day only selects it, and OK sets the date. Without a root the calendar shows in a JavaFX popup window, placed by JavaFX.

![DatePicker](../images/controls/date-and-time--date-picker.png)

On iOS the calendar opens below the field where it fits, otherwise above. If it fits neither below nor above, it opens on the side with more room and covers the field. It never shrinks, and it stays clear of the keyboard and the system bars.

On Android the text field requests a keyboard for dates (see `InputTraits.setKeyboardType`). The dialog hides this keyboard when it opens, and the field keeps the focus.

There are a few limits:

- The calendar has no week numbers.
- A `DatePicker` with a day cell factory or another chronology keeps the stock calendar in a popup window, because only the stock calendar supports them.
- Without a `MobileRoot`, the calendar opens in a popup window of JavaFX.

## ColorGridPicker

A color picked from a grid of swatches like UIColorPickerViewController's grid, on both platforms. A row of grays from white to black sits above the hues from dark to light, 12 per row. A thin outline keeps the white and the black swatch visible on a page of the same color. `SWATCHES` lists the colors row by row and `SWATCH_NAMES` what a screen reader says for each. A color that is not a swatch shows no selection.

```java
var color = new ColorGridPicker();
color.setValue(ColorGridPicker.SWATCHES.get(4 * ColorGridPicker.COLUMNS + 2));
color.valueProperty().addListener((obs, old, value) -> paint(value));
```

![ColorGridPicker](../images/controls/pickers--color-grid.png)
