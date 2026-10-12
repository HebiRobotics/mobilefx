package us.hebi.graalvm.mobile.controls;

import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * App bar of a page: optional navigation button, title and action buttons. The contextual state
 * turns it into the selection bar ("3 selected") in the accent color.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class TopBar extends HBox {

    public TopBar(String title) {
        getStyleClass().add("top-bar");
        this.title.setText(title);
        this.title.getStyleClass().add("title");
        this.title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(this.title, Priority.ALWAYS);
        this.title.alignmentProperty().addListener(obs -> requestLayout());
        navigation.getStyleClass().add("navigation");
        actions.getStyleClass().add("actions");
        // the title truncates, the buttons keep their size
        navigation.setMinWidth(Region.USE_PREF_SIZE);
        actions.setMinWidth(Region.USE_PREF_SIZE);
        getChildren().addAll(navigation, this.title, actions);
    }

    /**
     * Back or close on the left, null for none
     */
    public TopBar setNavigation(Node button) {
        if (button == null) {
            navigation.getChildren().clear();
        } else {
            navigation.getChildren().setAll(button);
        }
        return this;
    }

    public TopBar setActions(Node... buttons) {
        actions.getChildren().setAll(buttons);
        if (fabAction != null) {
            actions.getChildren().add(fabAction);
        }
        return this;
    }

    // the page's FAB as the last action on iOS, from the shell
    void setFabAction(Node button) {
        actions.getChildren().remove(fabAction);
        fabAction = button;
        if (button != null) {
            actions.getChildren().add(button);
        }
    }

    public void setTitle(String text) {
        title.setText(text);
    }

    /**
     * Another bar in this one's row, e.g. the module's beside the devices list, while this bar keeps
     * the given width. Null for none.
     */
    public void setDetail(TopBar detail, double width) {
        title.prefWidthProperty().unbind();
        if (detail == null) {
            title.setPrefWidth(Region.USE_COMPUTED_SIZE);
            HBox.setHgrow(title, Priority.ALWAYS);
            getChildren().setAll(navigation, title, actions);
            return;
        }
        title.prefWidthProperty().bind(Bindings.createDoubleBinding(
                () -> width - snappedLeftInset() - navigation.getWidth() - actions.getWidth(),
                insetsProperty(), navigation.widthProperty(), actions.widthProperty()));
        HBox.setHgrow(title, Priority.NEVER);
        HBox.setHgrow(detail, Priority.ALWAYS);
        getChildren().setAll(navigation, title, actions, detail);
    }

    /**
     * A centered title (iOS) sits in the middle of the bar like UINavigationBar's, it moves aside or
     * truncates only where the buttons would cover it
     */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        if (title.getAlignment().getHpos() != HPos.CENTER || getChildren().size() != 3) {
            return;
        }
        double left = navigation.getLayoutX() + navigation.getWidth();
        double right = actions.getLayoutX();
        double width = Math.min(title.prefWidth(-1), right - left);
        double center = snappedLeftInset() + (getWidth() - snappedLeftInset() - snappedRightInset()) / 2;
        double x = Math.max(left, Math.min(center - width / 2, right - width));
        title.resizeRelocate(snapPositionX(x), title.getLayoutY(), snapSizeX(width), title.getHeight());
    }

    public void setContextual(boolean value) {
        pseudoClassStateChanged(CONTEXTUAL, value);
    }

    private final StackPane navigation = new StackPane();
    private final Label title = new Label();
    private final HBox actions = new HBox();
    private Node fabAction;

    private static final PseudoClass CONTEXTUAL = PseudoClass.getPseudoClass("contextual");

}
