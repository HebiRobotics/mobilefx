package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ScrollPane;
import javafx.scene.control.ScrollPane.ScrollBarPolicy;
import javafx.scene.control.TextArea;
import javafx.scene.control.skin.ScrollPaneSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ScrollPane's own skin that a finger scrolls like a Shell page ({@link Scrolling}), sideways when
 * only the horizontal bar may show by the policies the skin is created with. A pane that scrolls
 * already keeps its own, e.g. a sheet's, and a text area's stays stock since its drags select text.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ScrollPane.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingScrollPaneSkin extends ScrollPaneSkin {

    public ScrollingScrollPaneSkin(ScrollPane control) {
        super(control);
        if (!(control.getParent() instanceof TextArea) && !(control.getProperties().get(Scrolling.class) instanceof Scrolling)) {
            scrolling = control.getVbarPolicy() == ScrollBarPolicy.NEVER && control.getHbarPolicy() != ScrollBarPolicy.NEVER
                    ? Scrolling.installHorizontal(control)
                    : Scrolling.install(control);
        }
    }

    @Override
    public void dispose() {
        if (scrolling != null) {
            scrolling.uninstall();
        }
        super.dispose();
    }

    private Scrolling scrolling;

}
