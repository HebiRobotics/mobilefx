package us.hebi.mobilefx.controls;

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

/**
 * Shows the bars of a {@link SystemBarsPreview} in the safe area. The nodes of the status bar are relative to the top,
 * and the nodes of the navigation bar are relative to the top left of the area for the bar. This area is at the bottom,
 * unless a skin moves it to a side. The status bar ignores the sides.
 * <p>
 * A bar is only visible if the property is on and the area is at least one output pixel high or wide.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
abstract class SystemBarsPreviewSkin extends SkinBase<SystemBarsPreview> {

    SystemBarsPreviewSkin(SystemBarsPreview control) {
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
        var band = getBand();
        var side = getNavigationSide(band);
        navigationBar.setLayoutX(side == Side.RIGHT ? width - band.getRight() : 0);
        navigationBar.setLayoutY(side == Side.BOTTOM ? height - band.getBottom() : 0);
        layoutBars(width, height, band);
    }

    /**
     * Places the nodes of the bars for the given size of the control. The band is the safe area in [scene px].
     */
    abstract void layoutBars(double width, double height, Insets band);

    // the side of the navigation bar, the bottom unless a skin moves it to the left or right
    Side getNavigationSide(Insets band) {
        return Side.BOTTOM;
    }

    private void update() {
        var control = getSkinnable();
        var band = getBand();
        statusBar.setVisible(control.isStatusBarVisible() && isDrawn(band.getTop()));
        var side = getNavigationSide(band);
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

    // [scene px] the safe area of the control or of the system, empty for none
    private Insets getBand() {
        var own = getSkinnable().getSafeArea();
        var safeArea = own != null ? own : MobileTheme.getSystemSafeArea();
        return safeArea != null ? safeArea : Insets.EMPTY;
    }

    // a 90 degree slice of a ring around the apex with rounded corners, or a pie slice if the inner radius is 0
    static Path createFan(double x, double apex, double inner, double outer) {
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
