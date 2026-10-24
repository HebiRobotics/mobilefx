package us.hebi.mobile.ui.controls;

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
 * Pager as Compose's HorizontalPager and UIPageViewController's scroll style: pages as wide as the pager, one at a
 * time, that a finger drags sideways onto the next ({@link PagerSkin}). Its dots are a {@link PageIndicator}. Unlike
 * JavaFX's Pagination it keeps every page in the scene at the full size, the ones out of sight hidden. A screen
 * reader reads the page that shows and scrolls a page at a time.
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
     * The pages in order, whose visibility the pager sets
     */
    public final ObservableList<Node> getPages() {
        return pages;
    }

    /**
     * The page on screen from 0, which changes as a drag comes to rest on another one. Setting it moves there as a
     * swipe would, clamped to the pages, so {@code setSelectedIndex(getSelectedIndex() + 1)} stops at the last one. Set
     * before there are pages it clamps as they come.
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

    public void select(int index) {
        setSelectedIndex(index);
    }

    /**
     * The number of pages, e.g. the dots of a {@link PageIndicator}
     */
    public final ReadOnlyIntegerProperty pageCountProperty() {
        return pageCount.getReadOnlyProperty();
    }

    public final int getPageCount() {
        return pageCount.get();
    }

    /**
     * Whether a finger drags the pages, as Compose's userScrollEnabled. Off, the pages move only by
     * {@link #setSelectedIndex}, e.g. for content that takes sideways drags itself.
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
            return pages.isEmpty() ? "" : Strings.format("page.position", getSelectedIndex() + 1, pages.size());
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
