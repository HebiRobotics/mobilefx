package us.hebi.graalvm.mobile.controls;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.skin.DatePickerSkin;
import javafx.scene.input.MouseEvent;
import javafx.stage.PopupWindow;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.YearMonth;
import java.time.chrono.IsoChronology;

/**
 * DatePicker's own skin with a {@link CalendarView} in its popup instead of the stock calendar. A pick
 * closes the popup as the stock calendar's does. The popup drops below the field where it fits, else
 * above it where it fits, else on the side with more room, clear of the system bars like
 * {@link DropDownChoiceBoxSkin}'s menu. A DatePicker with a day cell factory or another
 * chronology keeps the stock calendar, which is the one that knows them, and the calendar has no week
 * numbers.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = DatePicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CalendarDatePickerSkin extends DatePickerSkin {

    public CalendarDatePickerSkin(DatePicker control) {
        super(control);
    }

    @Override
    public Node getPopupContent() {
        var picker = (DatePicker) getSkinnable();
        if (picker.getDayCellFactory() != null || !(picker.getChronology() instanceof IsoChronology)) {
            return super.getPopupContent();
        }
        if (calendar == null) {
            calendar = new CalendarView(null);
            calendar.setOnAction(event -> {
                picker.setValue(calendar.getValue());
                picker.hide();
            });
            // the popup hides on a click that nothing consumed, as on one beside it (JDK-8117556)
            calendar.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);
        }
        return calendar;
    }

    @Override
    public void show() {
        if (getPopupContent() == calendar) {
            var value = getSkinnable().getValue();
            calendar.setValue(value);
            calendar.setDisplayedMonth(value == null ? YearMonth.now() : YearMonth.from(value));
        }
        // DatePickerSkin.show() clears the focus of its own calendar, so one stays built per picker, never seen
        super.getPopupContent();
        super.show();
        if (getPopupContent() == calendar) {
            place();
        }
    }

    // The stock skin shows it below the field and only fixes it to the screen, whose visual bounds include the
    // system bars on Android. It moves it again only when the field moves.
    private void place() {
        var box = getSkinnable().localToScreen(getSkinnable().getLayoutBounds());
        var shown = calendar.localToScreen(calendar.getLayoutBounds());
        if (box == null || shown == null || !(calendar.getScene().getWindow() instanceof PopupWindow popup)) {
            return;
        }
        var area = DropDownChoiceBoxSkin.area(getSkinnable(), box);
        double height = shown.getHeight();
        double below = area.getMaxY() - box.getMaxY();
        double above = box.getMinY() - area.getMinY();
        boolean down = height <= below || height > above && below >= above;
        // a calendar taller than the room overlaps the field rather than the bars
        double top = Math.max(area.getMinY(), Math.min(down ? box.getMaxY() : box.getMinY() - height, area.getMaxY() - height));
        double left = Math.max(area.getMinX() + TextMenu.MARGIN, Math.min(shown.getMinX(), area.getMaxX() - TextMenu.MARGIN - shown.getWidth()));
        popup.setX(popup.getX() + left - shown.getMinX());
        popup.setY(popup.getY() + top - shown.getMinY());
    }

    private CalendarView calendar;

}
