package us.hebi.mobilefx.sampler;

import javafx.scene.image.Image;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HEBI's robots and actuators for the photo, carousel, and avatar pages. The robots come as photos and square
 * avatars, the actuators as avatars (sources in assets/README.md). Loaded once, on the FX thread.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(resources = {"photos/*.jpg", "photos/*.png"})
public final class SamplePhotos {

    public static List<Image> all() {
        if (photos == null) {
            photos = ROBOTS.stream().map(name -> load(file(name, ""))).toList();
        }
        return photos;
    }

    /**
     * The photos of {@link #all()} at the size of the thumbnails, carousels and pagers that draw them
     */
    public static List<Image> thumbnails() {
        if (thumbnails == null) {
            thumbnails = ROBOTS.stream().map(name -> load(small(file(name, "")))).toList();
        }
        return thumbnails;
    }

    public static List<String> captions() {
        return ROBOTS;
    }

    /**
     * The square picture of a robot of {@link #captions()} or of an actuator of {@link #ACTUATORS}, as large as the
     * largest avatar
     */
    public static Image avatar(String name) {
        return avatars.computeIfAbsent(name, key -> load(small(ACTUATORS.contains(key)
                ? key.toLowerCase() + ".png"
                : file(key, "-avatar"))));
    }

    // the CAD renders are PNGs on a transparent background, the photographed robots JPEGs
    private static String file(String robot, String suffix) {
        return robot.toLowerCase() + suffix + (PHOTOGRAPHED.contains(robot) ? ".jpg" : ".png");
    }

    // its -small copy where the picture is larger than drawn (assets/README.md)
    private static String small(String file) {
        int dot = file.lastIndexOf('.');
        String small = file.substring(0, dot) + "-small" + file.substring(dot);
        return SamplePhotos.class.getResource("photos/" + small) != null ? small : file;
    }

    /**
     * Any picture of the photos directory by its file name
     */
    public static Image photo(String file) {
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

    public static final List<String> ACTUATORS = List.of("T-Series", "R-Series", "H-Series");
    private static final List<String> ROBOTS = List.of("Tready", "Maggie", "Rosie", "Daisy", "Treadward", "Inchworm");
    static final List<String> PHOTOGRAPHED = List.of("Treadward", "Inchworm");
    private static final Map<String, Image> avatars = new HashMap<>();
    private static List<Image> photos;
    private static List<Image> thumbnails;

}
