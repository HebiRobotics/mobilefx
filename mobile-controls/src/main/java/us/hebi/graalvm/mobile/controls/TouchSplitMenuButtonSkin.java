package us.hebi.graalvm.mobile.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.skin.SplitMenuButtonSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SplitMenuButton's own skin whose arrow takes the phones' touch like {@link TouchMenuButtonSkin}, the label
 * stays a button
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = SplitMenuButton.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class TouchSplitMenuButtonSkin extends SplitMenuButtonSkin {

    public TouchSplitMenuButtonSkin(SplitMenuButton control) {
        super(control);
        touch = new MenuTouch(control, Skins.part(this, "arrow-button"), motion);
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
    private static final CssMetaData<SplitMenuButton, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((TouchSplitMenuButtonSkin) control.getSkin()).motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SplitMenuButtonSkin.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
