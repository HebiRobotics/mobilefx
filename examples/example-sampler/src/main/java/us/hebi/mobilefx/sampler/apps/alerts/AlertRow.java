package us.hebi.mobilefx.sampler.apps.alerts;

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
 * swipes to Done from its trailing edge and to Mute from its leading one
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class AlertRow extends SwipeRow {

    AlertRow(Alert alert, Consumer<AlertRow> onOpen, Consumer<AlertRow> onDone) {
        this.alert = alert;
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
        getLeadingActions().add(mute);
        read = !alert.unread();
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
        read = true;
        update();
    }

    boolean isMuted() {
        return muted;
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

    private void setMuted(boolean value) {
        muted = value;
        getLeadingActions().set(0, value ? unmute : mute);
        update();
    }

    private void update() {
        dot.setVisible(!isRead());
        item.getTitleLabel().pseudoClassStateChanged(UNREAD, !isRead());
        item.setOverline(alert.robot() + " · " + alert.time() + (muted ? " · Muted" : ""));
    }

    private static final PseudoClass FAULT = PseudoClass.getPseudoClass("fault");
    private static final PseudoClass UNREAD = PseudoClass.getPseudoClass("unread");

    private final Alert alert;
    private final ListItem item = new ListItem();
    private final Region dot = new Region();
    private final Action mute = new Action(Icons.VISIBILITY_OFF, "Mute", () -> setMuted(true));
    private final Action unmute = new Action(Icons.VISIBILITY, "Unmute", () -> setMuted(false));
    private boolean read;
    private boolean muted;

}
