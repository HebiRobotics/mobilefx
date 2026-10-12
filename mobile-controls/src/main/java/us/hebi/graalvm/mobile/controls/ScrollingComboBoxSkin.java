package us.hebi.graalvm.mobile.controls;

import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.MouseEvent;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ComboBox's own skin whose list a finger can scroll and then pick from. The stock skin hides the
 * list on every release, so the end of a drag that scrolled it closed it.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ComboBox.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingComboBoxSkin<T> extends ComboBoxListViewSkin<T> {

    public ScrollingComboBoxSkin(ComboBox<T> control) {
        super(control);
        setHideOnClick(false);
        getPopupContent().addEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
    }

    @Override
    public void dispose() {
        getPopupContent().removeEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        super.dispose();
    }

    // a handler, after the cell has selected a tap, and after Scrolling's filter has seen the drag
    private void released(MouseEvent event) {
        var list = (ListView<?>) getPopupContent();
        if (list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.scrolling().scrolledSincePress() || isOnScrollBar(event)) {
            return;
        }
        getSkinnable().hide();
    }

    // JDK-8115969, as the stock skin's
    private boolean isOnScrollBar(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getPopupContent(); node = node.getParent()) {
            if (node instanceof ScrollBar) {
                return true;
            }
        }
        return false;
    }

    private final EventHandler<MouseEvent> onReleased = this::released;

}
