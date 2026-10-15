package us.hebi.mobile.ui.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.property.StringProperty;
import javafx.collections.SetChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Two-line list row: a leading slot (status dot or checkbox), title over a muted subtitle, and
 * trailing nodes such as badges or an icon button. The whole row is the touch target, unless it
 * only shows state and its buttons are the targets. A tappable row is one button for a screen reader,
 * which says the title and the subtitle. Its height follows the lines it shows, the press and the
 * separator are the platform's (a gray highlight and an inset separator on iOS, the ripple on Android).
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ListItem extends HBox {

    /**
     * The trailing end: DISCLOSURE is iOS's chevron of a row that opens a page and shows nothing on Android,
     * CHECKMARK a check in the accent, DETAIL an info button that runs {@link #onDetail}
     */
    @Reachable(condition = MobileFXML.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Accessory {NONE, DISCLOSURE, CHECKMARK, DETAIL}

    public ListItem() {
        this(true);
    }

    public ListItem(boolean tappable) {
        getStyleClass().add("list-item");
        title.getStyleClass().addAll("title", TextRole.BODY.styleClass());
        subtitle.getStyleClass().addAll("subtitle", TextRole.SECONDARY.styleClass());
        leading.getStyleClass().add("leading");
        // a row without a status dot or icon starts with its text
        leading.managedProperty().bind(Bindings.isNotEmpty(leading.getChildren()));
        trailing.getStyleClass().add("trailing");
        trailing.managedProperty().bind(Bindings.isNotEmpty(trailing.getChildren()));
        // the text gives way to badges and buttons, which would otherwise end up as "R..."
        trailing.setMinWidth(Region.USE_PREF_SIZE);
        text.getStyleClass().add("text");
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        // an empty subtitle takes no line
        subtitle.managedProperty().bind(subtitle.textProperty().isNotEmpty());
        subtitle.textProperty().addListener(obs -> updateLines());
        text.getChildren().addListener((InvalidationListener) obs -> updateLines());
        accessory.getStyleClass().add("accessory");
        // the theme hides the disclosure on Android
        accessory.managedProperty().bind(accessory.visibleProperty().and(Bindings.isNotEmpty(accessory.getChildren())));
        accessory.setMinWidth(Region.USE_PREF_SIZE);
        divider.getStyleClass().add("divider");
        divider.setManaged(false);
        divider.setMouseTransparent(true);
        getChildren().addAll(ripple, leading, text, trailing, accessory, divider);
        gestures = tappable ? Gestures.install(this) : null;
        if (tappable) {
            setAccessibleRole(AccessibleRole.BUTTON);
            addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                pressX = event.getX();
                pressY = event.getY();
            });
            getPseudoClassStates().addListener((SetChangeListener<PseudoClass>) change -> {
                if (change.getElementAdded() == Gestures.ACTIVE && ripple.isVisible()) {
                    ripple.press(pressX, pressY, Motion.isOn(this));
                } else if (change.getElementRemoved() == Gestures.ACTIVE) {
                    ripple.release(Motion.isOn(this));
                }
            });
            addEventHandler(Gestures.CANCELED, event -> ripple.cancel());
        }
    }

    public Gestures gestures() {
        return gestures;
    }

    /**
     * Adds a node below the subtitle, e.g. a progress bar
     */
    public void addLine(Node node) {
        text.getChildren().add(node);
    }

    public final StringProperty titleProperty() {
        return title.textProperty();
    }

    public final String getTitle() {
        return title.getText();
    }

    public final void setTitle(String value) {
        title.setText(value);
    }

    /**
     * The muted line under the title, which an empty one leaves out
     */
    public final StringProperty subtitleProperty() {
        return subtitle.textProperty();
    }

    public final String getSubtitle() {
        return subtitle.getText();
    }

    public final void setSubtitle(String value) {
        subtitle.setText(value);
    }

    /**
     * The title's label, e.g. to let a long title wrap
     */
    public Label getTitleLabel() {
        return title;
    }

    public Label getSubtitleLabel() {
        return subtitle;
    }

    public void setLeading(Node node) {
        leading.getChildren().setAll(node);
    }

    public HBox getTrailing() {
        return trailing;
    }

    public void setSelected(boolean value) {
        pseudoClassStateChanged(SELECTED, value);
    }

    public Accessory getAccessory() {
        return accessoryType;
    }

    public void setAccessory(Accessory value) {
        accessoryType = value;
        accessory.getStyleClass().setAll("accessory");
        switch (value) {
            case NONE -> accessory.getChildren().clear();
            case DISCLOSURE -> accessory.getChildren().setAll(Icons.CHEVRON.create());
            case CHECKMARK -> accessory.getChildren().setAll(Icons.CHECK.create());
            case DETAIL -> accessory.getChildren().setAll(new IconButton(Icons.INFO, () -> {
                if (onDetail != null) {
                    onDetail.run();
                }
            }));
        }
        if (value != Accessory.NONE) {
            accessory.getStyleClass().add(value.name().toLowerCase());
        }
    }

    /**
     * Runs on a tap of the DETAIL accessory, which the row's own tap does not see
     */
    public void onDetail(Runnable action) {
        onDetail = action;
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        ripple.cover(getWidth(), getHeight(), getBackground());
        // under the text, not under the leading icon
        double x = text.getLayoutX();
        double height = divider.prefHeight(-1);
        divider.resizeRelocate(x, getHeight() - height, getWidth() - x, height);
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.TEXT && gestures != null && getAccessibleText() == null) {
            String text = subtitle.getText();
            return text == null || text.isEmpty() ? title.getText() : title.getText() + ", " + text;
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (!Gestures.fire(this, action)) {
            super.executeAccessibleAction(action, parameters);
        }
    }

    private void updateLines() {
        String supporting = subtitle.getText();
        int lines = 1 + (supporting == null || supporting.isEmpty() ? 0 : 1) + (text.getChildren().size() > 2 ? 1 : 0);
        pseudoClassStateChanged(TWO_LINE, lines == 2);
        pseudoClassStateChanged(THREE_LINE, lines == 3);
    }

    private final StackPane leading = new StackPane();
    private final Label title = new Label();
    private final Label subtitle = new Label();
    private final VBox text = new VBox(title, subtitle);
    private final HBox trailing = new HBox();
    private final StackPane accessory = new StackPane();
    private final Region divider = new Region();
    private final Ripple ripple = new Ripple();
    private final Gestures gestures;
    private Accessory accessoryType = Accessory.NONE;
    private Runnable onDetail;
    private double pressX;
    private double pressY;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass TWO_LINE = PseudoClass.getPseudoClass("two-line");
    private static final PseudoClass THREE_LINE = PseudoClass.getPseudoClass("three-line");

}
