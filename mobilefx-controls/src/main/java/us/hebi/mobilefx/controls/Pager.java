package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Collection;

/**
 * Shows one page at a time and moves to the next page when a finger drags it sideways. Every page is as wide as the
 * pager. A {@link PageIndicator} can show the matching dots.
 * <p>
 * Unlike with Pagination in JavaFX, all pages stay in the scene at the full size. The ones that are out of sight are
 * hidden. Screen readers read the visible page and move by one page at a time.
 * <p>
 * Similar to HorizontalPager in Compose and to UIPageViewController with the scroll style in UIKit.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
@DefaultProperty("pages")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Pager extends Control {

    public Pager() {
        getStyleClass().add("pager");
        setAccessibleRole(AccessibleRole.SCROLL_PANE);
        pages.addListener((InvalidationListener) obs -> {
            pageCount.set(pages.size());
            if (!selectedIndex.isBound()) {
                setSelectedIndex(getSelectedIndex());
            }
        });
    }

    public Pager(Collection<? extends Node> pages) {
        this();
        this.pages.setAll(pages);
    }

    /**
     * The pages in order. The pager controls whether each page is visible.
     */
    public final ObservableList<Node> getPages() {
        return pages;
    }

    /**
     * The index of the current page, starting at 0. The value changes when a drag comes to rest on another page.
     * Setting a value moves the pager there like a swipe.
     * <p>
     * The value is limited to the existing pages, so {@code setSelectedIndex(getSelectedIndex() + 1)} stops at the last
     * page. A value that is set before there are any pages gets limited once pages are added.
     */
    public final IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public final int getSelectedIndex() {
        return selectedIndex.get();
    }

    public final void setSelectedIndex(int value) {
        selectedIndex.set(value);
    }


    /**
     * The number of pages, e.g., for the dots of a {@link PageIndicator}
     */
    public final ReadOnlyIntegerProperty pageCountProperty() {
        return pageCount.getReadOnlyProperty();
    }

    public final int getPageCount() {
        return pageCount.get();
    }

    /**
     * Whether a finger can drag the pages. The default is true. If false, the pages only move with
     * {@link #setSelectedIndex}, the arrow keys, and sideways scrolling. This is useful for content that needs sideways
     * drags itself. Similar to userScrollEnabled in Compose.
     */
    public final BooleanProperty pannableProperty() {
        return pannable;
    }

    public final boolean isPannable() {
        return pannable.get();
    }

    public final void setPannable(boolean value) {
        pannable.set(value);
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.VALUE_STRING) {
            return pages.isEmpty() ? "" : Messages.format("page.position", getSelectedIndex() + 1, pages.size());
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        switch (action) {
            case INCREMENT, DECREMENT -> {
                if (!pages.isEmpty()) {
                    int step = action == AccessibleAction.INCREMENT ? 1 : -1;
                    setSelectedIndex(Math.max(0, Math.min(pages.size() - 1, getSelectedIndex() + step)));
                }
            }
            default -> super.executeAccessibleAction(action, parameters);
        }
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new PagerSkin(this);
    }

    private final ObservableList<Node> pages = FXCollections.observableArrayList();
    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", 0) {
        @Override
        public void set(int value) {
            super.set(Math.max(0, pages.isEmpty() ? value : Math.min(pages.size() - 1, value)));
        }
    };
    private final ReadOnlyIntegerWrapper pageCount = new ReadOnlyIntegerWrapper(this, "pageCount");
    private final BooleanProperty pannable = new SimpleBooleanProperty(this, "pannable", true);

}
