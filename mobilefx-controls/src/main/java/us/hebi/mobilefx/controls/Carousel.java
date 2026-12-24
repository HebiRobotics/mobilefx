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
 * Shows a row of items, such as image cards, that can be scrolled sideways. {@link Layout#MULTI_BROWSE} and
 * {@link Layout#HERO} come to rest on an item, and {@link Layout#UNCONTAINED} scrolls freely. Screen readers see a list
 * that scrolls one item at a time.
 * <p>
 * Similar to the carousel in Material 3. iOS does not have a carousel, so the control shows the same layouts with the
 * corner radius of iOS and the paging of a UIScrollView.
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
         * Shows large items from the start, then a medium and a small item. The items grow and shrink as they scroll.
         */
        MULTI_BROWSE,
        /**
         * Shows one large item and a small item at the end
         */
        HERO,
        /**
         * Shows items of the same width that scroll past the edge and can stop anywhere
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
     * The content of the items. Each node is clipped to the shape of the item.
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
     * The index of the first large item, which is the one at the start. The value changes when the carousel comes to
     * rest. Setting a value scrolls the carousel to that item, or as far as the end allows.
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
     * The number of positions where the carousel can come to rest, e.g., for the dots of a {@link PageIndicator}. This
     * can be less than the number of items, because the last items are visible together at the end. Until the first
     * layout it is the number of items.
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
