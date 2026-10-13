package us.hebi.graalvm.mobile.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.MenuButton;
import javafx.scene.control.skin.MenuButtonSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * MenuButton's own skin with the phones' touch ({@link MenuTouch}): the menu opens at the press and takes
 * that finger for -mobile-motion ios, and opens when the finger lifts on the button for android.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = MenuButton.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class TouchMenuButtonSkin extends MenuButtonSkin {

    public TouchMenuButtonSkin(MenuButton control) {
        super(control);
        touch = new MenuTouch(control, control, motion);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        touch.dispose();
        super.dispose();
    }

    private final MenuTouch touch;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);

    // the property is the skin's, which only the current skin of a control has
    private static final CssMetaData<MenuButton, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((TouchMenuButtonSkin) control.getSkin()).motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(MenuButtonSkin.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
