package us.hebi.mobilefx.controls;

import javafx.beans.value.ObservableValue;
import javafx.scene.Node;

/**
 * Helpers for the nodes of a layout
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public final class Nodes {

    /** Shows or hides the node and its space in the layout */
    public static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    /** Binds whether the node and its space in the layout are shown */
    public static void bindShown(Node node, ObservableValue<? extends Boolean> shown) {
        node.visibleProperty().bind(shown);
        node.managedProperty().bind(shown);
    }

    private Nodes() {
    }

}
