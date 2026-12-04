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
 * A list beside the detail of its selection, as Compose's ListDetailPaneScaffold and UISplitViewController. From the
 * tiledFrom width class on, the expanded one by default, each pane shows with its own bars. The placeholder shows in
 * the detail's pane while there is no detail. When narrower, the list shows alone and a detail is pushed onto the
 * tab's stack above it. While tiled, the shell's push and replace go onto the detail's own stack in its pane, as
 * UISplitViewController's secondary navigation controller does.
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
     * Shows the page in the detail's pane, or pushes it. A detail already shown is replaced without motion. Null
     * clears the detail.
     */
    public void showDetail(Page detail) {
        show(detail, null);
    }

    /**
     * Shows a sibling of the detail, such as the next module. The sibling replaces the detail in its pane, or acts as
     * Shell.replace of a pushed detail, which slides in from the side it comes from
     *
     * @param next true when it comes from the right
     */
    public void showDetail(Page detail, boolean next) {
        show(detail, next);
    }

    // without motion for a null next
    private void show(Page detail, Boolean next) {
        if (detail == getDetail()) {
            // back to the detail under the pages pushed in its pane
            if (detail != null && !paneStack.isEmpty() && getShell() != null) {
                getShell().popPaneToDetail(this);
            }
            return;
        }
        if (getShell() != null) {
            getShell().showDetail(this, detail, next);
        } else {
            swapPane(() -> setDetail(detail), () -> {});
        }
    }

    /**
     * Shows the placeholder in the detail's pane, or pops a pushed detail
     */
    public void clearDetail() {
        showDetail(null);
    }

    /**
     * The detail that shows, null for none, also under the pages pushed above it in its pane. A back or another
     * shell navigation that takes a pushed detail off the stack clears it.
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
     * The narrowest width class at which the list and detail show side by side, as Compose's pane scaffold directive
     * (maxHorizontalPartitions). For example MEDIUM tiles a phone in landscape. EXPANDED by default, null never tiles.
     * EXPANDED tiles from the platform's two-pane width: 840 on Android, 770 on an iPad, and 896 on an iPhone in
     * landscape. The iOS widths follow Apple's size classes for UISplitViewController. The iPhone width is not measured.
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
     * Whether the list and detail show side by side, set by the shell from tiledFrom and its width class
     */
    public final ReadOnlyBooleanProperty tiledProperty() {
        return tiled.getReadOnlyProperty();
    }

    public final boolean isTiled() {
        return tiled.get();
    }

    /**
     * The list's bar, which carries the shell's back or drawer button and the page title
     */
    @Override
    public TopAppBar getTopAppBar() {
        return list.getTopAppBar();
    }

    /**
     * Tries the detail's back, then the list's. Then a page pushed in the detail's pane goes. Then a detail beside the
     * list goes and the placeholder shows
     */
    @Override
    public boolean onBack() {
        var shown = isTiled() ? paneTop() : null;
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
        for (Page pane : panes()) {
            pane.onShow();
        }
    }

    @Override
    public void onHide() {
        showing = false;
        for (Page pane : panes()) {
            pane.onHide();
        }
    }

    @Override
    public void onRemoved() {
        clearPane();
        gone.addAll(panes());
        removeGone();
    }

    // the showing pages, the list beside the detail or the placeholder while tiled
    List<Page> panes() {
        if (!isTiled()) {
            return List.of(list);
        }
        return List.of(list, getDetail() != null ? paneTop() : placeholder);
    }

    // whose bottom bar takes the shell's slot
    Page bottomPane() {
        return isTiled() && getDetail() != null ? paneTop() : list;
    }

    // the page on top of the detail's stack in its pane
    Page paneTop() {
        return paneStack.isEmpty() ? getDetail() : paneStack.peek();
    }

    // the pages pushed above the detail in its pane, the top first
    Deque<Page> paneStack() {
        return paneStack;
    }

    // from the shell, which shows the page again
    void setTiled(boolean tiled) {
        this.tiled.set(tiled);
    }

    // a new detail removes the pages pushed above the old one
    void setDetail(Page detail) {
        Page old = getDetail();
        clearPane();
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
        clearPane();
    }

    // the pages pushed above the detail leave its pane and the shell
    void clearPane() {
        while (!paneStack.isEmpty()) {
            popPane();
        }
    }

    private void popPane() {
        var page = paneStack.pop();
        page.setShell(null);
        gone.add(page);
    }

    // the pane's page changes while the panes show. The new one is shown once the rebuild put it in the scene, and
    // the old one is removed once the rebuild took it out
    void swapPane(Runnable change, Runnable rebuild) {
        boolean swap = isTiled() && showing;
        if (swap) {
            panes().getLast().onHide();
        }
        change.run();
        rebuild.run();
        removeGone();
        if (swap) {
            panes().getLast().onShow();
        }
    }

    // each removed on its own, so a throw from one still lets the others be called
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
    // left the pane, removed once out of the scene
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
