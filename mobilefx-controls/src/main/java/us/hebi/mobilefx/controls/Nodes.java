package us.hebi.mobilefx.controls;

import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.transform.Transform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Helpers for nodes in a layout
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

    /** The layout bounds of the node in scene coordinates */
    public static Bounds getSceneBounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    /**
     * Saves a picture of the node as a PNG with the resolution of the window, for example to copy a page from the phone
     * later. Creates missing directories. Has to be called on the FX thread.
     */
    public static Path saveSnapshot(Node node, Path file) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("not on the FX thread: " + Thread.currentThread().getName());
        }
        var window = node.getScene() == null ? null : node.getScene().getWindow();
        double scale = window == null ? 1 : window.getOutputScaleX();
        var params = new SnapshotParameters();
        params.setTransform(Transform.scale(scale, scale));
        var png = PngWriter.encode(node.snapshot(params, null));
        try {
            var parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            return Files.write(file, png);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Nodes() {
    }

}
