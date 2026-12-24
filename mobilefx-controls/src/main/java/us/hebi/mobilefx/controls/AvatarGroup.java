package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;

/**
 * Shows several avatars in a row, where each avatar overlaps the previous one and has a ring in the color of the
 * background. If there are too many, the last one is an avatar with the text "+N" ("overflow") for the rest. The theme
 * sets the overlap and the ring.
 * <p>
 * UIKit and Compose do not have a component for this.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@DefaultProperty("avatars")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class AvatarGroup extends HBox {

    public AvatarGroup() {
        getStyleClass().add("avatar-group");
        overflow.getStyleClass().add("overflow");
        avatars.addListener((ListChangeListener<Avatar>) change -> update());
    }

    public AvatarGroup(Avatar... avatars) {
        this();
        this.avatars.setAll(avatars);
    }

    /**
     * All avatars of the group in the order in which they are shown
     */
    public final ObservableList<Avatar> getAvatars() {
        return avatars;
    }

    /**
     * The maximum number of avatars, including the "+N". For example, 4 shows three avatars and the "+N" if there are
     * more than four. The default is 4, and 0 shows all of them.
     */
    public final IntegerProperty maxShownProperty() {
        return maxShown;
    }

    public final int getMaxShown() {
        return maxShown.get();
    }

    public final void setMaxShown(int value) {
        maxShown.set(value);
    }

    private void update() {
        int max = getMaxShown();
        boolean overflows = max > 0 && avatars.size() > max;
        int shown = overflows ? Math.max(0, max - 1) : avatars.size();
        var children = new ArrayList<Node>(avatars.subList(0, shown));
        if (overflows) {
            overflow.setInitials("+" + (avatars.size() - shown));
            overflow.setSize(avatars.get(0).getSize());
            children.add(overflow);
        }
        getChildren().setAll(children);
    }

    private final ObservableList<Avatar> avatars = FXCollections.observableArrayList();
    private final Avatar overflow = new Avatar();
    private final IntegerProperty maxShown = new SimpleIntegerProperty(this, "maxShown", DEFAULT_MAX_SHOWN) {
        @Override
        protected void invalidated() {
            update();
        }
    };

    // three avatars and the "+N"
    private static final int DEFAULT_MAX_SHOWN = 4;

}
