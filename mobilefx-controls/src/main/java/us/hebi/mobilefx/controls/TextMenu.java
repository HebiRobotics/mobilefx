package us.hebi.mobilefx.controls;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Popup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The edit menu of a text control. It is a row above the selection or the caret, or below it if the row does not fit
 * above. If the row fits on neither side above the keyboard, it covers the selection.
 * <p>
 * On iOS it looks like the edit menu of UIKit, a dark bar with hairlines between the items. On Android it looks like
 * the floating text selection toolbar of Material. The style classes are "text-menu" for the bar, "item" for the items,
 * and "hairline" for the lines.
 * <p>
 * The menu shows on the menu layer of the {@link MobileRoot} above the control, above the text handles and below the
 * lens. The shadow takes no presses there, so a touch on a handle next to the menu still reaches the handle. A tap
 * elsewhere, back, and a navigation close the menu, and the tap still reaches the node under the finger. Without a root
 * the menu is a Popup, which keeps the window clear of the handles.
 * <p>
 * Items that do not fit the width are on additional pages or in an overflow:
 * <ul>
 * <li>iOS: The chevrons of UIKit (style class "pager") switch between the pages in place.</li>
 * <li>Android: The overflow button (style class "more") replaces the row with a column of the remaining items (style
 * class "overflow") and a back arrow (style class "back"). This follows FloatingToolbar in AOSP from platform knowledge
 * and is not measured.</li>
 * </ul>
 * The column keeps the end of the row. If the row is above the selection and the column fits there as well, it opens up
 * from the bottom edge of the row. Otherwise it opens down from the top edge. If the column does not fit in that
 * direction, it opens in the other one or in the one with more room, and moves into the visible area. A column that is
 * taller than the visible area is cut off at the bottom. The back arrow is at the edge where the column starts, on the
 * start side. A right-to-left scene mirrors the column and the arrow, like in AOSP.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class TextMenu {

    TextMenu() {
        bar.getStyleClass().add("text-menu");
        next = createPagerButton(true);
        previous = createPagerButton(false);
        more = createOverflowButton(true);
        back = createOverflowButton(false);
        column.getStyleClass().add("overflow");
        // cuts off a column that is limited to the visible area
        column.setMinHeight(0);
        var cut = new Rectangle();
        cut.widthProperty().bind(column.widthProperty());
        cut.heightProperty().bind(column.heightProperty());
        column.setClip(cut);
        fade.setNode(bar);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        popup.setConsumeAutoHidingEvents(false);
        // The scene of a right-to-left Popup mirrors around the width that it had first and never changes it, so the
        // bar mirrors itself.
        popup.getScene().setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        LayoutHooks.install(host, null, this::placeOnLayer);
        LayoutHooks.install(bar, this::fillWindow, this::placeWindow);
    }

    /**
     * @param line   [control px] the lines at the ends of the selection or of the caret
     * @param around [control px] the same lines including the handles, which the menu stays clear of
     * @param items  the labels and their actions in order, an empty map hides the menu
     * @param ios    whether to use the hairlines, the distances, and the fade of UIKit
     */
    void show(TextInputControl control, Bounds line, Bounds around, Map<String, Runnable> items, boolean ios) {
        var scene = control.getScene();
        if (items.isEmpty() || scene == null || scene.getWindow() == null || line == null || around == null) {
            hide();
            return;
        }
        this.items.clear();
        for (var item : items.entrySet()) {
            var label = Gestures.createButtonLabel(item.getKey());
            label.getStyleClass().add("item");
            label.setMinWidth(Region.USE_PREF_SIZE);
            if (!ios) {
                // as wide as the overflow column
                label.setMaxWidth(Double.MAX_VALUE);
            }
            Gestures.install(label).onTap(() -> {
                hide();
                item.getValue().run();
            });
            this.items.add(label);
        }
        // on iOS there is a hairline after the back chevron, before each item except the first, and before the forward
        // chevron
        hairlines.clear();
        if (ios) {
            for (int i = 0; i <= this.items.size(); i++) {
                hairlines.add(createHairline());
            }
        }
        this.control = control;
        this.line = line;
        this.around = around;
        this.ios = ios;
        page = 0;
        overflowing = false;
        kept = false;
        setChildren();
        place();
    }

    private void place() {
        var root = MobileRoot.of(control);
        if (root == null) {
            showInWindow(control, control.localToScreen(around), ios);
        } else {
            showOnLayer(root, control);
        }
    }

    // shows another page of items in place, like UIKit
    private void changePage(int pages) {
        page += pages;
        if (root == null && popup.isShowing()) {
            // the styled bar fills the page in the next pulse
            windowPhase = WINDOW_FILLING;
            Platform.requestNextPulse();
            return;
        }
        place();
    }

    // shows the overflow with the remaining items in place of the row, or the row again, like AOSP
    private void setOverflowOpen(boolean open) {
        overflowing = open;
        if (open) {
            var children = new ArrayList<Node>(items.subList(overflowFrom, items.size()));
            children.forEach(item -> Nodes.setShown(item, true));
            children.add(back);
            column.getChildren().setAll(children);
            kept = true;
            bar.getChildren().setAll(column);
        } else {
            setChildren();
        }
        if (root == null && popup.isShowing()) {
            // The moved items get their style in the next pulse. The bar fills the row in the pulse after that.
            windowPhase = WINDOW_STYLING;
            Platform.requestNextPulse();
            return;
        }
        place();
    }

    // Adds the items to the bar. On iOS this includes the chevrons and hairlines, and fill shows one page of them. On
    // Android it includes the overflow button.
    private void setChildren() {
        bar.setMaxHeight(Region.USE_COMPUTED_SIZE);
        if (!ios) {
            var children = new ArrayList<Node>(items);
            children.add(more);
            bar.getChildren().setAll(children);
            return;
        }
        var children = new ArrayList<Node>();
        children.add(previous);
        children.add(hairlines.get(0));
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                children.add(hairlines.get(i));
            }
            children.add(items.get(i));
        }
        children.add(hairlines.get(items.size()));
        children.add(next);
        bar.getChildren().setAll(children);
    }

    /**
     * Shows the items in the bar. On iOS it shows as many as fit, with a chevron to the next page at the end and a
     * chevron to the previous page at the start. On Android it shows the row or the overflow. This uses the sizes of
     * the CSS pass, so it has to be called during the layout.
     *
     * @param available [px] the max width of the bar
     */
    private void fill(double available) {
        if (!ios) {
            if (!overflowing) {
                fillRow(available);
            } else {
                chooseOverflowDirection();
            }
            return;
        }
        double hairline = hairlines.get(0).prefWidth(-1);
        double pager = Math.max(next.prefWidth(-1), previous.prefWidth(-1));
        double insets = bar.snappedLeftInset() + bar.snappedRightInset();
        double[] widths = items.stream().mapToDouble(item -> item.prefWidth(-1)).toArray();
        // the index of the first item on each page
        var starts = new ArrayList<Integer>();
        for (int start = 0; start < widths.length; ) {
            starts.add(start);
            double width = insets + (start > 0 ? pager + hairline : 0) + widths[start];
            int end = start + 1;
            while (end < widths.length && width + hairline + widths[end] + (end + 1 < widths.length ? hairline + pager : 0) <= available) {
                width += hairline + widths[end];
                end++;
            }
            start = end;
        }
        page = Math.max(0, Math.min(page, starts.size() - 1));
        int from = starts.get(page);
        int to = page + 1 < starts.size() ? starts.get(page + 1) : items.size();
        Nodes.setShown(previous, page > 0);
        Nodes.setShown(hairlines.get(0), page > 0);
        for (int i = 0; i < items.size(); i++) {
            Nodes.setShown(items.get(i), i >= from && i < to);
            if (i > 0) {
                Nodes.setShown(hairlines.get(i), i > from && i < to);
            }
        }
        Nodes.setShown(hairlines.get(items.size()), to < items.size());
        Nodes.setShown(next, to < items.size());
    }

    // The first items that fit next to the overflow button, like layoutMainPanelItems in FloatingToolbar. The last item
    // can also take the space of the button, because the button is not needed then.
    private void fillRow(double available) {
        double width = available - bar.snappedLeftInset() - bar.snappedRightInset();
        double button = more.prefWidth(-1);
        int fit = 0;
        while (fit < items.size()) {
            double item = items.get(fit).prefWidth(-1);
            boolean last = fit == items.size() - 1;
            if (item > width - button && !(last && item <= width)) {
                break;
            }
            width -= item;
            fit++;
        }
        overflowFrom = fit;
        for (int i = 0; i < items.size(); i++) {
            Nodes.setShown(items.get(i), i < fit);
        }
        Nodes.setShown(more, fit < items.size());
    }

    // The direction of the overflow, like in FloatingToolbar. It opens up if the row is above the selection, or in the
    // other direction if it only fits there. If it fits in neither direction, it uses the one with more room. An
    // overflow that is taller than the visible area opens down and is cut off. The back arrow is at the edge of the row
    // where the overflow starts.
    private void chooseOverflowDirection() {
        double height = bar.prefHeight(-1);
        double up = row.getMaxY() - rowTop;
        double down = rowBottom - row.getMinY();
        if (height > rowBottom - rowTop) {
            upwards = false;
        } else if ((height <= up) != (height <= down)) {
            upwards = height <= up;
        } else {
            upwards = height <= up ? placedAbove : up > down;
        }
        bar.setMaxHeight(rowBottom - rowTop);
        var children = column.getChildren();
        if ((children.get(children.size() - 1) == back) != upwards) {
            children.remove(back);
            children.add(upwards ? children.size() : 0, back);
        }
    }

    // [px] The position of the overflow at the end of the row, either up from the bottom edge or down from the top
    // edge. It moves into the visible area if it does not fit. Without the overflow this is the previous position of
    // the row. In a right-to-left window the end is the left edge on the screen. On a layer it is always the right
    // edge, because the layer is mirrored.
    private Point2D computePositionAtRow(double width, double height, double left, double right, boolean endLeft) {
        double x = endLeft ? Math.min(right - width, Math.max(left, row.getMinX())) : Math.max(left, Math.min(row.getMaxX(), right) - width);
        if (!overflowing) {
            return new Point2D(x, row.getMinY());
        }
        double y = upwards ? row.getMaxY() - height : row.getMinY();
        return new Point2D(x, Math.max(rowTop, Math.min(y, rowBottom - height)));
    }

    private static Region createHairline() {
        var hairline = new Region();
        hairline.getStyleClass().add("hairline");
        return hairline;
    }

    // The chevron item of UIKit. The stylesheet turns the same glyph for the back chevron, and a right-to-left bar
    // mirrors it.
    private Label createPagerButton(boolean forward) {
        var pager = Gestures.createButtonLabel(null);
        pager.getStyleClass().addAll("item", "pager", forward ? "next" : "previous");
        pager.setGraphic(Icons.CHEVRON.create());
        pager.setMinWidth(Region.USE_PREF_SIZE);
        pager.setAccessibleText(Messages.get(forward ? "edit.more.ios" : "edit.previous.ios"));
        Gestures.install(pager).onTap(() -> changePage(forward ? 1 : -1));
        return pager;
    }

    // the overflow button of AOSP (more_vert), or the back arrow that returns to the row
    private Label createOverflowButton(boolean open) {
        var button = Gestures.createButtonLabel(null);
        button.getStyleClass().addAll("item", open ? "more" : "back");
        var icon = open ? Icons.MORE : Icons.ARROW_BACK;
        button.setGraphic(icon.create());
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setAccessibleText(Messages.get(open ? "edit.more.android" : "edit.close-overflow.android"));
        Gestures.install(button).onTap(() -> setOverflowOpen(open));
        return button;
    }

    private void showOnLayer(MobileRoot root, TextInputControl control) {
        boolean appears = this.root != root;
        if (appears) {
            hide();
            this.root = root;
            owner = control;
            popup.getContent().clear();
            bar.setNodeOrientation(NodeOrientation.INHERIT);
            // with pickOnBounds the whole shadow would take presses
            bar.setPickOnBounds(false);
            host.set(bar);
            MobileRoot.inheritStyle(host, control);
            root.show(MobileRoot.Layer.MENU, host);
            filtered = control.getScene();
            filtered.addEventFilter(MouseEvent.MOUSE_PRESSED, pressedInScene);
            filtered.addEventFilter(MouseEvent.MOUSE_RELEASED, releasedInScene);
        }
        tapping = false;
        // The layout of the host selects a page that fits. The bar is placed next to the selection after that, once the
        // text is laid out.
        paging = true;
        placing = true;
        host.requestLayout();
        fade.stop();
        if (appears && this.ios && Motion.isAnimated(control)) {
            bar.setOpacity(0);
            fade.setDuration(Motion.IOS_TEXT_MENU_FADE);
            fade.setFromValue(0);
            fade.setToValue(1);
            fade.play();
        } else {
            bar.setOpacity(1);
        }
    }

    // above or below the selection, in the post-layout hook
    private void placeOnLayer() {
        if (!placing || root == null) {
            return;
        }
        placing = false;
        var layer = root.getLayer(MobileRoot.Layer.MENU);
        double width = bar.getWidth();
        double height = bar.getHeight();
        if (kept) {
            var at = computePositionAtRow(width, height, ANDROID_SIDE_MARGIN, layer.getWidth() - ANDROID_SIDE_MARGIN, false);
            bar.relocate(layer.snapPositionX(at.getX()), layer.snapPositionY(at.getY()));
            return;
        }
        var safe = MobileTheme.getSafeArea(control);
        double shownTop = layer.sceneToLocal(0, safe.getTop()).getY();
        double shownBottom = Math.min(layer.sceneToLocal(root.localToScene(0, root.getHeight() - root.getKeyboardOverlap())).getY(),
                layer.sceneToLocal(0, control.getScene().getHeight() - safe.getBottom()).getY());
        double top = Math.max(MARGIN, shownTop + MARGIN);
        double bottom = Math.min(layer.getHeight(), shownBottom) - MARGIN;
        // Both platforms use the visible part of the selection. If the keyboard covers the selection, the menu sits on
        // the keyboard.
        Bounds text = limitTo(layer.sceneToLocal(control.localToScene(line)), shownTop, shownBottom);
        Bounds handles = limitTo(layer.sceneToLocal(control.localToScene(around)), shownTop, shownBottom);
        // clear of the line and of the handles, whichever is farther
        double above = !ios ? ANDROID_LINE_ABOVE : control instanceof TextArea && control.getSelection().getLength() > 0 ? IOS_AREA_RANGE_ABOVE : IOS_LINE_ABOVE;
        double y = Math.min(text.getMinY() - above, handles.getMinY() - (ios ? IOS_HANDLE_ABOVE : ANDROID_HANDLE_ABOVE)) - height;
        placedAbove = y >= top;
        if (y < top) {
            y = Math.max(text.getMaxY() + (ios ? IOS_LINE_BELOW : ANDROID_LINE_BELOW), handles.getMaxY() + (ios ? IOS_HANDLE_BELOW : ANDROID_HANDLE_BELOW));
            if (y + height > bottom) {
                y = ios ? Math.min(bottom - height, text.getCenterY() - height / 2) : shownTop + ANDROID_NEITHER_BELOW_TOP;
                y = Math.max(top, y);
            }
        }
        double side = ios ? MARGIN : ANDROID_SIDE_MARGIN;
        double x = Math.max(side, Math.min(handles.getCenterX() - width / 2, layer.getWidth() - side - width));
        bar.relocate(layer.snapPositionX(x), layer.snapPositionY(y));
        row = new BoundingBox(bar.getLayoutX(), bar.getLayoutY(), width, height);
        rowTop = top;
        rowBottom = bottom;
    }

    // [layer px] limits the bounds to the area from the top of the safe area to the keyboard. A line outside becomes
    // the edge of that area.
    private static Bounds limitTo(Bounds bounds, double from, double to) {
        double minY = Math.min(to, Math.max(from, bounds.getMinY()));
        double maxY = Math.min(to, Math.max(from, bounds.getMaxY()));
        return new BoundingBox(bounds.getMinX(), minY, bounds.getWidth(), maxY - minY);
    }

    // the window is larger than the bar by the shadow, which takes the presses there
    private void showInWindow(TextInputControl control, Bounds anchor, boolean ios) {
        if (root != null) {
            hide();
        }
        if (!popup.getContent().contains(bar)) {
            host.set(null);
            bar.setPickOnBounds(true);
            bar.setOpacity(1);
            bar.setNodeOrientation(control.getScene().getEffectiveNodeOrientation());
            popup.getContent().add(bar);
        }
        if (!popup.isShowing()) {
            popup.show(control, anchor.getCenterX(), anchor.getMinY());
        }
        // The window is hidden in the frame that styles the bar. The next frame fills the page before the CSS pass,
        // sizes the bar in the layout, and then places the window.
        windowAnchor = anchor;
        windowPhase = WINDOW_STYLING;
        bar.setOpacity(0);
    }

    // pre-layout hook on the scene of the bar
    private void fillWindow() {
        if (windowPhase == WINDOW_FILLING) {
            windowPhase = WINDOW_PLACING;
            fill(control.getScene().getWidth() - 2 * (ios ? MARGIN : ANDROID_SIDE_MARGIN));
        }
    }

    // post-layout hook on the scene of the bar
    private void placeWindow() {
        if (windowPhase == WINDOW_STYLING) {
            windowPhase = WINDOW_FILLING;
            Platform.requestNextPulse();
        } else if (windowPhase == WINDOW_PLACING) {
            windowPhase = WINDOW_NONE;
            placeWindow(control, windowAnchor, ios);
            bar.setOpacity(1);
        }
    }

    private void placeWindow(TextInputControl control, Bounds anchor, boolean ios) {
        var scene = control.getScene();
        var window = scene.getWindow();
        double sceneX = window.getX() + scene.getX();
        double sceneY = window.getY() + scene.getY();
        double width = bar.getWidth();
        double height = bar.getHeight();
        var safe = MobileTheme.getSafeArea(control);
        double top = sceneY + safe.getTop() + MARGIN;
        double bottom = sceneY + scene.getHeight() - safe.getBottom() - MARGIN;
        // the origin of a right-to-left bar is the right edge on the screen
        var shown = bar.localToScreen(bar.getLayoutBounds());
        if (kept) {
            boolean rightToLeft = bar.getEffectiveNodeOrientation() == NodeOrientation.RIGHT_TO_LEFT;
            var at = computePositionAtRow(width, height, sceneX + ANDROID_SIDE_MARGIN, sceneX + scene.getWidth() - ANDROID_SIDE_MARGIN, rightToLeft);
            popup.setAnchorX(popup.getAnchorX() + at.getX() - shown.getMinX());
            popup.setAnchorY(popup.getAnchorY() + at.getY() - shown.getMinY());
            return;
        }
        var drawn = bar.getBoundsInLocal();
        double y = anchor.getMinY() - Math.max(GAP, drawn.getMaxY() - height) - height;
        placedAbove = y >= top;
        if (y < top) {
            y = anchor.getMaxY() + Math.max(GAP, -drawn.getMinY());
        }
        double side = ios ? MARGIN : ANDROID_SIDE_MARGIN;
        double x = Math.max(sceneX + side, Math.min(anchor.getCenterX() - width / 2, sceneX + scene.getWidth() - side - width));
        popup.setAnchorX(popup.getAnchorX() + x - shown.getMinX());
        popup.setAnchorY(popup.getAnchorY() + y - shown.getMinY());
        row = new BoundingBox(x, y, width, height);
        rowTop = top;
        rowBottom = bottom;
    }

    void hide() {
        windowPhase = WINDOW_NONE;
        if (popup.isShowing()) {
            popup.hide();
        }
        if (root != null) {
            fade.stop();
            filtered.removeEventFilter(MouseEvent.MOUSE_PRESSED, pressedInScene);
            filtered.removeEventFilter(MouseEvent.MOUSE_RELEASED, releasedInScene);
            filtered = null;
            root.hide(MobileRoot.Layer.MENU, host);
            root = null;
            owner = null;
        }
    }

    boolean isShowing() {
        return popup.isShowing() || root != null;
    }

    // A tap elsewhere closes the menu at the lift and still reaches the node under the finger. TextTouch handles a tap
    // on the text or on a handle. It closes the menu itself and knows that it was open. A drag that scrolls the text
    // hides the menu only while the text moves (TextTouch).
    private void onScenePressed(MouseEvent event) {
        for (Node node = event.getTarget() instanceof Node target ? target : null; node != null; node = node.getParent()) {
            if (node == bar || node == owner || node.getStyleClass().contains("text-handle")) {
                return;
            }
        }
        tapping = true;
    }

    private void onSceneReleased(MouseEvent event) {
        if (tapping) {
            hide();
        }
    }

    // fills the menu layer, picked only on the bar
    private final class MenuLayer extends Region implements BackClosable {

        MenuLayer() {
            setPickOnBounds(false);
        }

        void set(Node content) {
            if (content == null) {
                getChildren().clear();
            } else {
                getChildren().setAll(content);
            }
        }

        // Shows the page that fits, based on the sizes from the CSS pass of this pulse. The bar is placed after the
        // layout.
        @Override
        protected void layoutChildren() {
            if (paging) {
                paging = false;
                fill(getWidth() - 2 * (ios ? MARGIN : ANDROID_SIDE_MARGIN));
                bar.autosize();
            }
        }

        @Override
        public boolean isShowing() {
            return root != null;
        }

        @Override
        public void hide() {
            TextMenu.this.hide();
        }

    }

    private final Popup popup = new Popup();
    private final HBox bar = new HBox();
    private final MenuLayer host = new MenuLayer();
    private final FadeTransition fade = new FadeTransition();
    private final EventHandler<MouseEvent> pressedInScene = this::onScenePressed;
    private final EventHandler<MouseEvent> releasedInScene = this::onSceneReleased;
    private final List<Label> items = new ArrayList<>();
    private final List<Region> hairlines = new ArrayList<>();
    private final Label next;
    private final Label previous;
    private final Label more;
    private final Label back;
    private final VBox column = new VBox();
    // the arguments of show, which are used again when the page changes
    private TextInputControl control;
    private Bounds line;
    private Bounds around;
    // the current page on iOS, each show starts with the first one
    private int page;
    // whether the Android overflow is open, the first item in it, and whether the row was last placed above the
    // selection
    private boolean overflowing;
    private int overflowFrom;
    private boolean placedAbove;
    // [layer or screen px] The position of the row and the visible area around it. They stay the same once the overflow
    // was opened, for the overflow and for the row after it. Also the direction of the overflow.
    private Bounds row;
    private double rowTop;
    private double rowBottom;
    private boolean kept;
    private boolean upwards;
    // while it shows on a layer
    private MobileRoot root;
    private TextInputControl owner;
    private Scene filtered;
    private boolean ios;
    // a press elsewhere that closes the menu at its lift
    private boolean tapping;
    // whether the next layout fills a page, and whether the bar is placed after it
    private boolean paging;
    private boolean placing;
    // the steps until the Popup is placed, and the bounds of the selection on the screen
    private int windowPhase;
    private Bounds windowAnchor;

    private static final int WINDOW_NONE = 0;
    private static final int WINDOW_STYLING = 1;
    private static final int WINDOW_FILLING = 2;
    private static final int WINDOW_PLACING = 3;
    // between the window and the text or a handle
    private static final double GAP = 8;
    // from the edges of the scene
    static final double MARGIN = 8;
    // FloatingToolbar in AOSP from the sides of the screen, measured on Android 13 as 15 to 16 dp
    private static final double ANDROID_SIDE_MARGIN = 16;
    // The edit menu of UIKit on iOS 27: 14.67 pt above the line and about 1 pt above the dot of the start handle.
    // Without room above, it is 15 pt below the line and directly on the dot of the end handle.
    private static final double IOS_LINE_ABOVE = 14.67;
    private static final double IOS_HANDLE_ABOVE = 1;
    private static final double IOS_LINE_BELOW = 15;
    private static final double IOS_HANDLE_BELOW = 0;
    // The selection of a UITextView after Select All on iOS 27: 26 pt above the first line, with the dot of the start
    // handle in between. If the start is scrolled out, the same distance applies above the visible part (not measured).
    private static final double IOS_AREA_RANGE_ABOVE = 26;
    // The toolbar of Android 16: 8 dp above the line, because the handles hang below it. Without room above, it is
    // 37 dp below the line and 9.8 dp below the handles. One UI 5.1 (Android 13): 0 dp above, 38 and 16 dp below.
    private static final double ANDROID_LINE_ABOVE = 8;
    private static final double ANDROID_HANDLE_ABOVE = 0;
    private static final double ANDROID_LINE_BELOW = 37;
    private static final double ANDROID_HANDLE_BELOW = 9.8;
    // Without room above or below, the toolbar covers the selection 16 dp below the top of the window (One UI 5.1,
    // with a tall EditText from the top into the keyboard). UIKit also places the menu over the selection, within
    // the visible part (iOS 27). The iOS menu here is centered on that part.
    private static final double ANDROID_NEITHER_BELOW_TOP = 16;

}
