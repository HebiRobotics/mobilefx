package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * Shows a list and the detail of the selected item, side by side if there is enough room. Each pane has separate bars,
 * and the pane of the detail shows the placeholder while there is no detail. If the shell is narrower than
 * {@link #tiledFromProperty()}, only the list shows, and a detail is pushed on top of it.
 * <p>
 * While a detail shows beside the list, {@link Shell#push} and {@link Shell#replace} change the pages in the pane of
 * the detail, so the list stays visible.
 * <p>
 * Similar to UISplitViewController in UIKit and to ListDetailPaneScaffold in Compose.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class ListDetailPage extends Page {

    public ListDetailPage(Page list, Page placeholder) {
        super(null);
        this.list = Objects.requireNonNull(list, "list");
        this.placeholder = Objects.requireNonNull(placeholder, "placeholder");
    }

    /**
     * Shows the page as the detail, either in the pane beside the list or by pushing it on top of the list. A new
     * detail replaces the previous one without an animation. Null clears the detail.
     */
    public void showDetail(Page detail) {
        show(detail, null);
    }

    /**
     * Shows a sibling of the current detail, such as the next item of the list. If the detail was pushed on top of the
     * list, the sibling slides in from the side given by the direction, like in {@link Shell#replace}. In the pane
     * beside the list it replaces the detail without an animation.
     *
     * @param direction NEXT when it comes from the right. Null throws a NullPointerException.
     */
    public void showDetail(Page detail, Shell.SlideDirection direction) {
        show(detail, Objects.requireNonNull(direction, "direction"));
    }

    // without motion for a null direction
    private void show(Page detail, Shell.SlideDirection direction) {
        if (detail == getDetail()) {
            // back to the detail under the pages pushed in its pane
            if (detail != null && !paneStack.isEmpty() && getShell() != null) {
                getShell().popPaneToDetail(this);
            }
            return;
        }
        if (getShell() != null) {
            getShell().showDetail(this, detail, direction);
        } else {
            swapPane(() -> setDetail(detail), () -> {});
        }
    }

    /**
     * Removes the detail. The pane beside the list shows the placeholder again, and a pushed detail is popped.
     */
    public void clearDetail() {
        showDetail(null);
    }

    /**
     * The current detail, or null if there is none. Pages that were pushed on top of the detail in the pane beside the
     * list do not change this value. The value is reset to null if a pushed detail leaves the stack, e.g., because the
     * user navigated back.
     */
    public final ReadOnlyObjectProperty<Page> detailProperty() {
        return detail.getReadOnlyProperty();
    }

    public final Page getDetail() {
        return detail.get();
    }

    public Page getList() {
        return list;
    }

    /**
     * The smallest width class that shows the list and the detail side by side. For example, MEDIUM also does this on
     * a phone in landscape. Null always shows only one of them. The default is EXPANDED, which starts at a different
     * width on each platform:
     * <ul>
     * <li>Android: 840 dp</li>
     * <li>iPad: 770</li>
     * <li>iPhone in landscape: 896. This width is not measured.</li>
     * </ul>
     * The iOS widths follow Apple's size classes for UISplitViewController.
     * <p>
     * Similar to maxHorizontalPartitions of the pane scaffold directive in Compose.
     */
    public final ObjectProperty<Shell.WidthClass> tiledFromProperty() {
        return tiledFrom;
    }

    public final Shell.WidthClass getTiledFrom() {
        return tiledFrom.get();
    }

    public final void setTiledFrom(Shell.WidthClass value) {
        tiledFrom.set(value);
    }

    /**
     * Whether the list and the detail show side by side. The shell sets this value from {@link #tiledFromProperty()}
     * and the current width.
     */
    public final ReadOnlyBooleanProperty tiledProperty() {
        return tiled.getReadOnlyProperty();
    }

    public final boolean isTiled() {
        return tiled.get();
    }

    /**
     * The top app bar of the list, which holds the page title and the back or drawer button of the shell
     */
    @Override
    public TopAppBar getTopAppBar() {
        return list.getTopAppBar();
    }

    /**
     * Handles back in this order:
     * <ol>
     * <li>{@link Page#onBack()} of the page in the pane of the detail, and then of the list</li>
     * <li>removes the top page that was pushed in the pane of the detail</li>
     * <li>clears the detail, so the pane shows the placeholder</li>
     * </ol>
     * If the list shows alone, only the list is asked.
     */
    @Override
    public boolean onBack() {
        var shown = isTiled() ? getTopPanePage() : null;
        if (shown != null && shown.onBack() || list.onBack()) {
            return true;
        }
        if (shown != null && !paneStack.isEmpty()) {
            getShell().popInPane(this);
            return true;
        }
        if (shown != null) {
            clearDetail();
            return true;
        }
        return false;
    }

    @Override
    public void onShow() {
        showing = true;
        for (Page pane : getPanes()) {
            pane.onShow();
        }
    }

    @Override
    public void onHide() {
        showing = false;
        for (Page pane : getPanes()) {
            pane.onHide();
        }
    }

    @Override
    public void onRemoved() {
        clearPaneStack();
        gone.addAll(getPanes());
        removeGone();
    }

    // the pages on the screen. The list, and while tiled also the detail or the placeholder.
    List<Page> getPanes() {
        if (!isTiled()) {
            return List.of(list);
        }
        return List.of(list, getDetail() != null ? getTopPanePage() : placeholder);
    }

    // the page whose bottom bar the shell shows
    Page getBottomBarPage() {
        return isTiled() && getDetail() != null ? getTopPanePage() : list;
    }

    // the page on top of the stack in the detail pane
    Page getTopPanePage() {
        return paneStack.isEmpty() ? getDetail() : paneStack.peek();
    }

    // the pages pushed above the detail in the detail pane, the top first
    Deque<Page> getPaneStack() {
        return paneStack;
    }

    // from the shell, which shows the page again
    void setTiled(boolean tiled) {
        this.tiled.set(tiled);
    }

    // a new detail removes the pages pushed above the old one
    void setDetail(Page detail) {
        Page old = getDetail();
        clearPaneStack();
        this.detail.set(detail);
        if (isTiled() && old != null && old != detail) {
            gone.add(old);
        }
    }

    void pushInPane(Page page) {
        paneStack.push(page);
    }

    void popInPane() {
        popPane();
    }

    void replaceInPane(Page page) {
        popPane();
        paneStack.push(page);
    }

    void popPaneToDetail() {
        clearPaneStack();
    }

    // the pages pushed above the detail leave its pane and the shell
    void clearPaneStack() {
        while (!paneStack.isEmpty()) {
            popPane();
        }
    }

    private void popPane() {
        var page = paneStack.pop();
        page.setShell(null);
        gone.add(page);
    }

    // Changes the page in the pane of the detail. While the panes show, onShow of the new page runs after the rebuild
    // has added it to the scene, and onRemoved of the old page runs after the rebuild has removed it.
    void swapPane(Runnable change, Runnable rebuild) {
        boolean swap = isTiled() && showing;
        if (swap) {
            getPanes().getLast().onHide();
        }
        change.run();
        rebuild.run();
        removeGone();
        if (swap) {
            getPanes().getLast().onShow();
        }
    }

    // Shell.callRemoved logs an exception, so the remaining pages are still called
    private void removeGone() {
        var pages = List.copyOf(gone);
        gone.clear();
        for (Page page : pages) {
            Shell.callRemoved(page);
        }
    }

    @Override
    void setShell(Shell shell) {
        super.setShell(shell);
        list.setShell(shell);
        placeholder.setShell(shell);
    }

    private final Page list;
    private final Page placeholder;
    private final ReadOnlyObjectWrapper<Page> detail = new ReadOnlyObjectWrapper<>(this, "detail");
    private final Deque<Page> paneStack = new ArrayDeque<>();
    // pages that have left the pane, onRemoved runs once they are out of the scene
    private final List<Page> gone = new ArrayList<>();
    private final ObjectProperty<Shell.WidthClass> tiledFrom = new SimpleObjectProperty<>(this, "tiledFrom",
            Shell.WidthClass.EXPANDED) {
        @Override
        protected void invalidated() {
            if (getShell() != null) {
                getShell().retile();
            }
        }
    };
    private final ReadOnlyBooleanWrapper tiled = new ReadOnlyBooleanWrapper(this, "tiled");
    private boolean showing;

    // Material's list-detail layout at the expanded width, a fixed list pane of 360 dp
    static final double LIST_WIDTH = 360;

}
