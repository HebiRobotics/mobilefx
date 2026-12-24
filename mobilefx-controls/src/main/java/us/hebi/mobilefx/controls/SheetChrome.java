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
 * What stays in place in a {@link BottomSheet}'s scroll pane while its content scrolls or is pulled past the end, as in
 * UIKit and Compose. The surface is under the viewport, the handle over its top, and the footer over its bottom. The pane's
 * {@link ScrollingScrollPaneSkin} shows it.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
final class SheetChrome {

    SheetChrome(BottomSheet sheet, ScrollPane pane) {
        this.sheet = sheet;
        this.pane = pane;
        surface.getStyleClass().add("surface");
        // the content's clip has the corners of the stylesheet
        surface.backgroundProperty().addListener(obs -> pane.requestLayout());
        headerSurface.getStyleClass().add("header-surface");
        headerSurface.setManaged(false);
        headerSurface.setMouseTransparent(true);
        headerSurface.setClip(headerClip);
        headerLine.getStyleClass().add("header-line");
        headerLine.setManaged(false);
        headerLine.setMouseTransparent(true);
        // over the content, and read before it
        sheet.getHandle().setViewOrder(-1);
        sheet.getStyleClass().addListener(styled);
        sheet.getStylesheets().addListener(styled);
        updateStyle();
    }

    /**
     * Once the pane no longer shows the sheet, which the app may keep
     */
    void uninstall() {
        sheet.getStyleClass().removeListener(styled);
        sheet.getStylesheets().removeListener(styled);
        // a skin that comes later leaves the sheet alone
        pane.getProperties().remove(SheetChrome.class);
        if (children != null) {
            removeFrom(children);
            children = null;
        }
    }

    // The sheet's style classes, stylesheets, and accent on the pane as well, for the parts beside the sheet and the
    // overlays that their buttons show
    private void updateStyle() {
        var classes = new ArrayList<>(sheet.getStyleClass());
        classes.removeIf("bottom-sheet"::equals);
        styleClasses = replaceStyles(pane.getStyleClass(), styleClasses, classes);
        var sheets = new ArrayList<>(sheet.getStylesheets());
        sheets.remove(MobileTheme.getAccentStylesheet(sheet));
        stylesheets = replaceStyles(pane.getStylesheets(), stylesheets, sheets);
        MobileTheme.copyAccent(sheet, pane);
    }

    // in place of those taken before, without what the pane has itself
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
        // the round one is free for the next skin's viewport
        viewport.setClip(viewportClip);
    }

    /**
     * While the viewport is moved or stretched past an end, with its clip. The corners stay in place, as the pane's clip.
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
            // released, or another pane shows the sheet by now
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
            // its surface down through the sheet's padding for the safe area, or the content would show below it
            double height = sheet.snapSizeY(footer.prefHeight(width)) + sheet.snappedBottomInset();
            footer.resizeRelocate(x, y + viewport.getHeight() - height, width, height);
        }
    }

    // The content ends at the round corners of the surface. A Region, as a card's top and bottom ones differ. The skin's own
    // clip where there are none, since a round one costs an offscreen pass per frame.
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
        // it can be the clip of only one of them
        viewport.setClip(round && !pulled ? roundClip : viewportClip);
        if (pulled) {
            pane.setClip(round ? roundClip : new Rectangle(x, y, viewport.getWidth(), viewport.getHeight()));
        }
    }

    private CornerRadii getSurfaceRadii() {
        var background = surface.getBackground();
        return background == null || background.getFills().isEmpty() ? CornerRadii.EMPTY : background.getFills().getFirst().getRadii();
    }

    // [viewport px] where a sticky header pins: below the handle, as Compose's content ends there, or at the sheet's top
    // under the grabber, as in UIKit
    double computeHeaderTop(Region viewport, boolean android) {
        var handle = sheet.getHandle();
        return !android || handle.getParent() != surface.getParent() ? 0
                : handle.getLayoutY() + handle.getHeight() - viewport.getLayoutY();
    }

    // [px] of the round corners that a header at the sheet's top reaches into
    double getHeaderCornerRadius(boolean android) {
        return android ? 0 : getSurfaceRadii().getTopLeftHorizontalRadius();
    }

    // UIKit's pinned header hides the rows behind it. The fill stays at the sheet's top while the next header pushes the
    // pinned one up, so that its round corners stay on the sheet's.
    void layOutHeader(Region viewport, Region header) {
        double height = header.isVisible() ? Math.max(0, header.getLayoutY() + header.getHeight() - viewport.getLayoutY()) : 0;
        headerSurface.resizeRelocate(viewport.getLayoutX(), viewport.getLayoutY(), viewport.getWidth(), height);
        headerClip.setWidth(viewport.getWidth());
        headerClip.setHeight(height);
        layOutHeaderLine(viewport, height);
    }

    // UIKit's line on the header's last row of device pixels, which goes up with the header and ends at the round corners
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
    // the skin's own
    private Region viewport;
    private Rectangle viewportClip;
    private boolean pulled;
    // of the pane, null before its skin
    private ObservableList<Node> children;
    private final InvalidationListener styled = obs -> updateStyle();
    // of the sheet, on the pane
    private List<String> styleClasses = List.of();
    private List<String> stylesheets = List.of();

}
