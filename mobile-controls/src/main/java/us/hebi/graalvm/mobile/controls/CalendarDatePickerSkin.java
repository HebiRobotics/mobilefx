package us.hebi.graalvm.mobile.controls;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.skin.DatePickerSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.PopupWindow;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.time.YearMonth;
import java.time.chrono.IsoChronology;

/**
 * DatePicker's own skin with a {@link CalendarView} in its popup instead of the stock calendar. A pick
 * closes the popup as the stock calendar's does. The popup drops below the field where it fits, else
 * above it where it fits, else on the side with more room, clear of the system bars like
 * {@link DropDownChoiceBoxSkin}'s menu. With a {@link MobileRoot} above the field it shows in the scene
 * ({@link SceneMenu}), else in the stock popup's window. A DatePicker with a day cell factory or another
 * chronology keeps the stock calendar in its window, which is the one that knows them, and the calendar has no
 * week numbers. The field asks for the keys of a date ({@link MobileTheme#setSystemKeyboard}). In the Android
 * theme the calendar in the scene takes the keyboard down ({@link MobileTheme#setSystemFocusWithoutKeyboard}).
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = DatePicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CalendarDatePickerSkin extends DatePickerSkin {

    public CalendarDatePickerSkin(DatePicker control) {
        super(control);
        MobileTheme.setKeys(control, MobileTheme.Keys.DATE);
        registerChangeListener(control.showingProperty(), obs -> {
            if (!control.isShowing()) {
                control.localToSceneTransformProperty().removeListener(onBoxMoved);
            }
        });
    }

    @Override
    public void dispose() {
        getSkinnable().localToSceneTransformProperty().removeListener(onBoxMoved);
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
        super.dispose();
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
        boolean own = getPopupContent() == calendar;
        if (own) {
            var value = getSkinnable().getValue();
            calendar.setValue(value);
            calendar.setDisplayedMonth(value == null ? YearMonth.now() : YearMonth.from(value));
            // as wide as it asks again, place() and the menu in the scene cap it to their room
            calendar.setMinWidth(Region.USE_COMPUTED_SIZE);
            calendar.setPrefWidth(Region.USE_COMPUTED_SIZE);
            var root = MobileRoot.of(getSkinnable());
            if (root != null) {
                showInScene(root);
                return;
            }
            // back from the menu in the scene, a popup that showed before no longer has the calendar
            if (bridge != null && calendar.getParent() != bridge) {
                bridge.getChildren().setAll(calendar);
            }
        }
        // DatePickerSkin.show() clears the focus of its own calendar, so one stays built per picker, never seen
        super.getPopupContent();
        super.show();
        if (own) {
            if (calendar.getScene() != null && calendar.getScene().getWindow() instanceof PopupWindow && calendar.getParent() instanceof Pane pane) {
                bridge = pane;
            }
            place();
            // as ScrollingComboBoxSkin's list, e.g. when the keyboard that lifted the page goes
            getSkinnable().localToSceneTransformProperty().addListener(onBoxMoved);
        }
    }

    @Override
    public void hide() {
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
        super.hide();
    }

    // With a MobileRoot above the field the calendar shows in the scene, in place of the stock popup's window, and
    // takes no focus there either. Below the field or above it in both themes, as its window.
    private void showInScene(MobileRoot root) {
        var control = getSkinnable();
        if (sceneMenu == null) {
            sceneMenu = new SceneMenu(control, false, control::hide);
        }
        if (!sceneMenu.isShowing()) {
            sceneMenu.show(root, calendar, false);
            // Material's date picker is a dialog, over which no keyboard shows: the keyboard goes and the field keeps
            // the focus. After the touch that opened it, whose click on the field's button asks for the keyboard.
            var owner = control.getScene() == null ? null : control.getScene().getFocusOwner();
            if (owner != null && MobileTheme.getPlatform() == MobileOs.ANDROID) {
                Platform.runLater(() -> {
                    if (sceneMenu.isShowing() && owner.getScene() != null && owner.getScene().getFocusOwner() == owner) {
                        MobileTheme.focusWithoutKeyboard(owner);
                    }
                });
            }
        }
    }

    private void boxMoved() {
        // read, so that it reports the next move
        getSkinnable().getLocalToSceneTransform();
        if (getSkinnable().isShowing()) {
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
        // at most the screen's width within the margins, the days shrink. As the pref width, which the stock skin sizes the popup to.
        double room = area.getWidth() - 2 * TextMenu.MARGIN;
        if (calendar.prefWidth(-1) > room) {
            calendar.setPrefWidth(room);
            // the window's own fix to the screen goes by the size of its root
            var root = calendar.getScene().getRoot();
            root.autosize();
            root.layout();
            shown = calendar.localToScreen(calendar.getLayoutBounds());
        }
        double height = shown.getHeight();
        double below = area.getMaxY() - box.getMaxY();
        double above = box.getMinY() - area.getMinY();
        boolean down = height <= below || height > above && below >= above;
        // a calendar taller than the room overlaps the field rather than the bars
        double top = Math.max(area.getMinY(), Math.min(down ? box.getMaxY() : box.getMinY() - height, area.getMaxY() - height));
        double left = Math.max(area.getMinX() + TextMenu.MARGIN, Math.min(shown.getMinX(), area.getMaxX() - TextMenu.MARGIN - shown.getWidth()));
        // both from where it was, as ScrollingComboBoxSkin's list
        double x = popup.getX() + left - shown.getMinX();
        double y = popup.getY() + top - shown.getMinY();
        popup.setX(x);
        popup.setY(y);
    }

    private final InvalidationListener onBoxMoved = observable -> boxMoved();
    private CalendarView calendar;
    // the menu in the scene, once the calendar showed there
    private SceneMenu sceneMenu;
    // the root of the stock popup, once the calendar showed in its window
    private Pane bridge;

}
