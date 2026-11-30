# Pickers

Wheels, calendars and a grid of colors to pick a time, a date or a color.

Each picture shows iOS and Android, light and dark.

## WheelPicker

One column of values on a wheel that a finger spins, which keeps going for the distance UIScrollView's deceleration would cover and then springs onto the nearest row. It is UIPickerView's drum, and Android, which has no wheel of its own, shows the same drum as a borrowed iOS idiom. The selection changes when the wheel comes to rest, a tap on a row turns to it, and a `StringConverter` gives the rows their text. The wheel ends at its first and last row unless `setWrapAround(true)` makes it endless. Several side by side make a picker of their own.

```java
var hours = new WheelPicker<>(IntStream.range(0, 24).boxed().toList());
hours.setSelectedIndex(9);
hours.selectedIndexProperty().addListener(obs -> setHour(hours.getSelectedItem()));
```

![WheelPicker](../images/controls/pickers--wheel-pickers.png)

## TimePicker

A time of day, as UIDatePicker's wheels on iOS and as a field that opens Compose Material 3's time picker dialog on Android. On iOS the wheels for the hour, the minute and, on a 12 hour clock, AM or PM lie under one band. On Android the field shows the time, a tap opens `TimePickerDialog` with the clock dial, and OK takes the time. The dial picks the hour first and then turns to the minutes, a tap goes to the nearest hour or five minutes and a drag to any minute in the step, and a 24 hour clock has the hours 12 to 23 on an inner ring. The keyboard button bottom left switches to two text fields, and the dialog can also be shown by itself.

![TimePicker](../images/controls/date-and-time--the-locale-s-clock.png)

The clock and the order of the wheels follow the format locale unless `setUse24Hour` says otherwise, and `setMinuteStep` gives the minute wheel and the dial's drag steps that divide 60, up to 30. The clock is the locale's hour cycle where it has one, as in `en-US-u-hc-h23`, which is how the phone's 24 hour setting arrives. The hour and minute wheels are endless. AM or PM changes each time a finger or a fling takes the hour wheel between 11 and 12, and the value with it, the minutes turn by themselves. Otherwise the value changes when a wheel comes to rest, and it has no seconds.

```java
var alarm = new TimePicker(LocalTime.of(21, 45));
alarm.setUse24Hour(true);
alarm.setMinuteStep(5);
```

## WheelDatePicker

A date on wheels for the month, the day and the year, in the order of the format locale, the iOS form of UIDatePicker's wheels. On Android prefer `DatePicker`, which opens Material 3's date picker. It is the compact alternative to a calendar. The wheels list only the months and days between `min` and `max`, a day past the end of the month moves to its last day, and the value changes when a wheel comes to rest. The month and day wheels are endless while they list a whole year and month.

```java
var date = new WheelDatePicker(LocalDate.now());
date.setMin(LocalDate.now().minusMonths(6));
date.setMax(LocalDate.now());
```

![WheelDatePicker](../images/controls/date-and-time--date-wheels.png)

## CalendarView

A month of days to pick a date from, one implementation for both platforms in the look of UICalendarView and the inline UIDatePicker on iOS and of Material 3's date picker on Android. The chevrons and a sideways swipe change the month, which slides over, and a tap on the month and year shows wheels for both. Days outside `min` and `max` are disabled. The weeks start on the first day of the format locale's week, with the weekdays named as UIKit does on iOS (MON) and as Material does on Android (M), which `-mobile-weekday-style: short-standalone` or `narrow-standalone` changes per calendar. The action runs when the user picks a day, also the one already picked.

```java
var calendar = new CalendarView(LocalDate.now());
calendar.setMin(LocalDate.now());
calendar.setOnAction(event -> book(calendar.getValue()));
```

![CalendarView](../images/controls/date-and-time--inline-calendar.png)

## DatePicker

A plain `DatePicker` gets `CalendarDatePickerSkin`, which shows a `CalendarView` in its popup instead of the stock calendar. A pick closes it. Below a `MobileRoot` the calendar is drawn in the scene like a menu: it drops below the field where it fits, else above it, stays clear of the system bars given to `MobileTheme.Host.setSystemSafeArea` and of the keyboard, and keeps its height, so without room on either side of the field it lies over the field. Without a root it shows in the popup window of JavaFX, which places it.

![DatePicker](../images/controls/date-and-time--date-picker.png)

In the Android theme it takes the keyboard down through `MobileTheme.Host.setSystemHideKeyboard` while the field keeps the focus, as Material's date picker is a dialog over which no keyboard shows. Its field asks for the keys of a date through `InputTraits.setKeyboard`. A date picker with a day cell factory or another chronology keeps the stock calendar in its popup window, which knows them, and the calendar has no week numbers.

## ColorGrid

A color picked from a grid of swatches like the grid of UIColorPickerViewController, on both platforms: a row of grays from white to black over the hues from dark to light, 12 per row, inside a hairline so the white and the black swatch show on a page of their color. `SWATCHES` lists the colors row by row and `SWATCH_NAMES` what a screen reader says for each. A color that is not a swatch shows no selection.

```java
var color = new ColorGrid();
color.setValue(ColorGrid.SWATCHES.get(4 * ColorGrid.COLUMNS + 2));
color.valueProperty().addListener((obs, old, value) -> paint(value));
```

![ColorGrid](../images/controls/pickers--color-grid.png)
