package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.util.StringConverter;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/**
 * Skin for a {@link CalendarView}. The month and year ("title") are at the top, with the arrows to the previous and the
 * next month ("previous", "next") on the trailing side. Below are the weekdays ("weekday") and the days ("day") in a
 * "month". The week starts with the first day of the format locale. -mobile-weekday-style sets the labels of the
 * weekdays, either "MON" like in UICalendarView (short-standalone) or "M" like in Material (narrow-standalone).
 * <p>
 * Every month has the same height. -mobile-week-rows sets the number of rows, either five like in UIKit or six like in
 * Material. With five rows, a month with six weeks fits into the same height.
 * <p>
 * A day is :selected, :today, :disabled, and :unavailable outside min and max. The day that the arrow keys moved to is
 * :keyboard-focus. The month slides sideways after a tap on an arrow and follows the finger during a swipe. Without
 * animations it changes immediately. Screen readers see the days as radio buttons with the full date.
 * <p>
 * A tap on the title shows a picker instead of the days, and the title is then :expanded. -mobile-year-picker sets the
 * kind of picker:
 * <ul>
 * <li>wheels: The wheels of UIKit for the month and the year ("wheel-picker") with a band ("selection"). Turning a
 * wheel changes the displayed month immediately. A tap on the title or anywhere below it shows the days again, except
 * for a tap on another row of a wheel.</li>
 * <li>grid: The grid of Material with the years between min and max ("years", a scroll pane with the "year" buttons in
 * a "year-grid"). It opens with the shown year in the top row. The year of the value is :selected, and the current year
 * is :today. A tap on a year shows the days of the same month in that year.</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = CalendarView.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class CalendarViewSkin extends MotionSkin<CalendarView> {

    /**
     * The value of -mobile-year-picker, which sets what a tap on the title shows. WHEELS has the month and year wheels
     * of UIKit. GRID has the grid of years of Material, where only the arrows and a swipe change the month.
     */
    public enum YearPicker {
        WHEELS,
        GRID
    }

    /**
     * The value of -mobile-week-rows, which sets how many rows a month has room for. FIVE has the rows of UIKit, which
     * are as tall as a seventh of the width of the calendar. A month with six weeks fits into the same height. SIX has
     * the rows of Material, which are as tall as a day.
     */
    public enum WeekRows {
        FIVE,
        SIX
    }

    public CalendarViewSkin(CalendarView control) {
        super(control);
        locale = Locale.getDefault(Locale.Category.FORMAT);
        titleFormat = DateTimeFormatter.ofLocalizedPattern("yMMMM").withLocale(locale);
        dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale);
        firstDayOfWeek = WeekFields.of(locale).getFirstDayOfWeek();

        title.getStyleClass().add("title");
        title.setGraphic(Icons.CHEVRON.create());
        title.setContentDisplay(ContentDisplay.RIGHT);
        Gestures.install(title).onTap(() -> setYearPickerShowing(!yearsShowing));
        previous.getStyleClass().add("previous");
        previous.setAccessibleText(Messages.get("calendar.previous"));
        next.getStyleClass().add("next");
        next.setAccessibleText(Messages.get("calendar.next"));
        // the action of the calendar is a picked day, not a month change
        previous.addEventHandler(ActionEvent.ACTION, ActionEvent::consume);
        next.addEventHandler(ActionEvent.ACTION, ActionEvent::consume);
        for (int i = 0; i < 7; i++) {
            DayOfWeek day = firstDayOfWeek.plus(i);
            var weekday = new Label();
            weekday.getStyleClass().addAll("weekday", TextRole.WEEKDAY.getStyleClass());
            weekday.setAccessibleText(day.getDisplayName(TextStyle.FULL_STANDALONE, locale));
            weekdays.add(weekday);
        }
        updateWeekdayLabels();

        var clip = new Rectangle();
        clip.widthProperty().bind(pages.widthProperty());
        clip.heightProperty().bind(pages.heightProperty());
        pages.setClip(clip);
        pages.getStyleClass().add("pages");
        pages.getChildren().setAll(current, other);
        pages.addEventFilter(MouseEvent.ANY, onMouse);
        Scrolling.claimDrags(pages, Orientation.HORIZONTAL);
        Drag.markDraggable(pages);

        band.getStyleClass().add("selection");
        band.setMouseTransparent(true);
        months.setAccessibleText(Messages.get("picker.month"));
        years.setAccessibleText(Messages.get("picker.year"));
        months.setConverter(new StringConverter<>() {
            @Override
            public String toString(Month month) {
                return month == null ? "" : month.getDisplayName(TextStyle.FULL_STANDALONE, locale);
            }

            @Override
            public Month fromString(String string) {
                throw new UnsupportedOperationException();
            }
        });
        months.getItems().setAll(Month.values());
        yearScroll.getStyleClass().add("years");
        Skins.setVerticalOnly(yearScroll);

        var children = new ArrayList<Node>(List.of(title, previous, next));
        children.addAll(weekdays);
        children.addAll(List.of(pages, band, months, years, yearScroll));
        getChildren().setAll(children);
        fill(current, getMonth());
        setYearPickerShowing(false);
        updateDays();

        registerChangeListener(control.displayedMonthProperty(), obs -> showDisplayedMonth());
        registerChangeListener(control.valueProperty(), obs -> updateDays());
        registerChangeListener(control.minProperty(), obs -> updateDays());
        registerChangeListener(control.maxProperty(), obs -> updateDays());
        registerChangeListener(control.focusedProperty(), obs -> {
            keyboardFocus = keyboardFocus && control.isFocused();
            updateDays();
        });
        registerChangeListener(months.selectedIndexProperty(), obs -> updateDisplayedMonth());
        registerChangeListener(years.selectedIndexProperty(), obs -> updateDisplayedMonth());
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
        control.addEventFilter(MouseEvent.ANY, onWheelsTap);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        getSkinnable().removeEventFilter(MouseEvent.ANY, onWheelsTap);
        super.dispose();
    }

    // The days shrink if the calendar is narrower than their touch targets. The min width of SkinBase would keep the
    // width of the last layout.
    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double days = 7 * current.days.get(0).minWidth(-1);
        return leftInset + Math.max(days, previous.minWidth(-1) + next.minWidth(-1)) + rightInset;
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double days = 7 * current.days.get(0).prefWidth(-1);
        double header = title.prefWidth(-1) + previous.prefWidth(-1) + next.prefWidth(-1);
        return leftInset + Math.max(days, header) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + computeHeaderHeight() + weekdays.get(0).prefHeight(-1) + computeWeeksHeight(width) + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        // a wider calendar only gets space on both sides, like in UIKit
        double maxWidth = pages.maxWidth(-1);
        if (width > maxWidth) {
            x = snapPositionX(x + (width - maxWidth) / 2);
            width = maxWidth;
        }
        double header = snapSizeY(computeHeaderHeight());
        double nav = snapSizeX(next.prefWidth(-1));
        next.resizeRelocate(x + width - nav, y, nav, header);
        previous.resizeRelocate(x + width - 2 * nav, y, nav, header);
        title.resizeRelocate(x, y, snapSizeX(Math.min(title.prefWidth(-1), width - 2 * nav)), header);

        double top = y + header;
        double weekdayHeight = snapSizeY(weekdays.get(0).prefHeight(-1));
        for (int i = 0; i < weekdays.size(); i++) {
            double left = snapPositionX(x + i * width / 7);
            double right = snapPositionX(x + (i + 1) * width / 7);
            weekdays.get(i).resizeRelocate(left, top, right - left, weekdayHeight);
        }
        top += weekdayHeight;
        double gridHeight = Math.max(0, y + height - top);
        pages.resizeRelocate(x, top, width, gridHeight);

        // the wheels are in the middle of the area of the days
        double bandHeight = snapSizeY(WheelPickerSkin.computeRowHeight(List.of(months, years)));
        band.resizeRelocate(x, snapPositionY(top + (gridHeight - bandHeight) / 2), width, bandHeight);
        double wheelsHeight = snapSizeY(Math.min(gridHeight, Math.max(months.prefHeight(-1), years.prefHeight(-1))));
        double wheelsTop = snapPositionY(top + (gridHeight - wheelsHeight) / 2);
        double monthsWidth = snapSizeX(months.prefWidth(-1));
        double yearsWidth = snapSizeX(years.prefWidth(-1));
        double left = snapPositionX(x + Math.max(0, width - monthsWidth - yearsWidth) / 2);
        months.resizeRelocate(left, wheelsTop, monthsWidth, wheelsHeight);
        years.resizeRelocate(left + monthsWidth, wheelsTop, yearsWidth, wheelsHeight);

        // the grid of years covers the weekdays and the days, and has the shown year in the top row after it opens
        yearScroll.resizeRelocate(x, y + header, width, Math.max(0, height - header));
        if (revealYear) {
            revealYear = false;
            yearScroll.layout();
            double range = yearGrid.getHeight() - yearScroll.getViewportBounds().getHeight();
            double row = yearGrid.computeRowTop(getMonth().getYear());
            yearScroll.setVvalue(range > 0 ? Math.min(range, row) / range : 0);
        }
    }

    // the cells of UIKit are square, so the height depends on the width
    Orientation getContentBias() {
        return weekRows.get() == WeekRows.FIVE ? Orientation.HORIZONTAL : null;
    }

    private double computeWeeksHeight(double width) {
        if (weekRows.get() == WeekRows.SIX) {
            return 6 * current.days.get(0).prefHeight(-1);
        }
        double maxWidth = pages.maxWidth(-1) + snappedLeftInset() + snappedRightInset();
        return snapSizeY(5 * Math.min(width < 0 ? getSkinnable().prefWidth(-1) : width, maxWidth) / 7);
    }

    private double computeHeaderHeight() {
        return Math.max(title.prefHeight(-1), next.prefHeight(-1));
    }

    // Upper case like "MON" in UIKit. The initials in Material are upper case as well.
    private void updateWeekdayLabels() {
        for (int i = 0; i < weekdays.size(); i++) {
            var name = firstDayOfWeek.plus(i).getDisplayName(weekdayStyle.get(), locale);
            weekdays.get(i).setText(name.toUpperCase(locale));
        }
    }

    // a neighboring month slides in from its side, any other month jumps
    private void showDisplayedMonth() {
        var month = getMonth();
        if (!month.equals(current.month)) {
            long delta = current.month.until(month, ChronoUnit.MONTHS);
            if (Math.abs(delta) == 1 && !yearsShowing && pages.getWidth() > 0) {
                int direction = (int) delta;
                if (!month.equals(other.month)) {
                    fill(other, month);
                }
                var previousPage = current;
                current = other;
                other = previousPage;
                otherDelta = -direction;
                // the new page continues from its position next to the old one
                slide.set(slide.get() + direction);
                slide.animateTo(0);
            } else {
                fill(current, month);
                slide.set(0);
            }
        }
        title.setText(titleFormat.format(month));
        previous.setDisable(!canShow(month.minusMonths(1)));
        next.setDisable(!canShow(month.plusMonths(1)));
    }

    // the offset of the current page is in page widths, and the other page is next to it
    private void placePages(double shift) {
        double width = pages.getWidth();
        current.setTranslateX(shift * width);
        current.setVisible(true);
        other.setTranslateX((shift + otherDelta) * width);
        other.setVisible(shift != 0 || tracking);
    }

    private void fill(MonthGrid grid, YearMonth month) {
        grid.month = month;
        var first = month.atDay(1);
        int before = (first.getDayOfWeek().getValue() - firstDayOfWeek.getValue() + 7) % 7;
        var start = first.minusDays(before);
        grid.setWeeks((before + month.lengthOfMonth() + 6) / 7);
        for (int i = 0; i < grid.days.size(); i++) {
            var date = start.plusDays(i);
            boolean inMonth = YearMonth.from(date).equals(month);
            var day = grid.days.get(i);
            grid.dates[i] = inMonth ? date : null;
            day.setVisible(inMonth);
            day.setText(inMonth ? String.valueOf(date.getDayOfMonth()) : "");
            day.setAccessibleText(inMonth ? dayFormat.format(date) : null);
        }
        update(grid);
        if (grid == current) {
            title.setText(titleFormat.format(month));
        }
    }

    private void updateDays() {
        update(current);
        update(other);
        yearGrid.update();
        previous.setDisable(!canShow(getMonth().minusMonths(1)));
        next.setDisable(!canShow(getMonth().plusMonths(1)));
    }

    private void update(MonthGrid grid) {
        var today = LocalDate.now();
        var value = getSkinnable().getValue();
        for (int i = 0; i < grid.days.size(); i++) {
            var date = grid.dates[i];
            var day = grid.days.get(i);
            boolean selected = date != null && date.equals(value);
            boolean unavailable = date != null && !isInRange(date);
            day.setDisable(unavailable);
            day.pseudoClassStateChanged(UNAVAILABLE, unavailable);
            day.pseudoClassStateChanged(TODAY, date != null && date.equals(today));
            day.pseudoClassStateChanged(KEYBOARD_FOCUS, keyboardFocus && date != null && date.equals(focus));
            if (day.getPseudoClassStates().contains(SELECTED) != selected) {
                day.pseudoClassStateChanged(SELECTED, selected);
                day.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
            }
        }
    }

    private void pick(LocalDate date) {
        if (date == null || !isInRange(date)) {
            return;
        }
        focus = date;
        keyboardFocus = false;
        getSkinnable().setValue(date);
        updateDays();
        getSkinnable().fireEvent(new ActionEvent());
    }

    private void setYearPickerShowing(boolean show) {
        yearsShowing = show;
        boolean grid = yearPicker.get() == YearPicker.GRID;
        if (show) {
            var month = getMonth();
            int first = getSkinnable().getMin() == null ? Math.min(DEFAULT_FIRST_YEAR, month.getYear()) : getSkinnable().getMin().getYear();
            int last = Math.max(first, getSkinnable().getMax() == null ? Math.max(DEFAULT_LAST_YEAR, month.getYear()) : getSkinnable().getMax().getYear());
            if (grid) {
                yearGrid.fill(first, last);
                revealYear = true;
                getSkinnable().requestLayout();
            } else {
                syncing = true;
                var range = IntStream.rangeClosed(first, last).boxed().toList();
                if (!years.getItems().equals(range)) {
                    years.getItems().setAll(range);
                }
                months.setSelectedIndex(month.getMonthValue() - 1);
                years.setSelectedIndex(Math.max(0, years.getItems().indexOf(month.getYear())));
                syncing = false;
            }
        }
        title.pseudoClassStateChanged(EXPANDED, show);
        for (var node : List.of(previous, next, pages)) {
            node.setVisible(!show);
        }
        weekdays.forEach(weekday -> weekday.setVisible(!show));
        for (var node : List.of(band, months, years)) {
            node.setVisible(show && !grid);
        }
        yearScroll.setVisible(show && grid);
    }

    private void updateDisplayedMonth() {
        if (syncing || months.getSelectedItem() == null || years.getSelectedItem() == null) {
            return;
        }
        getSkinnable().setDisplayedMonth(clamp(YearMonth.of(years.getSelectedItem(), months.getSelectedItem())));
        // Turns the wheels back if the month was outside min and max. A wheel that comes to rest after the wheels were
        // hidden does not show them again.
        if (yearsShowing) {
            setYearPickerShowing(true);
        }
    }

    private void pickYear(int year) {
        getSkinnable().setDisplayedMonth(clamp(getMonth().withYear(year)));
        setYearPickerShowing(false);
    }

    // A tap below the title shows the days again, including a tap on the band. A tap on another row turns the wheel to
    // that row. This has to be a filter, because the skins of the wheels consume the presses
    // (SkinBase.consumeMouseEvents).
    private void handleWheelsTap(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        boolean wheelsShowing = yearsShowing && yearPicker.get() == YearPicker.WHEELS;
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            tapStart = wheelsShowing ? new Point2D(event.getSceneX(), event.getSceneY()) : null;
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && tapStart != null) {
            boolean tapped = wheelsShowing && tapStart.distance(event.getSceneX(), event.getSceneY()) <= Gestures.TOUCH_SLOP;
            tapStart = null;
            var at = getSkinnable().sceneToLocal(event.getSceneX(), event.getSceneY());
            boolean onRow = (months.getBoundsInParent().contains(at) || years.getBoundsInParent().contains(at))
                    && !band.getBoundsInParent().contains(at);
            if (tapped && at.getY() >= title.getBoundsInParent().getMaxY() && !onRow) {
                setYearPickerShowing(false);
            }
        }
    }

    private void handle(MouseEvent event) {
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED && event.getButton() == MouseButton.PRIMARY) {
            // a finger on a sliding month finishes the slide
            slide.set(0);
            pressX = event.getSceneX();
            pressY = event.getSceneY();
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && !Double.isNaN(pressX)) {
            double dx = event.getSceneX() - pressX;
            double dy = event.getSceneY() - pressY;
            if (!tracking) {
                if (Math.max(Math.abs(dx), Math.abs(dy)) <= Gestures.TOUCH_SLOP) {
                    return;
                }
                if (Math.abs(dx) <= Math.abs(dy)) {
                    // a vertical drag belongs to the page, which scrolls
                    pressX = Double.NaN;
                    return;
                }
                tracking = true;
            }
            int direction = dx < 0 ? 1 : -1;
            var neighbor = current.month.plusMonths(direction);
            if (!neighbor.equals(other.month)) {
                fill(other, neighbor);
            }
            otherDelta = direction;
            // if the month can't be shown, the page only moves a little
            double width = Math.max(1, pages.getWidth());
            slide.set((canShow(neighbor) ? dx : dx / 3) / width);
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && event.getButton() == MouseButton.PRIMARY) {
            boolean wasTracking = tracking;
            // A tap in the cell of a day, but beside the circle. The day handles a tap on the circle.
            boolean besideDay = !tracking && !Double.isNaN(pressX) && event.getTarget() == current && weekRows.get() == WeekRows.FIVE;
            double dx = Double.isNaN(pressX) ? 0 : event.getSceneX() - pressX;
            tracking = false;
            pressX = Double.NaN;
            if (wasTracking) {
                var neighbor = current.month.plusMonths(otherDelta);
                if (Math.abs(dx) >= SWIPE_DISTANCE && canShow(neighbor)) {
                    getSkinnable().setDisplayedMonth(neighbor);
                } else {
                    slide.animateTo(0);
                }
            } else if (besideDay) {
                pick(current.getDateAt(current.sceneToLocal(event.getSceneX(), event.getSceneY())));
            }
        }
    }

    private void handle(KeyEvent event) {
        var control = getSkinnable();
        if (yearsShowing) {
            return;
        }
        var value = control.getValue();
        var base = keyboardFocus && focus != null ? focus
                : value != null && YearMonth.from(value).equals(getMonth()) ? value : getMonth().atDay(1);
        LocalDate target;
        switch (event.getCode()) {
            case LEFT -> target = base.minusDays(1);
            case RIGHT -> target = base.plusDays(1);
            case UP -> target = base.minusWeeks(1);
            case DOWN -> target = base.plusWeeks(1);
            case PAGE_UP -> target = base.minusMonths(1);
            case PAGE_DOWN -> target = base.plusMonths(1);
            case ENTER, SPACE -> {
                if (keyboardFocus) {
                    pick(focus);
                    event.consume();
                }
                return;
            }
            default -> {
                return;
            }
        }
        event.consume();
        focus = clamp(target);
        keyboardFocus = true;
        control.setDisplayedMonth(YearMonth.from(focus));
        updateDays();
    }

    private YearMonth getMonth() {
        var month = getSkinnable().getDisplayedMonth();
        if (month != null) {
            return month;
        }
        var value = getSkinnable().getValue();
        return value != null ? YearMonth.from(value) : YearMonth.now();
    }

    private boolean canShow(YearMonth month) {
        var min = getSkinnable().getMin();
        var max = getSkinnable().getMax();
        return (min == null || !month.isBefore(YearMonth.from(min))) && (max == null || !month.isAfter(YearMonth.from(max)));
    }

    private boolean isInRange(LocalDate date) {
        var min = getSkinnable().getMin();
        var max = getSkinnable().getMax();
        return (min == null || !date.isBefore(min)) && (max == null || !date.isAfter(max));
    }

    private LocalDate clamp(LocalDate date) {
        var min = getSkinnable().getMin();
        var max = getSkinnable().getMax();
        return min != null && date.isBefore(min) ? min : max != null && date.isAfter(max) ? max : date;
    }

    private YearMonth clamp(YearMonth month) {
        var min = getSkinnable().getMin();
        var max = getSkinnable().getMax();
        if (min != null && month.isBefore(YearMonth.from(min))) {
            return YearMonth.from(min);
        }
        return max != null && month.isAfter(YearMonth.from(max)) ? YearMonth.from(max) : month;
    }

    private Label createDay(MonthGrid grid, int index) {
        var day = new Label() {
            @Override
            public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                if (attribute == AccessibleAttribute.SELECTED) {
                    return getPseudoClassStates().contains(SELECTED);
                }
                return super.queryAccessibleAttribute(attribute, parameters);
            }

            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!Gestures.fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        day.getStyleClass().addAll("day", TextRole.DAY.getStyleClass());
        day.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        Gestures.install(day).onTap(() -> pick(grid.dates[index]));
        return day;
    }

    // the weeks in rows of the same height, with each day centered in the cell
    private final class MonthGrid extends Region {

        MonthGrid() {
            getStyleClass().add("month");
            for (int i = 0; i < dates.length; i++) {
                days.add(createDay(this, i));
            }
            getChildren().setAll(days);
        }

        void setWeeks(int weeks) {
            if (this.weeks != weeks) {
                this.weeks = weeks;
                requestLayout();
            }
        }

        LocalDate getDateAt(Point2D point) {
            int column = (int) Math.max(0, Math.min(6, point.getX() / getWidth() * 7));
            int row = (int) Math.max(0, Math.min(getRowCount() - 1, point.getY() / getHeight() * getRowCount()));
            return dates[7 * row + column];
        }

        private int getRowCount() {
            return weekRows.get() == WeekRows.SIX ? 6 : Math.max(5, weeks);
        }

        @Override
        protected void layoutChildren() {
            double column = getWidth() / 7;
            double row = getHeight() / getRowCount();
            // the circle of UIKit keeps its size in a larger cell
            double cell = weekRows.get() == WeekRows.SIX ? snapSizeX(Math.min(column, row))
                    : snapPositionX(Math.min(days.get(0).prefHeight(-1), Math.min(column, row)));
            for (int i = 0; i < days.size(); i++) {
                double left = snapPositionX((i % 7) * column + (column - cell) / 2);
                double top = snapPositionY((i / 7) * row + (row - cell) / 2);
                days.get(i).resizeRelocate(left, top, cell, cell);
            }
        }

        final List<Label> days = new ArrayList<>();
        // for six weeks, the most that a month can have
        final LocalDate[] dates = new LocalDate[7 * 6];
        YearMonth month;
        private int weeks;

    }

    // three years per row, each as wide as CSS sets it and centered in the column
    private final class YearGrid extends Region {

        YearGrid() {
            getStyleClass().add("year-grid");
        }

        void fill(int first, int last) {
            this.first = first;
            int count = last - first + 1;
            while (buttons.size() < count) {
                var year = Gestures.createButtonLabel("");
                year.getStyleClass().addAll("year", TextRole.BODY.getStyleClass());
                int index = buttons.size();
                Gestures.install(year).onTap(() -> pickYear(this.first + index));
                buttons.add(year);
            }
            for (int i = 0; i < count; i++) {
                buttons.get(i).setText(String.valueOf(first + i));
            }
            getChildren().setAll(buttons.subList(0, count));
            update();
        }

        void update() {
            var value = getSkinnable().getValue();
            int today = LocalDate.now().getYear();
            for (int i = 0; i < getChildren().size(); i++) {
                int year = first + i;
                var label = getChildren().get(i);
                label.pseudoClassStateChanged(SELECTED, value != null && value.getYear() == year);
                label.pseudoClassStateChanged(TODAY, year == today);
            }
        }

        double computeRowTop(int year) {
            return snappedTopInset() + Math.max(0, year - first) / COLUMNS * computeRowHeight();
        }

        private double computeRowHeight() {
            return getChildren().isEmpty() ? 0 : snapSizeY(getChildren().get(0).prefHeight(-1));
        }

        private int getRowCount() {
            return (getChildren().size() + COLUMNS - 1) / COLUMNS;
        }

        @Override
        protected double computePrefWidth(double height) {
            double year = getChildren().isEmpty() ? 0 : getChildren().get(0).prefWidth(-1);
            return snappedLeftInset() + COLUMNS * year + snappedRightInset();
        }

        @Override
        protected double computePrefHeight(double width) {
            return snappedTopInset() + getRowCount() * computeRowHeight() + snappedBottomInset();
        }

        @Override
        protected void layoutChildren() {
            double left = snappedLeftInset();
            double column = (getWidth() - left - snappedRightInset()) / COLUMNS;
            double row = computeRowHeight();
            for (int i = 0; i < getChildren().size(); i++) {
                var year = getChildren().get(i);
                double width = snapSizeX(Math.min(column, year.prefWidth(-1)));
                double x = snapPositionX(left + (i % COLUMNS) * column + (column - width) / 2);
                year.resizeRelocate(x, snappedTopInset() + (i / COLUMNS) * row, width, row);
            }
        }

        // all buttons created so far, of which the grid shows the first ones
        private final List<Label> buttons = new ArrayList<>();
        private int first;

    }

    private final Locale locale;
    private final DateTimeFormatter titleFormat;
    private final DateTimeFormatter dayFormat;
    private final DayOfWeek firstDayOfWeek;
    private final Label title = Gestures.createButtonLabel("");
    private final IconButton previous = new IconButton(Icons.BACK, () -> getSkinnable().setDisplayedMonth(getMonth().minusMonths(1)));
    private final IconButton next = new IconButton(Icons.CHEVRON, () -> getSkinnable().setDisplayedMonth(getMonth().plusMonths(1)));
    private final List<Label> weekdays = new ArrayList<>();
    private final StyleableObjectProperty<TextStyle> weekdayStyle = new SimpleStyleableObjectProperty<>(WEEKDAY_STYLE, this, "weekdayStyle", DEFAULT_WEEKDAY_STYLE) {
        @Override
        protected void invalidated() {
            updateWeekdayLabels();
        }
    };
    private final StyleableObjectProperty<WeekRows> weekRows = new SimpleStyleableObjectProperty<>(WEEK_ROWS, this, "weekRows", DEFAULT_WEEK_ROWS) {
        @Override
        protected void invalidated() {
            current.requestLayout();
            other.requestLayout();
            getSkinnable().requestLayout();
        }
    };
    private final Pane pages = new Pane() {
        @Override
        protected void layoutChildren() {
            current.resizeRelocate(0, 0, getWidth(), getHeight());
            other.resizeRelocate(0, 0, getWidth(), getHeight());
            placePages(slide.get());
        }
    };
    private MonthGrid current = new MonthGrid();
    private MonthGrid other = new MonthGrid();
    // the month of the other page relative to the current one, -1 before and 1 after
    private int otherDelta = 1;
    private final AnimatedValue slide = createAnimatedValue(Motion.CALENDAR, Motion.LONG, Motion.STANDARD, PRECISION, this::placePages);
    private final Region band = new Region();
    private final WheelPicker<Month> months = new WheelPicker<>();
    private final WheelPicker<Integer> years = new WheelPicker<>();
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;
    private final YearGrid yearGrid = new YearGrid();
    private final ScrollPane yearScroll = new ScrollPane(yearGrid);
    private final StyleableObjectProperty<YearPicker> yearPicker = new SimpleStyleableObjectProperty<>(YEAR_PICKER, this, "yearPicker", DEFAULT_YEAR_PICKER) {
        @Override
        protected void invalidated() {
            setYearPickerShowing(yearsShowing);
        }
    };
    private final EventHandler<MouseEvent> onWheelsTap = this::handleWheelsTap;
    // the wheels or the grid of years instead of the days
    private boolean yearsShowing;
    // the grid of years was opened, so the next layout scrolls to the shown year
    private boolean revealYear;
    // where a press went down while the wheels showed
    private Point2D tapStart;
    private boolean syncing;
    private boolean tracking;
    private double pressX = Double.NaN;
    private double pressY;
    // the day that the arrow keys moved to, only shown after they were used
    private LocalDate focus;
    private boolean keyboardFocus;

    // of the grid of years
    private static final int COLUMNS = 3;
    // The years if there is no min or max. WheelDatePicker and MaterialDatePicker on Android have the same range.
    private static final int DEFAULT_FIRST_YEAR = WheelDatePicker.DEFAULT_MIN.getYear();
    private static final int DEFAULT_LAST_YEAR = WheelDatePicker.DEFAULT_MAX.getYear();
    // the same as the swipe of Gestures
    private static final double SWIPE_DISTANCE = 48;
    // of the offset in page widths, about 0.3 px for a month of 300 px
    private static final double PRECISION = 0.001;
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass TODAY = PseudoClass.getPseudoClass("today");
    private static final PseudoClass KEYBOARD_FOCUS = PseudoClass.getPseudoClass("keyboard-focus");
    // a day outside min and max, which UICalendarView draws differently from the days of a disabled calendar
    private static final PseudoClass UNAVAILABLE = PseudoClass.getPseudoClass("unavailable");
    private static final PseudoClass EXPANDED = PseudoClass.getPseudoClass("expanded");
    // The default depends on the platform: "M" on Android like in Material, otherwise "MON" like in UICalendarView.
    private static final TextStyle DEFAULT_WEEKDAY_STYLE = Motion.ANDROID ? TextStyle.NARROW_STANDALONE : TextStyle.SHORT_STANDALONE;
    private static final YearPicker DEFAULT_YEAR_PICKER = Motion.ANDROID ? YearPicker.GRID : YearPicker.WHEELS;
    private static final WeekRows DEFAULT_WEEK_ROWS = Motion.ANDROID ? WeekRows.SIX : WeekRows.FIVE;

    private static final CssMetaData<CalendarView, TextStyle> WEEKDAY_STYLE = Css.createEnum("-mobile-weekday-style",
            TextStyle.class, DEFAULT_WEEKDAY_STYLE, false,
            control -> control.getSkin() instanceof CalendarViewSkin skin ? skin.weekdayStyle : null);
    private static final CssMetaData<CalendarView, YearPicker> YEAR_PICKER = Css.createEnum("-mobile-year-picker",
            YearPicker.class, DEFAULT_YEAR_PICKER, false,
            control -> control.getSkin() instanceof CalendarViewSkin skin ? skin.yearPicker : null);
    private static final CssMetaData<CalendarView, WeekRows> WEEK_ROWS = Css.createEnum("-mobile-week-rows",
            WeekRows.class, DEFAULT_WEEK_ROWS, false,
            control -> control.getSkin() instanceof CalendarViewSkin skin ? skin.weekRows : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(MotionSkin.getClassCssMetaData(),
            WEEKDAY_STYLE, YEAR_PICKER, WEEK_ROWS);

}
