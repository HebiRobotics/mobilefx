package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Collection;

/**
 * Carousel as Material 3's carousel on both platforms: a row of items, such as image cards, that a finger scrolls
 * sideways. The contained layouts come to rest on an item, and uncontained scrolls freely. iOS has no carousel of its
 * own, so on iOS it is the same carousel with the iOS radius and the paging of an iOS scroll view. A screen reader sees
 * a list whose items it can reach and that scrolls one item at a time.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("items")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Carousel extends Control {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Layout {
        /**
         * Large items from the start, then a medium and a small one, which grow and shrink as they scroll
         */
        MULTI_BROWSE,
        /**
         * One large item and a small one at the end
         */
        HERO,
        /**
         * Items of the same width that scroll past the edge and come to rest anywhere
         */
        UNCONTAINED
    }

    public Carousel() {
        getStyleClass().add("carousel");
        setAccessibleRole(AccessibleRole.LIST_VIEW);
        items.addListener((InvalidationListener) obs -> pageCount.set(items.size()));
    }

    public Carousel(Collection<? extends Node> items) {
        this();
        this.items.setAll(items);
    }

    /**
     * The content of the items, each clipped to its item's shape
     */
    public final ObservableList<Node> getItems() {
        return items;
    }

    public final ObjectProperty<Layout> layoutProperty() {
        return layout;
    }

    public final Layout getLayout() {
        return layout.get();
    }

    public final void setLayout(Layout value) {
        layout.set(value);
    }

    /**
     * The first large item, the one at the start, which changes when the carousel comes to rest. Setting the index
     * scrolls the carousel to that item, as far as the end allows.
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
     * How many indexes it comes to rest on, such as the dots of a {@link PageIndicator}. There are fewer than items
     * where the last ones rest at the end together. The skin counts the indexes in its layout. Until the first layout
     * the count is the item count.
     */
    public final ReadOnlyIntegerProperty pageCountProperty() {
        return pageCount.getReadOnlyProperty();
    }

    public final int getPageCount() {
        return pageCount.get();
    }

    final void setPageCount(int value) {
        pageCount.set(value);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        switch (action) {
            case INCREMENT, DECREMENT -> {
                if (!items.isEmpty()) {
                    int step = action == AccessibleAction.INCREMENT ? 1 : -1;
                    setSelectedIndex(Math.max(0, Math.min(items.size() - 1, getSelectedIndex() + step)));
                }
            }
            default -> super.executeAccessibleAction(action, parameters);
        }
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new CarouselSkin(this);
    }

    private final ObservableList<Node> items = FXCollections.observableArrayList();
    private final ObjectProperty<Layout> layout = new SimpleObjectProperty<>(this, "layout", Layout.MULTI_BROWSE);
    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", 0);
    private final ReadOnlyIntegerWrapper pageCount = new ReadOnlyIntegerWrapper(this, "pageCount");

}
