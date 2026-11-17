package us.hebi.mobilefx.testing;

import javafx.geometry.Insets;
import javafx.geometry.Side;
import javafx.scene.Group;
import javafx.scene.control.SkinBase;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineJoin;
import us.hebi.mobilefx.controls.MobileTheme;

/**
 * The bars of a {@link FakeSystemBars} in the bands of its safe area, the status bar's group from the top and the
 * navigation bar's from its band's top left, each visible while its property is on and its band is at least one output
 * pixel. The navigation bar's band is the bottom unless a skin moves it to a side, the status bar ignores the sides.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
abstract class FakeSystemBarsSkin extends SkinBase<FakeSystemBars> {

    FakeSystemBarsSkin(FakeSystemBars control) {
        super(control);
        statusBar.setManaged(false);
        statusBar.setMouseTransparent(true);
        navigationBar.setManaged(false);
        registerChangeListener(control.statusBarVisibleProperty(), obs -> update());
        registerChangeListener(control.navigationBarVisibleProperty(), obs -> update());
        registerChangeListener(control.navigationModeProperty(), obs -> update());
        registerChangeListener(control.safeAreaProperty(), obs -> update());
        registerChangeListener(MobileTheme.systemSafeAreaProperty(), obs -> update());
        update();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        var band = band();
        var side = navigationSide(band);
        navigationBar.setLayoutX(side == Side.RIGHT ? width - band.getRight() : 0);
        navigationBar.setLayoutY(side == Side.BOTTOM ? height - band.getBottom() : 0);
        layoutBars(width, height, band);
    }

    /**
     * [scene px] places the bars' nodes in the bands of a control the size
     */
    abstract void layoutBars(double width, double height, Insets band);

    // the navigation bar's band, the bottom unless a skin moves it to the left or right
    Side navigationSide(Insets band) {
        return Side.BOTTOM;
    }

    private void update() {
        var control = getSkinnable();
        var band = band();
        statusBar.setVisible(control.isStatusBarVisible() && isDrawn(band.getTop()));
        var side = navigationSide(band);
        double thickness = side == Side.BOTTOM ? band.getBottom() : side == Side.LEFT ? band.getLeft() : band.getRight();
        navigationBar.setVisible(control.isNavigationBarVisible() && isDrawn(thickness));
        control.requestLayout();
    }

    // at least one pixel of the window
    boolean isDrawn(double band) {
        var scene = getSkinnable().getScene();
        double scale = scene == null || scene.getWindow() == null ? 1 : scene.getWindow().getOutputScaleX();
        return Math.round(band * scale) >= 1;
    }

    // [scene px] the control's or the system's, empty for none
    private Insets band() {
        var own = getSkinnable().getSafeArea();
        var safeArea = own != null ? own : MobileTheme.getSystemSafeArea();
        return safeArea != null ? safeArea : Insets.EMPTY;
    }

    // a 90 degree slice of a ring around the apex, a pie slice without an inner radius, its corners rounded
    static Path fan(double x, double apex, double inner, double outer) {
        double round = 0.5;
        double half = Math.toRadians(45);
        double r = outer - round;
        double angle = half - Math.asin(round / r);
        var path = new Path(new MoveTo(x - r * Math.sin(angle), apex - r * Math.cos(angle)),
                new ArcTo(r, r, 0, x + r * Math.sin(angle), apex - r * Math.cos(angle), false, true));
        if (inner == 0) {
            path.getElements().add(new LineTo(x, apex - round * Math.sqrt(2)));
        } else {
            r = inner + round;
            angle = half - Math.asin(round / r);
            path.getElements().addAll(new LineTo(x + r * Math.sin(angle), apex - r * Math.cos(angle)),
                    new ArcTo(r, r, 0, x - r * Math.sin(angle), apex - r * Math.cos(angle), false, false));
        }
        path.getElements().add(new ClosePath());
        path.setStrokeWidth(2 * round);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        return stroke(fill(path));
    }

    static <T extends Shape> T fill(T shape) {
        shape.getStyleClass().add("fill");
        return shape;
    }

    static <T extends Shape> T stroke(T shape) {
        shape.getStyleClass().add("stroke");
        return shape;
    }

    final Group statusBar = new Group();
    final Group navigationBar = new Group();

}
