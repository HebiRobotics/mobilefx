package us.hebi.mobilefx.controls;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Shows the icon and the name of a tab in a large square in the middle of the root, for {@link LargeContentPress}. The
 * icon and the square have a fixed size, and the name uses the text style Title 1. The viewer is on the tooltip layer
 * of the root and does not take any touches.
 * <p>
 * It fades in while it grows a little, and fades out while it shrinks. With Reduce Motion it only fades, and without
 * motion it appears and disappears immediately.
 * <p>
 * Similar to the Large Content Viewer of a tab bar item in UIKit.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
final class LargeContentViewer extends Region {

    LargeContentViewer() {
        getStyleClass().add("large-content-viewer");
        card.getStyleClass().add("card");
        label.getStyleClass().add(TextRole.TITLE_1.getStyleClass());
        card.getChildren().addAll(new Region(), label);
        getChildren().add(card);
        motion.setOnFinished(event -> {
            if (leaving) {
                remove();
            }
        });
    }

    void show(MobileRoot root, Shell.Tab tab) {
        boolean fresh = getParent() == null;
        setTab(tab);
        leaving = false;
        MobileRoot.inheritStyle(this, tab.button);
        root.show(MobileRoot.Layer.TOOLTIP, this);
        if (fresh) {
            double scale = Motion.isReduced(this) ? 1 : IN_FROM;
            card.setOpacity(0);
            card.setScaleX(scale);
            card.setScaleY(scale);
        }
        play(1, 1, Motion.LARGE_CONTENT_IN);
    }

    // changes the tab in place, without an animation
    void setTab(Shell.Tab tab) {
        if (tab == this.tab) {
            return;
        }
        this.tab = tab;
        card.getChildren().set(0, tab.icon == null ? new Region() : tab.icon.create());
        label.setText(tab.text);
    }

    void hide() {
        if (!isShowing()) {
            return;
        }
        leaving = true;
        play(0, Motion.isReduced(this) ? 1 : OUT_TO, Motion.LARGE_CONTENT_OUT);
    }

    // false once it starts to leave
    boolean isShowing() {
        return getParent() != null && !leaving;
    }

    Region getCard() {
        return card;
    }

    Label getLabel() {
        return label;
    }

    private void play(double opacity, double scale, Duration duration) {
        motion.stop();
        if (!Motion.isAnimated(this)) {
            card.setOpacity(opacity);
            card.setScaleX(scale);
            card.setScaleY(scale);
            if (leaving) {
                remove();
            }
            return;
        }
        motion.getKeyFrames().setAll(new KeyFrame(duration,
                new KeyValue(card.opacityProperty(), opacity),
                new KeyValue(card.scaleXProperty(), scale),
                new KeyValue(card.scaleYProperty(), scale)));
        motion.playFromStart();
    }

    private void remove() {
        leaving = false;
        tab = null;
        MobileRoot.of(this).hide(MobileRoot.Layer.TOOLTIP, this);
    }

    @Override
    protected void layoutChildren() {
        double width = snapSizeX(card.prefWidth(-1));
        double height = snapSizeY(card.prefHeight(width));
        card.resizeRelocate(snapPositionX((getWidth() - width) / 2), snapPositionY((getHeight() - height) / 2), width, height);
    }

    private final VBox card = new VBox();
    private final Label label = new Label();
    private final Timeline motion = new Timeline();
    private Shell.Tab tab;
    private boolean leaving;

    // the size is 214 pt of 220 pt as it starts to fade in, and 209 pt once it has faded out
    private static final double IN_FROM = 0.97;
    private static final double OUT_TO = 0.95;

}
