package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ObjectPropertyBase;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Calendar that shows one month and lets users pick a date. The arrows and a sideways swipe change the month. A tap
 * on the month and year shows wheels for both on iOS, and a grid of years on Android. In the mobile themes the
 * DatePicker of JavaFX is a field that opens this calendar ({@link CalendarDatePickerSkin}).
 * <p>
 * Every month has the same height. On iOS the height grows with the width, up to a width of 391 px like in
 * UIDatePicker.
 * <p>
 * Similar to UICalendarView and the inline UIDatePicker in UIKit, and to the date picker of Material 3. The name comes
 * from UICalendarView and from CalendarView on Android.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class CalendarView extends Control {

    /**
     * Creates a calendar with today as the picked date
     */
    public CalendarView() {
        this(LocalDate.now());
    }

    public CalendarView(LocalDate value) {
        getStyleClass().add("calendar-view");
        // the arrow keys move between the days
        setFocusTraversable(true);
        // a date set by code shows its month
        this.value.addListener((obs, old, date) -> {
            if (date != null) {
                setDisplayedMonth(YearMonth.from(date));
            }
        });
        setValue(value);
        if (value == null) {
            setDisplayedMonth(YearMonth.now());
        }
    }

    /**
     * The picked date, null for none
     */
    public final ObjectProperty<LocalDate> valueProperty() {
        return value;
    }

    public final LocalDate getValue() {
        return value.get();
    }

    public final void setValue(LocalDate date) {
        value.set(date);
    }

    /**
     * The first day that can be picked, null for no limit. Earlier days are disabled.
     */
    public final ObjectProperty<LocalDate> minProperty() {
        return min;
    }

    public final LocalDate getMin() {
        return min.get();
    }

    public final void setMin(LocalDate date) {
        min.set(date);
    }

    /**
     * The last day that can be picked, null for no limit. Later days are disabled.
     */
    public final ObjectProperty<LocalDate> maxProperty() {
        return max;
    }

    public final LocalDate getMax() {
        return max.get();
    }

    public final void setMax(LocalDate date) {
        max.set(date);
    }

    /**
     * The visible month. Users can switch to other months, and a change of {@link #valueProperty()} shows the month of
     * the new date.
     */
    public final ObjectProperty<YearMonth> displayedMonthProperty() {
        return displayedMonth;
    }

    public final YearMonth getDisplayedMonth() {
        return displayedMonth.get();
    }

    public final void setDisplayedMonth(YearMonth month) {
        displayedMonth.set(month);
    }

    /**
     * Called when the user picks a day, including the day that is already picked. This can be used to close a popup,
     * for example.
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    // the cells are square on iOS, so the height depends on the width
    @Override
    public Orientation getContentBias() {
        return getSkin() instanceof CalendarViewSkin skin ? skin.getContentBias() : null;
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new CalendarViewSkin(this);
    }

    private final ObjectProperty<LocalDate> value = new SimpleObjectProperty<>(this, "value");
    private final ObjectProperty<LocalDate> min = new SimpleObjectProperty<>(this, "min");
    private final ObjectProperty<LocalDate> max = new SimpleObjectProperty<>(this, "max");
    private final ObjectProperty<YearMonth> displayedMonth = new SimpleObjectProperty<>(this, "displayedMonth");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new ObjectPropertyBase<>() {
        @Override
        protected void invalidated() {
            setEventHandler(ActionEvent.ACTION, get());
        }

        @Override
        public Object getBean() {
            return CalendarView.this;
        }

        @Override
        public String getName() {
            return "onAction";
        }
    };

}
