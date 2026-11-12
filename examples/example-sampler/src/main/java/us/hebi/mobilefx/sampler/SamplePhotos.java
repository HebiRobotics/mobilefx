package us.hebi.mobilefx.sampler;

import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.List;

/**
 * Pictures of the robots for the photo, carousel and avatar pages, drawn in code so that the sampler carries no
 * image files: an arm on a lab bench (landscape), a gripper (portrait), a mobile base (panorama) and an X8-9 module
 * (square), soft-shaded shapes on a backdrop with the subject in the middle, where the square thumbnails and the
 * avatars cut them. Made once, on the FX thread.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class SamplePhotos {

    static List<Image> all() {
        if (photos == null) {
            photos = List.of(snapshot(arm(), 1200, 900), snapshot(gripper(), 900, 1200),
                    snapshot(mobileBase(), 1800, 600), snapshot(module(), 1000, 1000));
        }
        return photos;
    }

    static List<String> captions() {
        return List.of("Arm, lab bench", "Gripper", "Mobile base", "X8-9 module");
    }

    // a wall with a pegboard, the bench, and the arm reaching down for an orange block
    private static Group arm() {
        var drawing = new Group(
                rectangle(0, 0, 1200, 700, vertical(Color.web("#E9EDF1"), Color.web("#D6DCE2"))),
                rectangle(0, 700, 1200, 24, Color.web("#C2B49F")),
                rectangle(0, 724, 1200, 176, vertical(Color.web("#A8977E"), Color.web("#8E7D66"))));
        var board = rectangle(700, 110, 420, 380, Color.web("#CDD4DB"));
        board.setArcWidth(24);
        board.setArcHeight(24);
        drawing.getChildren().add(board);
        for (int x = 730; x < 1100; x += 30) {
            for (int y = 140; y < 480; y += 30) {
                drawing.getChildren().add(new Circle(x, y, 4, Color.web("#B4BDC6")));
            }
        }
        drawing.getChildren().addAll(
                shadow(390, 706, 150, 14), shadow(880, 706, 60, 8),
                rectangle(310, 684, 160, 16, Color.web("#3A4046")),
                link(380, 510, 640, 300, 40), link(640, 300, 880, 380, 34), link(880, 380, 880, 480, 30),
                rectangle(345, 520, 70, 60, aluminum()),
                module(380, 630, 104, 96), joint(380, 510, 104),
                joint(640, 300, 96), joint(880, 380, 84), joint(880, 480, 76),
                fingers(880, 520, 90, 150, 18),
                block(880, 706, 60));
        return drawing;
    }

    // the gripper close up on a seamless backdrop, holding an orange ball
    private static Group gripper() {
        var drawing = new Group(backdrop(900, 1200), shadow(450, 1090, 200, 26),
                rectangle(436, 0, 28, 200, Color.web("#2A2E33")));
        var ball = new Circle(450, 860, 130, new RadialGradient(0, 0, 0.35, 0.3, 0.75, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#F5A27B")), new Stop(0.55, ORANGE), new Stop(1, Color.web("#B8501F"))));
        drawing.getChildren().addAll(joint(450, 330, 300), fingers(450, 500, 260, 440, 80), ball);
        return drawing;
    }

    // a side view of the base with its drive wheels and a lidar on top
    private static Group mobileBase() {
        var floor = rectangle(0, 470, 1800, 130, vertical(Color.web("#D3D9DF"), Color.web("#E6EAEE")));
        var drawing = new Group(backdrop(1800, 470), floor, shadow(900, 474, 360, 18));
        var chassis = rectangle(600, 290, 600, 140, vertical(Color.web("#444A51"), Color.web("#25292D")));
        chassis.setArcWidth(60);
        chassis.setArcHeight(60);
        var deck = rectangle(616, 274, 568, 22, aluminum());
        deck.setArcWidth(12);
        deck.setArcHeight(12);
        var lidar = rectangle(1040, 222, 90, 54, vertical(Color.web("#3A4046"), Color.web("#1F2226")));
        lidar.setArcWidth(18);
        lidar.setArcHeight(18);
        var window = rectangle(1040, 236, 90, 14, Color.web("#5E6A75"));
        var stripe = rectangle(640, 360, 520, 8, ORANGE);
        stripe.setArcWidth(8);
        stripe.setArcHeight(8);
        drawing.getChildren().addAll(deck, lidar, window, chassis, stripe, wheel(720, 400, 70), wheel(1080, 400, 70));
        return drawing;
    }

    // the module face on, its output hub towards the viewer and two ports at its end
    private static Group module() {
        var drawing = new Group(backdrop(1000, 1000), shadow(500, 750, 340, 28), module(500, 480, 660, 440),
                hub(390, 480, 150), label(650, 640, "X8-9"));
        for (double y : List.of(420.0, 500.0)) {
            var port = rectangle(760, y, 44, 30, Color.web("#1C1F22"));
            port.setArcWidth(10);
            port.setArcHeight(10);
            drawing.getChildren().add(port);
        }
        return drawing;
    }

    // a joint with its axis towards the viewer
    private static Group joint(double x, double y, double side) {
        return new Group(module(x, y, side, side), hub(x, y, side * 0.32));
    }

    // a rounded box with an edge for its depth and its status light
    private static Group module(double x, double y, double width, double height) {
        double side = Math.min(width, height);
        double depth = side * 0.06;
        var edge = rectangle(x - width / 2 + depth, y - height / 2 + depth, width, height, Color.web("#1A1D20"));
        var body = rectangle(x - width / 2, y - height / 2, width, height,
                new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE, new Stop(0, Color.web("#4A5057")),
                        new Stop(1, Color.web("#2A2E33"))));
        for (Rectangle shape : List.of(edge, body)) {
            shape.setArcWidth(side * 0.44);
            shape.setArcHeight(side * 0.44);
        }
        var led = new Circle(x + width / 2 - side * 0.14, y - height / 2 + side * 0.14, side * 0.025, Color.web("#5BD47A"));
        return new Group(edge, body, led);
    }

    // the output hub face on: a ring, its face with six bolts and the bore
    private static Group hub(double x, double y, double radius) {
        var ring = new Circle(x, y, radius, aluminum());
        ring.setStroke(Color.web("#7D858D"));
        ring.setStrokeWidth(radius * 0.04);
        var face = new Circle(x, y, radius * 0.8, new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#D9DDE1")), new Stop(1, Color.web("#A9B0B7"))));
        var hub = new Group(ring, face, new Circle(x, y, radius * 0.22, Color.web("#3A4046")));
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI / 3 * i + Math.PI / 6;
            hub.getChildren().add(new Circle(x + Math.cos(angle) * radius * 0.56, y + Math.sin(angle) * radius * 0.56,
                    radius * 0.06, Color.web("#5A6168")));
        }
        return hub;
    }

    // a carbon tube between two joints
    private static Line link(double x1, double y1, double x2, double y2, double width) {
        var tube = new Line(x1, y1, x2, y2);
        tube.setStroke(Color.web("#1F2226"));
        tube.setStrokeWidth(width);
        tube.setStrokeLineCap(StrokeLineCap.ROUND);
        return tube;
    }

    // the gripper's housing under its wrist and two fingers that open as wide as the span
    private static Group fingers(double x, double top, double span, double length, double thickness) {
        var housing = rectangle(x - span / 2 - thickness, top, span + 2 * thickness, thickness * 1.4,
                vertical(Color.web("#3E444A"), Color.web("#24282C")));
        housing.setArcWidth(thickness);
        housing.setArcHeight(thickness);
        var rail = rectangle(x - span / 2, top + thickness * 0.5, span, thickness * 0.3, aluminum());
        var drawing = new Group(housing, rail);
        for (double side : List.of(-1.0, 1.0)) {
            double outer = x + side * (span / 2 + thickness / 2);
            var finger = rectangle(outer - thickness / 2, top + thickness, thickness, length, aluminum());
            finger.setArcWidth(thickness * 0.6);
            finger.setArcHeight(thickness * 0.6);
            var pad = rectangle(side < 0 ? outer + thickness / 2 - thickness * 0.3 : outer - thickness / 2,
                    top + length * 0.55, thickness * 0.3, length * 0.4, Color.web("#2A2E33"));
            pad.setArcWidth(thickness * 0.2);
            pad.setArcHeight(thickness * 0.2);
            drawing.getChildren().addAll(finger, pad);
        }
        return drawing;
    }

    private static Group wheel(double x, double y, double radius) {
        var hub = new Circle(x, y, radius * 0.5, aluminum());
        hub.setStroke(Color.web("#7D858D"));
        hub.setStrokeWidth(3);
        var drawing = new Group(new Circle(x, y, radius, Color.web("#1C1F22")),
                new Circle(x, y, radius * 0.86, Color.web("#2C3035")), hub, new Circle(x, y, radius * 0.12, Color.web("#3A4046")));
        for (int i = 0; i < 5; i++) {
            double angle = 2 * Math.PI / 5 * i;
            drawing.getChildren().add(new Circle(x + Math.cos(angle) * radius * 0.3, y + Math.sin(angle) * radius * 0.3,
                    radius * 0.04, Color.web("#5A6168")));
        }
        return drawing;
    }

    private static Node block(double x, double bottom, double side) {
        var block = rectangle(x - side / 2, bottom - side, side, side, vertical(Color.web("#F08A5C"), Color.web("#C95A27")));
        block.setArcWidth(8);
        block.setArcHeight(8);
        return block;
    }

    private static Text label(double x, double y, String text) {
        var label = new Text(x, y, text);
        label.setFont(Font.font(null, FontWeight.BOLD, 34));
        label.setFill(Color.web("#9AA2AA"));
        return label;
    }

    // a studio's sweep, lighter behind the subject
    private static Rectangle backdrop(double width, double height) {
        return rectangle(0, 0, width, height, new RadialGradient(0, 0, 0.5, 0.4, 0.8, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#F6F7F9")), new Stop(1, Color.web("#CDD4DB"))));
    }

    private static Ellipse shadow(double x, double y, double width, double height) {
        var shadow = new Ellipse(x, y, width, height);
        shadow.setFill(Color.rgb(20, 25, 30, 0.3));
        shadow.setEffect(new GaussianBlur(Math.min(40, height * 1.5)));
        return shadow;
    }

    private static Rectangle rectangle(double x, double y, double width, double height, Paint fill) {
        var rectangle = new Rectangle(x, y, width, height);
        rectangle.setFill(fill);
        return rectangle;
    }

    private static Paint aluminum() {
        return vertical(Color.web("#D4D9DE"), Color.web("#9EA6AE"));
    }

    private static Paint vertical(Color top, Color bottom) {
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, new Stop(0, top), new Stop(1, bottom));
    }

    private static Image snapshot(Group drawing, int width, int height) {
        var parameters = new SnapshotParameters();
        parameters.setViewport(new Rectangle2D(0, 0, width, height));
        return drawing.snapshot(parameters, null);
    }

    private SamplePhotos() {
    }

    private static List<Image> photos;

    private static final Color ORANGE = Color.web("#E96E38");

}
