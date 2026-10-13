package us.hebi.graalvm.mobile.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ScrollPane.ScrollBarPolicy;
import javafx.scene.control.TextArea;
import javafx.scene.control.skin.ScrollPaneSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ScrollPane's own skin that a finger scrolls like a Shell page ({@link Scrolling}), sideways when
 * only the horizontal bar may show by the policies the skin is created with. A pane that scrolls
 * already keeps its own, e.g. a sheet's, and a text area's stays stock since its drags select text.
 * Either goes past an edge by the skin's -mobile-motion.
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

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // -mobile-motion, from the theme
    Motion.Style getMotion() {
        return motion.get();
    }

    @Override
    public void dispose() {
        if (scrolling != null) {
            scrolling.uninstall();
        }
        super.dispose();
    }

    private Scrolling scrolling;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);

    private static final CssMetaData<ScrollPane, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((ScrollingScrollPaneSkin) control.getSkin()).motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(ScrollPaneSkin.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
