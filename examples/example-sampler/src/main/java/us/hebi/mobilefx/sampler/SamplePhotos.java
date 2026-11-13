package us.hebi.mobilefx.sampler;

import javafx.scene.image.Image;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HEBI's robots and actuators for the photo, carousel and avatar pages, the robots as photos and square avatars and
 * the actuators as avatars (sources in photos/README.md). Loaded once, on the FX thread.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(resources = {"photos/*.jpg", "photos/*.png"})
final class SamplePhotos {

    static List<Image> all() {
        if (photos == null) {
            photos = ROBOTS.stream().map(name -> load(file(name, ""))).toList();
        }
        return photos;
    }

    static List<String> captions() {
        return ROBOTS;
    }

    /**
     * The square picture of a robot of {@link #captions()} or of an actuator of {@link #ACTUATORS}
     */
    static Image avatar(String name) {
        return avatars.computeIfAbsent(name, key -> load(ACTUATORS.contains(key)
                ? key.toLowerCase() + ".png"
                : file(key, "-avatar")));
    }

    // the CAD renders are PNGs on a transparent background, the photographed robots JPEGs
    private static String file(String robot, String suffix) {
        return robot.toLowerCase() + suffix + (PHOTOGRAPHED.contains(robot) ? ".jpg" : ".png");
    }

    /**
     * Any picture of the photos directory by its file name
     */
    static Image photo(String file) {
        return load(file);
    }

    private static Image load(String file) {
        var url = SamplePhotos.class.getResource("photos/" + file);
        if (url == null) {
            throw new IllegalArgumentException("No sample photo " + file);
        }
        return new Image(url.toExternalForm());
    }

    private SamplePhotos() {
    }

    static final List<String> ACTUATORS = List.of("T-Series", "R-Series", "H-Series");
    private static final List<String> ROBOTS = List.of("Tready", "Maggie", "Rosie", "Daisy", "Treadward", "Inchworm");
    static final List<String> PHOTOGRAPHED = List.of("Treadward", "Inchworm");
    private static final Map<String, Image> avatars = new HashMap<>();
    private static List<Image> photos;

}
