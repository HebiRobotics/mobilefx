package us.hebi.mobilefx.controls;

import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.paint.Paint;
import javafx.scene.transform.Transform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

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

    /**
     * Saves the node as it shows now as a PNG in the window's pixels, e.g. a page on the phone to pull off later. FX
     * thread only.
     */
    public static Path saveSnapshot(Node node, Path file) {
        var window = node.getScene() == null ? null : node.getScene().getWindow();
        return saveSnapshot(node, file, window == null ? 1 : window.getOutputScaleX(), null);
    }

    /** Saves the node as a PNG at the scale over the fill, white for null; an opaque fill gives RGB, as the app stores want */
    public static Path saveSnapshot(Node node, Path file, double scale, Paint fill) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("not on the FX thread: " + Thread.currentThread().getName());
        }
        var params = new SnapshotParameters();
        params.setTransform(Transform.scale(scale, scale));
        if (fill != null) {
            params.setFill(fill);
        }
        boolean alpha = fill == null || !fill.isOpaque();
        var png = PngWriter.encode(node.snapshot(params, null), alpha);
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
