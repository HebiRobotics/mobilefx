package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows the parts of a {@link BottomSheet} that stay in place while the content scrolls or is pulled past the end. The
 * surface is behind the viewport. The handle is in front of the top of the viewport, and the footer in front of the
 * bottom. The {@link ScrollingScrollPaneSkin} of the scroll pane around the sheet adds these parts to its children.
 * <p>
 * This matches the sheets in UIKit and Compose.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
final class SheetChrome {

    SheetChrome(BottomSheet sheet, ScrollPane pane) {
        this.sheet = sheet;
        this.pane = pane;
        surface.getStyleClass().add("surface");
        // the clip of the content uses the corners from the stylesheet
        surface.backgroundProperty().addListener(obs -> pane.requestLayout());
        headerSurface.getStyleClass().add("header-surface");
        headerSurface.setManaged(false);
        headerSurface.setMouseTransparent(true);
        headerSurface.setClip(headerClip);
        headerLine.getStyleClass().add("header-line");
        headerLine.setManaged(false);
        headerLine.setMouseTransparent(true);
        // in front of the content, while screen readers still read the handle first
        sheet.getHandle().setViewOrder(-1);
        sheet.getStyleClass().addListener(styled);
        sheet.getStylesheets().addListener(styled);
        updateStyle();
    }

    /**
     * Removes the parts and the listeners once the pane no longer shows the sheet. The app may keep the sheet.
     */
    void uninstall() {
        sheet.getStyleClass().removeListener(styled);
        sheet.getStylesheets().removeListener(styled);
        // a skin that is created later does not show the parts
        pane.getProperties().remove(SheetChrome.class);
        if (children != null) {
            removeFrom(children);
            children = null;
        }
    }

    // Copies the style classes, stylesheets, and accent of the sheet to the pane. They also have to apply to the parts
    // outside of the sheet, and to the overlays that the buttons in these parts show.
    private void updateStyle() {
        var classes = new ArrayList<>(sheet.getStyleClass());
        classes.removeIf("bottom-sheet"::equals);
        styleClasses = replaceStyles(pane.getStyleClass(), styleClasses, classes);
        var sheets = new ArrayList<>(sheet.getStylesheets());
        sheets.remove(MobileTheme.getAccentStylesheet(sheet));
        stylesheets = replaceStyles(pane.getStylesheets(), stylesheets, sheets);
        MobileTheme.copyAccent(sheet, pane);
    }

    // replaces the entries that were copied before, and skips entries that the pane already has
    private static List<String> replaceStyles(List<String> list, List<String> taken, List<String> wanted) {
        wanted.removeIf(each -> list.contains(each) && !taken.contains(each));
        if (!wanted.equals(taken)) {
            list.removeAll(taken);
            list.addAll(wanted);
        }
        return wanted;
    }

    void addTo(ObservableList<Node> children, Region viewport, Rectangle viewportClip) {
        this.children = children;
        this.viewport = viewport;
        this.viewportClip = viewportClip;
        children.addAll(children.indexOf(viewport), List.of(surface, sheet.getHandle()));
        children.addAll(children.indexOf(viewport) + 1, List.of(headerSurface, headerLine, sheet.getFooter()));
    }

    void removeFrom(ObservableList<Node> children) {
        children.removeAll(surface, sheet.getHandle(), headerSurface, headerLine, sheet.getFooter());
        sheet.placeRows();
        setPulled(false);
        // the next skin needs roundClip for a different viewport
        viewport.setClip(viewportClip);
    }

    /**
     * Sets whether the viewport is moved or stretched past an end. The clip of the viewport moves as well, so the pane
     * gets a clip that keeps the corners in place.
     */
    void setPulled(boolean pulled) {
        if (pulled != this.pulled) {
            this.pulled = pulled;
            if (!pulled) {
                pane.setClip(null);
            }
            clipContent();
        }
    }

    void layOut(Region viewport) {
        if (children == null || sheet.getHandle().getParent() != surface.getParent()) {
            // uninstalled, or another pane already shows the sheet
            return;
        }
        double x = viewport.getLayoutX();
        double y = viewport.getLayoutY();
        surface.resizeRelocate(x, y, viewport.getWidth(), viewport.getHeight());
        clipContent();
        x += sheet.snappedLeftInset();
        double width = viewport.getWidth() - sheet.snappedLeftInset() - sheet.snappedRightInset();
        var handle = sheet.getHandle();
        handle.resizeRelocate(x, y + sheet.snappedTopInset(), width, sheet.snapSizeY(handle.prefHeight(width)));
        var footer = sheet.getFooter();
        if (footer.isManaged()) {
            // The footer background extends down through the padding of the sheet for the safe area. Otherwise the
            // content would show below the footer.
            double height = sheet.snapSizeY(footer.prefHeight(width)) + sheet.snappedBottomInset();
            footer.resizeRelocate(x, y + viewport.getHeight() - height, width, height);
        }
    }

