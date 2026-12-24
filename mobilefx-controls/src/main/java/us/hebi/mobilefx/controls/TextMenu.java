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
 * The edit menu of a text control, in a row above its selection or caret. Where the row does not fit above, it goes
 * below. below. Where it fits neither way above the keyboard it goes over the selection near the top. On iOS it is
 * UIKit's edit menu, a dark bar with hairlines between the items. On Android it is Material's floating text selection
 * toolbar (style class "text-menu", items "item", lines "hairline").
 * <p>
 * It shows on the menu layer of the control's {@link MobileRoot}, above the text handles and below the lens. On that
 * layer its shadow takes no press, and a touch on a handle beside the menu stays with the handle. A tap elsewhere,
 * back, and a navigation close it, and the tap still reaches what it hit. Without a root it is a Popup, which keeps its
 * window clear of the handles.
 * <p>
 * On iOS the items that do not fit the width go to further pages behind UIKit's chevrons (style class "pager"),
 * which replace them in place. On Android they go behind the overflow button of AOSP's FloatingToolbar (style class
 * "more", from platform knowledge, not measured). It replaces the row in place with a column of them (style class
 * "overflow") and an arrow back (style class "back"). The column keeps the row's end. Where the row went above the
 * selection and the column fits above the selection as well, the column opens up from its bottom edge. Otherwise it
 * opens down from its top edge. The arrow back sits at that edge on its start side. A right-to-left scene mirrors both,
 * as AOSP does. Where the column does not fit that way it opens the other way, or the way with more room, moved into
 * the band. A column taller than the band is cut at its bottom.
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
        // cut where it is capped at the band
        column.setMinHeight(0);
        var cut = new Rectangle();
        cut.widthProperty().bind(column.widthProperty());
        cut.heightProperty().bind(column.heightProperty());
        column.setClip(cut);
        fade.setNode(bar);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        popup.setConsumeAutoHidingEvents(false);
        // A right-to-left Popup scene mirrors about the width it first had, which it keeps. So the bar mirrors itself.
        popup.getScene().setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
        LayoutHooks.install(host, null, this::placeOnLayer);
        LayoutHooks.install(bar, this::fillWindow, this::placeWindow);
    }

    /**
     * @param line    [control px] the lines of the selection's ends or of the caret
     * @param around  [control px] the same with the handles on them, which the menu keeps clear of
     * @param items   the labels and their actions in their order, none hides it
     * @param ios     with hairlines between the items, UIKit's distances and its fade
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
                // as wide as the overflow's column
                label.setMaxWidth(Double.MAX_VALUE);
            }
            Gestures.install(label).onTap(() -> {
                hide();
                item.getValue().run();
            });
            this.items.add(label);
        }
        // on iOS a hairline after the back chevron, and before each further item and the forward chevron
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

    // AOSP's overflow in place of the row with the items that did not fit, or the row again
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
            // The moved items get their style in the next pulse. The bar fills the row in the one after.
            windowPhase = WINDOW_STYLING;
            Platform.requestNextPulse();
            return;
        }
        place();
    }

    // The items. On iOS with the chevrons and hairlines, of which fill shows a page. On Android with the overflow
    // button.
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
     * Shows the items in the bar. On iOS it shows as many as fit, with UIKit's chevron to the next page at the end.
     * After the first page there is also the chevron back at the start. On Android it shows the row or its overflow.
     * Uses the sizes of the CSS pass, so call it in the layout.
     *
     * @param available [px] the width the bar may take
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
        // where each page starts, and the end of the last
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

    // FloatingToolbar's layoutMainPanelItems: the leading items that fit beside the overflow button. The last item
    // also where it fits only without the button.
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

    // FloatingToolbar's direction of the overflow, with the arrow back at the row's edge it opens from. Up where the
    // row went above the selection. The other way where only that fits. Otherwise the way with more room. Down is
    // capped at the band where the overflow is taller.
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
            // on its bounds a node is picked all over its shadow
            bar.setPickOnBounds(false);
            host.set(bar);
            MobileRoot.inheritStyle(host, control);
            root.show(MobileRoot.Layer.MENU, host);
            filtered = control.getScene();
            filtered.addEventFilter(MouseEvent.MOUSE_PRESSED, pressedInScene);
            filtered.addEventFilter(MouseEvent.MOUSE_RELEASED, releasedInScene);
        }
        tapping = false;
        // A page that fits in the host's layout, and the place by the selection after it, once the text is laid out.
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
        // Both platforms use the part of the selection that shows. A menu for a selection under the keyboard sits on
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

    // as before the root's layers: a window larger than the bar by the shadow, which takes the presses there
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
        // A window of its own, hidden in the frame that styles the bar. The next frame fills the page before its CSS
        // pass, sizes the bar in its layout and places the window after it.
        windowAnchor = anchor;
        windowPhase = WINDOW_STYLING;
        bar.setOpacity(0);
    }

    // pre-layout hook of the bar's scene
    private void fillWindow() {
        if (windowPhase == WINDOW_FILLING) {
            windowPhase = WINDOW_PLACING;
            fill(control.getScene().getWidth() - 2 * (ios ? MARGIN : ANDROID_SIDE_MARGIN));
        }
    }

    // post-layout hook of the bar's scene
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
        // a right-to-left bar's origin is its right edge on the screen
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

        // The page that fits, from the sizes of this pulse's CSS pass. The bar is placed after the layout.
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
    // what the menu shows for, again on a turn of the page
    private TextInputControl control;
    private Bounds line;
    private Bounds around;
    // of UIKit's pages of items, the first at every show
    private int page;
    // AOSP's overflow while open, the first item that went to it, and whether the bar last went above the selection
    private boolean overflowing;
    private int overflowFrom;
    private boolean placedAbove;
    // [layer or screen px] the row as placed and the band it kept inside. The overflow and the row after it keep them
    // from its first opening on. Also the overflow's direction from it.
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
    // a page to fill in the next layout and a place to take after it
    private boolean paging;
    private boolean placing;
    // the Popup's way to its place, and the selection's bounds on the screen it goes by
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
    // AOSP's FloatingToolbar from the sides of the screen, measured on the S20 as 15 to 16 dp
    private static final double ANDROID_SIDE_MARGIN = 16;
    // UIKit's edit menu of iOS 27: 14.67 pt above the line and about 1 pt above the start's dot. With no room above,
    // 15 pt below the line and on the end's dot.
    private static final double IOS_LINE_ABOVE = 14.67;
    private static final double IOS_HANDLE_ABOVE = 1;
    private static final double IOS_LINE_BELOW = 15;
    private static final double IOS_HANDLE_BELOW = 0;
    // a UITextView's selection, Select All in iOS 27: 26 pt above its first line with the start's dot in between. The
    // same above the part in view where the start is scrolled out (not measured).
    private static final double IOS_AREA_RANGE_ABOVE = 26;
    // Android 16's toolbar: 8 dp above the line, where the knobs hang below it. With no room above, 37 dp below the
    // line and 9.8 dp below the knobs. One UI 5.1 on the S20: 0 dp above, 38 and 16 dp below.
    private static final double ANDROID_LINE_ABOVE = 8;
    private static final double ANDROID_HANDLE_ABOVE = 0;
    private static final double ANDROID_LINE_BELOW = 37;
    private static final double ANDROID_HANDLE_BELOW = 9.8;
    // With room neither above nor below (One UI 5.1 on the S20, a tall EditText from the top into the keyboard) the
    // toolbar goes over the selection 16 dp below the window's top. UIKit puts it over the selection too, within its
    // visible part (iOS 27). Ours is centered.
    private static final double ANDROID_NEITHER_BELOW_TOP = 16;

}
