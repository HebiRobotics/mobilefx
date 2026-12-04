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
 * AvatarGroup: avatars in a row that overlap, each over the one before it with a ring of the background. An avatar "+N"
 * ("overflow") stands for those past the most it shows. Like {@link Avatar}, it follows M3's avatar. On iOS it follows
 * the Contacts monogram. The overlap and the ring come from the theme.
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
     * Everyone in the group, in the order they show
     */
    public final ObservableList<Avatar> getAvatars() {
        return avatars;
    }

    /**
     * The most avatars it shows, including the "+N", which stands for the last of them and the rest. 0 for all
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

    // three faces and the count
    private static final int DEFAULT_MAX_SHOWN = 4;

}
