package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.stage.WindowEvent;

/**
 * A long-press tooltip on the tooltip layer of a {@link MobileRoot} instead of in its window. It shows the stock
 * Tooltip's text and graphic in a label with its style classes. The label is centered above its node, otherwise
 * below it, inside the root, where {@link TooltipPress} puts the window. The Tooltip still fires its showing, shown,
 * hiding, and hidden events as from its window, but its isShowing() stays false.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class SceneTooltip extends Region implements BackClosable {

    /**
     * @param onClose hides it for back
     */
    SceneTooltip(Tooltip tooltip, Node owner, Runnable onClose) {
        this.tooltip = tooltip;
        this.owner = owner;
        this.onClose = onClose;
        // as large as the root, so it takes no tap, as its window does not
        setMouseTransparent(true);
        label.setAccessibleRole(AccessibleRole.TOOLTIP);
        getChildren().add(label);
    }

    void show(MobileRoot root) {
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_SHOWING));
        // as the label of its window (TooltipSkin), except for the font, which CSS sets on the label itself here
        label.getStyleClass().setAll(tooltip.getStyleClass());
        label.getStyleClass().add(TextRole.FOOTNOTE.getStyleClass());
        label.setStyle(tooltip.getStyle());
        label.setId(tooltip.getId());
        label.textProperty().bind(tooltip.textProperty());
        label.graphicProperty().bind(tooltip.graphicProperty());
        label.setContentDisplay(tooltip.getContentDisplay());
        label.setGraphicTextGap(tooltip.getGraphicTextGap());
        label.setTextAlignment(tooltip.getTextAlignment());
        label.setTextOverrun(tooltip.getTextOverrun());
        label.setWrapText(tooltip.isWrapText());
        label.setMinSize(tooltip.getMinWidth(), tooltip.getMinHeight());
        label.setPrefSize(tooltip.getPrefWidth(), tooltip.getPrefHeight());
        label.setMaxSize(tooltip.getMaxWidth(), tooltip.getMaxHeight());
        MobileRoot.inheritStyle(this, owner);
        root.show(MobileRoot.Layer.TOOLTIP, this);
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_SHOWN));
    }

    void close() {
        if (!isShowing()) {
            return;
        }
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_HIDING));
        MobileRoot.of(this).hide(MobileRoot.Layer.TOOLTIP, this);
        label.textProperty().unbind();
        label.graphicProperty().unbind();
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_HIDDEN));
    }

    @Override
    public boolean isShowing() {
        return getParent() != null;
    }

    @Override
    public void hide() {
        onClose.run();
    }

    Label getLabel() {
        return label;
    }

    @Override
    protected void layoutChildren() {
        double width = Math.min(snapSizeX(label.prefWidth(-1)), getWidth());
        double height = Math.min(snapSizeY(label.prefHeight(width)), getHeight());
        Bounds bounds = sceneToLocal(Nodes.getSceneBounds(owner));
        double above = bounds.getMinY() - TooltipPress.GAP - height;
        double x = bounds.getCenterX() - width / 2;
        // above only if the label stays out of the status bar, otherwise below
        var safe = Shell.findSafeArea(owner);
        double y = above >= (safe == null ? 0 : safe.getTop()) ? above : bounds.getMaxY() + TooltipPress.GAP;
        // inside the root, as the window stays on the screen
        x = Math.max(0, Math.min(x, getWidth() - width));
        y = Math.max(0, Math.min(y, getHeight() - height));
        label.resizeRelocate(snapPositionX(x), snapPositionY(y), width, height);
    }

    private final Tooltip tooltip;
    private final Node owner;
    private final Runnable onClose;
    private final Label label = new Label();

}
