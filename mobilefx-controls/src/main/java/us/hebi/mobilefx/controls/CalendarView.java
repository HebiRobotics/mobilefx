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
 * A month of days to pick a date from, with one implementation for both platforms. On iOS it is like UICalendarView and
 * the inline UIDatePicker. On Android it is like Material 3's date picker. The chevrons and a sideways swipe change the
 * month. A tap on the month and year shows wheels for both on iOS and a grid of the years on Android. Every month has
 * the same height, which on iOS follows the width up to 391 as UIDatePicker's does. Named after UICalendarView and
 * Android's CalendarView. The stock DatePicker is the field that opens one in its popup
 * ({@link CalendarDatePickerSkin}).
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class CalendarView extends Control {

    /**
     * Today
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
     * The first day that can be picked, null for none. The days before it show disabled.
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
     * The last day that can be picked, null for none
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
     * The month on screen, which is the month of the value until the user changes it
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
     * Called when the user picks a day, also the one already picked, for example to close the popup it is in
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

    // the skin's, which has square cells on iOS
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
