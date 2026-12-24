package us.hebi.mobilefx.controls;

import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.shape.Circle;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.transform.Transform;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Draws the status bar and the home indicator of an iPhone 14 Pro for {@link SystemBarsPreview}. The status bar shows
 * 9:41, full signal, full Wi-Fi, and a full battery around the Dynamic Island. The home indicator is centered in the
 * bottom band. Any width gets the layout of an iPhone with an island, but the status bar moves up to the middle of the
 * band if the band is lower than on this iPhone.
 * <p>
 * The glyphs are paths instead of the font and the icons of the OS, so they look the same on every platform. This class
 * is only public for the stylesheet and is not an API for apps.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
@Reachable(condition = SystemBarsPreview.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoSystemBarsPreviewSkin extends SystemBarsPreviewSkin {

    public CupertinoSystemBarsPreviewSkin(SystemBarsPreview control) {
        super(control);
        addIcons();
        row.getChildren().addAll(clock, icons);
        statusBar.getChildren().add(row);
        homeIndicator.getStyleClass().add("home-indicator");
        homeIndicator.setArcWidth(5);
        homeIndicator.setArcHeight(5);
        navigationBar.getChildren().add(fill(homeIndicator));
        navigationBar.setMouseTransparent(true);
        // When the skin changes, Control keeps the parts of the old skin. This replaces them.
        getChildren().setAll(statusBar, navigationBar);
    }

    // [pt] Measured on the iPhone 14 Pro simulator with iOS 27 in demo mode, except for the width of the island, which
    // is from platform knowledge. In a lower band the row is centered on the middle of the battery at 28.67.
    // The home indicator follows MTLumaDodgePillSettings of MaterialKit in the runtime of iOS 27. The width is
    // minimumWidthForUserInterfaceIdiom:screen: (0.3574 of the short side), the height is phoneHeight, and the distance
    // to the bottom of the band is phoneEdgeSpacing. It is centered like SBHomeGrabberView in SpringBoard.
    @Override
    void layoutBars(double width, double height, Insets band) {
        row.setLayoutY(Math.min(0, band.getTop() / 2 - 28.67));
        double ear = (width - IOS_ISLAND_WIDTH) / 2;
        clock.setLayoutX(ear / 2 + 4.33);
        icons.setLayoutX(width - ear / 2 - 5.58);
        var scene = getSkinnable().getScene();
        double shortSide = scene == null ? width : Math.min(scene.getWidth(), scene.getHeight());
        homeIndicator.setWidth(Math.round(0.3574 * shortSide));
        homeIndicator.setLayoutX((width - homeIndicator.getWidth()) / 2);
        homeIndicator.setLayoutY(band.getBottom() - 8 - 5);
    }

    // [pt] x from the origin of the icons between the signal and the battery, y from the top of the status bar
    private void addIcons() {
        double[] heights = {6.33, 8.67, 11, 13.67};
        for (int i = 0; i < heights.length; i++) {
            var signal = new Rectangle(-42.5 + i * 5.67, 36.17 - heights[i], 3.33, heights[i]);
            signal.setArcWidth(2.33);
            signal.setArcHeight(2.33);
            icons.getChildren().add(fill(signal));
        }
        double wifi = -4.5;
        icons.getChildren().addAll(
                createFan(wifi, 36.33, 0, 4.4),
                createFan(wifi, 36.33, 6.5, 9.33),
                createFan(wifi, 36.33, 11.5, 14.33));
        var body = new Rectangle(13.5, 21.83, 26.67, 13.67);
        body.setArcWidth(8.67);
        body.setArcHeight(8.67);
        var terminal = new SVGPath();
        terminal.setContent("M0,0 H0.5 A1.5,1.5 0 0,1 2,1.5 V3.17 A1.5,1.5 0 0,1 0.5,4.67 H0 Z");
        terminal.setLayoutX(40.5);
        terminal.setLayoutY(26.33);
        terminal.setOpacity(0.4);
        icons.getChildren().addAll(fill(body), fill(terminal));
    }

    // "9:41" in custom digits with the size and stroke of SF Pro as measured on the simulator. The digits are centered
    // on x and stand on the baseline. The horizontal strokes are thinner than the stems, as in SF.
    private static Group createClock(double baseline) {
        var bowl = new SVGPath();
        bowl.setContent("M-16.48,-8.67 A4.67,4.33 0 1,1 -7.14,-8.67 A4.67,4.33 0 1,1 -16.48,-8.67 Z"
                + " M-14.23,-8.57 A2.42,2.58 0 1,1 -9.39,-8.57 A2.42,2.58 0 1,1 -14.23,-8.57 Z");
        bowl.setFillRule(FillRule.EVEN_ODD);
        var tail = new SVGPath();
        tail.setContent("M-8.14,-8.67 L-8.14,-5.17 C-8.14,-2.17 -9.64,-0.67 -11.97,-0.67"
                + " C-13.47,-0.67 -14.64,-1.34 -15.14,-2.51");
        tail.setFill(null);
        tail.setStrokeWidth(2);
        tail.setStrokeLineCap(StrokeLineCap.BUTT);
        var four = new SVGPath();
        four.setContent("M5.1,-12.67 L8.1,-12.67 L8.1,-4.2 L9.76,-4.2 L9.76,-2.35 L8.1,-2.35 L8.1,0 L5.97,0"
                + " L5.97,-2.35 L-0.07,-2.35 L-0.07,-4.2 Z M5.97,-11.27 L5.97,-4.2 L2.03,-4.2 Z");
        four.setFillRule(FillRule.EVEN_ODD);
        var one = new SVGPath();
        one.setContent("M13.97,-12.67 L16.47,-12.67 L16.47,0 L14.21,0 L14.21,-10.33 L11.14,-8.17 L11.14,-10.33 Z");
        var clock = new Group(fill(bowl), stroke(tail), fill(new Circle(-3.77, -9.62, 1.37)),
                fill(new Circle(-3.77, -3.07, 1.37)), fill(four), fill(one));
        clock.getTransforms().add(Transform.translate(0, baseline));
        return clock;
    }

    private static final double IOS_ISLAND_WIDTH = 126;

    private final Group row = new Group();
    private final Group clock = createClock(35.17);
    private final Group icons = new Group();
    private final Rectangle homeIndicator = new Rectangle(0, 5);

}
