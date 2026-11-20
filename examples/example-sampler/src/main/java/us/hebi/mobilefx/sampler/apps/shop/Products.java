package us.hebi.mobilefx.sampler.apps.shop;

import javafx.scene.image.Image;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;

/**
 * A few of HEBI's parts as shophebi.com lists them, with a picture each and the variants of the shop's product page
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "products/*.png")
final class Products {

    enum Collection {

        ACTUATORS("Actuators"),
        BRACKETS("Brackets"),
        ELECTRICAL("Electrical"),
        MOBILE("Platforms"),
        ARMS("Arms"),
        CAMERAS("Cameras");

        Collection(String text) {
            this.text = text;
        }

        String text() {
            return text;
        }

        private final String text;

    }

    record Product(String name, Collection collection, String text, Image picture, List<String> variants) {
    }

    static List<Product> all() {
        return List.of(
                product("T-Series Actuator", Collection.ACTUATORS, "t-series.png",
                        "Series elastic actuators that control position, velocity and torque at once, for robots of any configuration.",
                        "T5-1", "T5-4", "T5-9", "T8-3", "T8-9", "T8-16", "T25-8", "T25-20", "T25-40"),
                product("R-Series Actuator", Collection.ACTUATORS, "r-series.png",
                        "The T-Series sealed to IP67, for robots that work in wet, dirty or outdoor environments.",
                        "R8-3", "R8-9", "R8-16", "R25-8", "R25-20", "R25-40"),
                product("H-Series Actuator", Collection.ACTUATORS, "h-series.png",
                        "Precision and torque for custom robots in rugged, challenging environments.",
                        "H25-45", "H25-90", "H25-140"),
                product("Aluminum Tube", Collection.BRACKETS, "tube.png",
                        "Tubing with index holes that mount modules and accessories accurately along an arm.",
                        "150 mm", "300 mm", "500 mm"),
                product("Light 90-Degree Bracket", Collection.BRACKETS, "light-bracket.png",
                        "Mounts R-Series and T-Series actuators at a right angle, to the left or the right."),
                product("H25 Arm Link", Collection.BRACKETS, "h25-arm-link.png",
                        "Heavy duty links that connect to each other or to H25 actuators to make custom arms.",
                        "100 mm", "150 mm", "200 mm", "300 mm"),
                product("I/O Board", Collection.ELECTRICAL, "io-board.png",
                        "Brings load cells, pressure sensors, limit switches and other low-level sensors into HEBI's APIs."),
                product("Gripper", Collection.ELECTRICAL, "gripper.png",
                        "A lightweight two-finger gripper with continuous rotation and customizable fingers."),
                product("Tready", Collection.MOBILE, "tready.png",
                        "A tracked flipper base that climbs stairs, crosses uneven terrain and reaches confined spaces."),
                product("Rosie", Collection.MOBILE, "rosie.png",
                        "A 6-DoF arm with a gripper on an omni-directional base, an easy mobile manipulator for research."),
                product("Daisy", Collection.MOBILE, "daisy.png",
                        "A six-legged walking robot kit with 18 degrees of freedom, driven by remote control."),
                product("6-DoF T-Series Arm", Collection.ARMS, "t-series-arm.png",
                        "A six-axis arm of T-Series actuators, the gripper sold separately."),
                product("T25/T8 7-DoF Arm", Collection.ARMS, "t25-t8-arm.png",
                        "HEBI's most powerful T-Series arm, with T25 actuators at the shoulder."),
                product("R25/R8 7-DoF Arm", Collection.ARMS, "r25-r8-arm.png",
                        "A long-reach sealed arm with R25 actuators at the first and third joints."),
                product("CR1 Inspection Camera", Collection.CAMERAS, "cr1-camera.png",
                        "A sealed, rugged high definition camera with low latency for teleoperation and inspection.",
                        "RJ45 and wire seal", "Subconn connector"));
    }

    private static Product product(String name, Collection collection, String picture, String text, String... variants) {
        var image = new Image(Products.class.getResource("products/" + picture).toExternalForm());
        return new Product(name, collection, text, image, List.of(variants));
    }

}
