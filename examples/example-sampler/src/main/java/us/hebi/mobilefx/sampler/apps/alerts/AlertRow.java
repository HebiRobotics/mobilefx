package us.hebi.mobilefx.sampler.apps.alerts;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.css.PseudoClass;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.Action;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.SwipeRow;
import us.hebi.mobilefx.sampler.SamplePhotos;
import us.hebi.mobilefx.sampler.apps.alerts.AlertsPage.Alert;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * An alert's row with its robot's picture, a dot while unread and the subject in the error color for a fault, that
 * swipes to Done from its trailing edge and to Read or Unread from its leading one, as Mail does
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class AlertRow extends SwipeRow {

    AlertRow(Alert alert, Consumer<AlertRow> onOpen, Consumer<AlertRow> onDone, Consumer<AlertRow> onSwipedRead) {
        this.alert = alert;
        this.onSwipedRead = onSwipedRead;
        dot.getStyleClass().add("alert-dot");
        var leading = new HBox(dot, new Avatar(alert.robot(), SamplePhotos.avatar(alert.robot())));
        leading.getStyleClass().add("alert-leading");
        item.setLeading(leading);
        item.setTitle(alert.subject());
        item.setSubtitle(alert.detail());
        item.getTitleLabel().getStyleClass().add("alert-subject");
        item.getTitleLabel().pseudoClassStateChanged(FAULT, alert.fault());
        item.getTitleLabel().setWrapText(false);
        item.getSubtitleLabel().setWrapText(false);
        item.setOnAction(event -> onOpen.accept(this));
        setRow(item);
        action(Icons.CHECK, "Done", () -> onDone.accept(this));
        read = !alert.unread();
        getLeadingActions().add(read ? unread : markRead);
        update();
    }

    Alert getAlert() {
        return alert;
    }

    ListItem getItem() {
        return item;
    }

    boolean isRead() {
        return read;
    }

    void setRead() {
        setRead(true);
    }

    boolean matches(AlertsPage.Filter filter, String query) {
        boolean shown = switch (filter) {
            case ALL -> true;
            case UNREAD -> !isRead();
            case FAULTS -> alert.fault();
        };
        return shown && (query.isEmpty() || (alert.robot() + " " + alert.subject() + " " + alert.detail())
                .toLowerCase(Locale.ROOT).contains(query));
    }

    private void setRead(boolean value) {
        read = value;
        update();
        swapAtRest();
    }

    private void swipedRead(boolean value) {
        setRead(value);
        onSwipedRead.accept(this);
    }

    // the action behind the row turns over once the row is back, not while it still slides over it
    private void swapAtRest() {
        var next = read ? unread : markRead;
        if (getLeadingActions().getFirst() == next) {
            return;
        }
        if (Math.abs(getRow().getTranslateX()) < 0.5) {
            getLeadingActions().set(0, next);
            return;
        }
        getRow().translateXProperty().addListener(new InvalidationListener() {
            @Override
            public void invalidated(Observable obs) {
                if (Math.abs(getRow().getTranslateX()) < 0.5) {
                    getRow().translateXProperty().removeListener(this);
                    swapAtRest();
                }
            }
        });
    }

    private void update() {
        dot.setVisible(!isRead());
        item.getTitleLabel().pseudoClassStateChanged(UNREAD, !isRead());
        item.setOverline(alert.robot() + " · " + alert.time());
    }

    private static final PseudoClass FAULT = PseudoClass.getPseudoClass("fault");
    private static final PseudoClass UNREAD = PseudoClass.getPseudoClass("unread");

    private final Alert alert;
    private final Consumer<AlertRow> onSwipedRead;
    private final ListItem item = new ListItem();
    private final Region dot = new Region();
    private final Action markRead = new Action(Icons.VISIBILITY, "Read", () -> swipedRead(true));
    private final Action unread = new Action(Icons.VISIBILITY_OFF, "Unread", () -> swipedRead(false));
    private boolean read;

}
