package us.hebi.graalvm.mobile.controls;

import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;

import java.util.ArrayList;
import java.util.List;

/**
 * A finger past the end of a stock menu that scrolls, which moves its rows by UIScrollView's rubber band in
 * the iOS theme and stretches them like Android 12's EdgeEffect in the Android one, and springs them back at
 * the lift as {@link Scrolling} does a list. The rows take the transform, the box they are in clips them to
 * the menu.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class MenuOverscroll {

    MenuOverscroll(ContextMenu menu) {
        this.menu = menu;
        shown();
    }

    /**
     * Takes up the theme's platform, the rows are at rest whenever the menu shows
     */
    void shown() {
        android = MobileTheme.getPlatform() == MobileOs.ANDROID;
    }

    /**
     * The finger catches a spring where it is
     */
    void pressed() {
        bounce.stop();
        held = true;
        past = android ? overscroll : Scrolling.rubberBandOvershoot(overscroll, viewport());
    }

    /**
     * Scrolls the menu by the finger's pixels, positive toward the end, and past the edge where it stops
     */
    void scrollBy(double pixels) {
        if (past != 0) {
            // back toward the rows takes the overscroll first
            double next = past + pixels;
            if (next * past > 0) {
                past = next;
                show(android ? past : Scrolling.rubberBand(past, viewport()));
                return;
            }
            past = 0;
            show(0);
            pixels = next;
        }
        var box = box();
        if (box == null) {
            MenuDrag.scroll(menu, -pixels);
            return;
        }
        double before = rowsY(box);
        MenuDrag.scroll(menu, -pixels);
        // where the rows went, the menu lays them out and hides an arrow at an end only in its next layout
        ((Parent) menu.getSkin().getNode()).layout();
        double rest = pixels + rowsY(box) - before;
        if (rest * pixels > 0 && atEdge(pixels) && Motion.isOn(box) && viewport() > 0) {
            past = rest;
            show(android ? past : Scrolling.rubberBand(past, viewport()));
        }
    }

    /**
     * Springs the rows back to the edge from rest, jumps under reduced motion
     */
    void released() {
        if (!held) {
            return;
        }
        held = false;
        past = 0;
        if (overscroll == 0) {
            return;
        }
        if (!Motion.isOn(menu.getSkin().getNode())) {
            show(0);
            return;
        }
        side = Math.signum(overscroll);
        bounce.set(overscroll);
        bounce.animateTo(android ? Motion.STRETCH : Motion.BOUNCE, 0, 0);
    }

    /**
     * At rest without a spring, e.g. when the menu hides
     */
    void reset() {
        bounce.stop();
        held = false;
        past = 0;
        show(0);
    }

    private void bounced(double value) {
        // the stretch's spring passes the edge a little
        if (value * side < 0) {
            bounce.stop();
            show(0);
        } else {
            show(value);
        }
    }

    /**
     * @param value pixels past the end, negative past the start, the rows' offset on iOS and the stretch's
     *              pull on Android
     */
    private void show(double value) {
        overscroll = value;
        if (value == 0) {
            for (int i = 0; i < rows.size(); i++) {
                rows.get(i).getTransforms().remove(android ? scales.get(i) : shift);
            }
            cache(false);
            rows.clear();
            scales.clear();
            return;
        }
        var box = box();
        if (box == null) {
            return;
        }
        if (rows.isEmpty()) {
            for (Node row : box.getChildrenUnmodifiable()) {
                rows.add(row);
                if (android) {
                    var scale = new Scale();
                    scales.add(scale);
                    row.getTransforms().add(scale);
                } else {
                    row.getTransforms().add(shift);
                }
            }
            cache(android);
        }
        if (android) {
            double dimension = viewport();
            double scale = 1 + Scrolling.stretch(value, dimension);
            double pivot = Scrolling.stretchPivot(value, clip().getY(), dimension);
            for (int i = 0; i < rows.size(); i++) {
                scales.get(i).setY(scale);
                scales.get(i).setPivotY(pivot - rows.get(i).getLayoutY());
            }
        } else {
            shift.setY(-value);
        }
    }

    // a stretch repaints the rows at each scale, cached ones scale a texture, see Scrolling.cache
    private void cache(boolean on) {
        if (!on) {
            for (Node row : cached) {
                row.setCache(false);
                row.setCacheHint(CacheHint.DEFAULT);
            }
            cached.clear();
            return;
        }
        for (Node row : rows) {
            // one the app caches itself stays as it is
            if (!row.isCache()) {
                row.setCacheHint(CacheHint.SCALE);
                row.setCache(true);
                cached.add(row);
            }
        }
    }

    // the stock menu's box of rows, which ContextMenuContent clips and moves for its scroll
    private Parent box() {
        if (menu.getSkin() == null || menu.getSkin().getNode() == null) {
            return null;
        }
        var row = menu.getSkin().getNode().lookup(".menu-item");
        return row == null || !(row.getParent().getClip() instanceof Rectangle) ? null : row.getParent();
    }

    private Rectangle clip() {
        return (Rectangle) box().getClip();
    }

    // the menu's height that shows rows
    private double viewport() {
        var box = box();
        return box == null ? 0 : clip().getHeight();
    }

    private static double rowsY(Parent box) {
        return box.getChildrenUnmodifiable().isEmpty() ? 0 : box.getChildrenUnmodifiable().get(0).getLayoutY();
    }

    // the arrow that way has hidden at the end
    private boolean atEdge(double pixels) {
        for (Node arrow : menu.getSkin().getNode().lookupAll(".scroll-arrow")) {
            if (arrow.isVisible() && (arrow.lookup(".menu-down-arrow") != null) == pixels > 0) {
                return false;
            }
        }
        return true;
    }

    private final ContextMenu menu;
    private boolean android;
    private final SpringTransition bounce = new SpringTransition(BOUNCE_PRECISION, this::bounced);
    private final Translate shift = new Translate();
    private final List<Node> rows = new ArrayList<>();
    private final List<Scale> scales = new ArrayList<>();
    private final List<Node> cached = new ArrayList<>();
    private boolean held;
    // finger pixels past the edge, positive past the end
    private double past;
    private double overscroll;
    private double side;

    private static final double BOUNCE_PRECISION = 0.5;

}
