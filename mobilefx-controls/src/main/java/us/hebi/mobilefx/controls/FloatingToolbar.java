package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Skin;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * FloatingToolbar as Compose's HorizontalFloatingToolbar / VerticalFloatingToolbar and the floating toolbar items of
 * iOS: a few actions of a page, usually IconButtons, in one pill over the content, a row or by
 * {@link #orientationProperty()} a column, with an optional FAB after it, to the right or below. A ToolBar with its own
 * skin and the style class "floating-toolbar": it has no overflow menu, the pill is as long as its items. Collapsed by
 * {@link #expandedProperty()} the pill shrinks into the FAB and leaves it alone, on Android the FAB grows to the medium
 * size meanwhile as Compose's. The style class "vibrant" takes Material 3's vibrant colors. Touches beside the pill
 * and the FAB reach the content below.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
@Reachable(condition = MobileFxml.class, classes = Orientation.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
public class FloatingToolbar extends ToolBar {

    public FloatingToolbar() {
        getStyleClass().add("floating-toolbar");
        setPickOnBounds(false);
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    }

    public FloatingToolbar(Node... items) {
        this();
        getItems().addAll(items);
    }

    /**
     * The FAB after the items, null for none. The toolbar is :has-fab while it has one.
     */
    public final ObjectProperty<Node> floatingActionButtonProperty() {
        return floatingActionButton;
    }

    public final Node getFloatingActionButton() {
        return floatingActionButton.get();
    }

    public final void setFloatingActionButton(Node value) {
        floatingActionButton.set(value);
    }

    /**
     * True by default, false shrinks the items into the FAB, as Compose's expanded, and makes the toolbar :collapsed.
     * Without a FAB the items stay as they are.
     */
    public final BooleanProperty expandedProperty() {
        return expanded;
    }

    public final boolean isExpanded() {
        return expanded.get();
    }

    public final void setExpanded(boolean value) {
        expanded.set(value);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new FloatingToolbarSkin(this);
    }

    private final ObjectProperty<Node> floatingActionButton = new SimpleObjectProperty<>(this, "floatingActionButton") {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(HAS_FAB, get() != null);
        }
    };
    private final BooleanProperty expanded = new SimpleBooleanProperty(this, "expanded", true) {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(COLLAPSED, !get());
        }
    };

    private static final PseudoClass HAS_FAB = PseudoClass.getPseudoClass("has-fab");
    private static final PseudoClass COLLAPSED = PseudoClass.getPseudoClass("collapsed");

}