    // Clips the content at the round corners of the surface. The clip is a Region, because the top and the bottom
    // corners of a card differ. Without round corners this uses the clip of the skin, since a round clip costs an
    // offscreen pass per frame.
    private void clipContent() {
        var radii = getSurfaceRadii();
        boolean round = !radii.equals(CornerRadii.EMPTY);
        double x = pulled ? viewport.getLayoutX() : 0;
        double y = pulled ? viewport.getLayoutY() : 0;
        if (!radii.equals(clipRadii)) {
            clipRadii = radii;
            roundClip.setBackground(new Background(new BackgroundFill(Color.BLACK, radii, null)));
        }
        roundClip.resizeRelocate(x, y, viewport.getWidth(), viewport.getHeight());
        // a node can only be the clip of one other node
        viewport.setClip(round && !pulled ? roundClip : viewportClip);
        if (pulled) {
            pane.setClip(round ? roundClip : new Rectangle(x, y, viewport.getWidth(), viewport.getHeight()));
        }
    }

    private CornerRadii getSurfaceRadii() {
        var background = surface.getBackground();
        return background == null || background.getFills().isEmpty() ? CornerRadii.EMPTY : background.getFills().getFirst().getRadii();
    }

    // [viewport px] The top of a pinned list header. On Android this is below the handle, because the content in
    // Compose ends there. On iOS it is the top of the sheet behind the grabber, as in UIKit.
    double computeHeaderTop(Region viewport, boolean android) {
        var handle = sheet.getHandle();
        return !android || handle.getParent() != surface.getParent() ? 0
                : handle.getLayoutY() + handle.getHeight() - viewport.getLayoutY();
    }

    // [px] the radius of the round corners that a header at the top of the sheet overlaps, 0 for none
    double getHeaderCornerRadius(boolean android) {
        return android ? 0 : getSurfaceRadii().getTopLeftHorizontalRadius();
    }

    // Places the background of the pinned header, which hides the rows behind it as in UIKit. The next header pushes
    // the pinned header up, but the background stays at the top of the sheet, so the round corners of both still match.
    void layOutHeader(Region viewport, Region header) {
        double height = header.isVisible() ? Math.max(0, header.getLayoutY() + header.getHeight() - viewport.getLayoutY()) : 0;
        headerSurface.resizeRelocate(viewport.getLayoutX(), viewport.getLayoutY(), viewport.getWidth(), height);
        headerClip.setWidth(viewport.getWidth());
        headerClip.setHeight(height);
        layOutHeaderLine(viewport, height);
    }

    // Places the line in the last row of device pixels of the header, as in UIKit. The line moves up with the header
    // and ends at the round corners.
    private void layOutHeaderLine(Region viewport, double height) {
        double pixel = viewport.snapSizeY(0.01);
        double y = viewport.snapPositionY(viewport.getLayoutY() + height) - pixel;
        headerLine.setVisible(y >= viewport.getLayoutY());
        double radius = getHeaderCornerRadius(false);
        double above = Math.max(0, radius - (y - viewport.getLayoutY()));
        double corner = viewport.snapSizeX(radius - Math.sqrt(Math.max(0, radius * radius - above * above)));
        headerLine.resizeRelocate(viewport.getLayoutX() + corner, y, Math.max(0, viewport.getWidth() - 2 * corner), pixel);
    }

    private final BottomSheet sheet;
    private final ScrollPane pane;
    private final Region surface = new Region();
    private final Region headerSurface = new Region();
    private final Rectangle headerClip = new Rectangle();
    private final Region headerLine = new Region();
    private final Region roundClip = new Region();
    private CornerRadii clipRadii;
    // the viewport of the skin and the clip that the skin made for it
    private Region viewport;
    private Rectangle viewportClip;
    private boolean pulled;
    // the children of the pane, null while no skin shows the parts
    private ObservableList<Node> children;
    private final InvalidationListener styled = obs -> updateStyle();
    // the entries that were copied from the sheet to the pane
    private List<String> styleClasses = List.of();
    private List<String> stylesheets = List.of();

}
