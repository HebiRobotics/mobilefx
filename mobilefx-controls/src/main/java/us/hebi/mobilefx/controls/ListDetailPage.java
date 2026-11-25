package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;

import java.util.List;
import java.util.Objects;

/**
 * A list beside the detail of its selection, as Compose's ListDetailPaneScaffold and UISplitViewController. From the
 * tiledFrom width class, the expanded one by default, each pane shows with its own bars, the placeholder in the
 * detail's pane while there is no detail. Narrower, the list shows alone and a detail is pushed onto the tab's stack
 * above it.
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
     * Shows the page in the detail's pane, or pushes it, as a replace without motion of a detail that shows. Null
     * clears the detail.
     */
    public void showDetail(Page detail) {
        show(detail, null);
    }

    /**
     * Shows a sibling of the detail, e.g. the next module: in the detail's pane in place, or as Shell.replace of a
     * pushed detail, which slides in from the side it comes from
     *
     * @param next true when it comes from the right
     */
    public void showDetail(Page detail, boolean next) {
        show(detail, next);
    }

    // without motion for a null next
    private void show(Page detail, Boolean next) {
        if (detail == getDetail()) {
            return;
        }
        if (getShell() != null) {
            getShell().showDetail(this, detail, next);
        } else {
            setDetail(detail);
        }
    }

    /**
     * Shows the placeholder in the detail's pane, or pops a pushed detail
     */
    public void clearDetail() {
        showDetail(null);
    }

    /**
     * The detail that shows, null for none. A back or another navigation of the shell that takes a pushed detail off
     * the stack clears it.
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
     * (maxHorizontalPartitions), e.g. MEDIUM tiles a phone in landscape. EXPANDED by default, null never tiles.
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
     * The list's bar, which takes the shell's back or drawer button and names the page
     */
    @Override
    public TopAppBar getTopAppBar() {
        return list.getTopAppBar();
    }

    /**
     * The detail's, then the list's, then a detail beside the list goes and the placeholder shows
     */
    @Override
    public boolean onBack() {
        var shown = tiled ? getDetail() : null;
        if (shown != null && shown.onBack() || list.onBack()) {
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
        for (Page pane : panes()) {
            pane.onRemoved();
        }
    }

    // the pages that show, the list beside the detail or the placeholder while tiled
    List<Page> panes() {
        if (!tiled) {
            return List.of(list);
        }
        return List.of(list, getDetail() != null ? getDetail() : placeholder);
    }

    // whose bottom bar takes the shell's slot
    Page bottomPane() {
        return tiled && getDetail() != null ? getDetail() : list;
    }

    boolean isTiled() {
        return tiled;
    }

    // from the shell, which shows the page anew
    void setTiled(boolean tiled) {
        this.tiled = tiled;
    }

    // the pane's page goes and comes while the panes show
    void setDetail(Page detail) {
        boolean swap = tiled && showing;
        Page old = getDetail();
        if (swap) {
            panes().getLast().onHide();
        }
        this.detail.set(detail);
        if (tiled && old != null && old != detail) {
            old.onRemoved();
        }
        if (swap) {
            panes().getLast().onShow();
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
    private final ObjectProperty<Shell.WidthClass> tiledFrom = new SimpleObjectProperty<>(this, "tiledFrom",
            Shell.WidthClass.EXPANDED) {
        @Override
        protected void invalidated() {
            if (getShell() != null) {
                getShell().retile();
            }
        }
    };
    private boolean tiled;
    private boolean showing;

    // Material's list-detail layout at the expanded width, a fixed list pane of 360 dp
    static final double LIST_WIDTH = 360;

}
