package us.hebi.mobilefx.sampler;

import javafx.scene.image.Image;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pictures of HEBI robots and actuators for the photo, carousel, and avatar pages. The robots have photos and square
 * avatars, and the actuators only have avatars (see assets/README.md for the sources). The photos, thumbnails, and
 * avatars are loaded once, on the FX thread.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(resources = {"photos/*.jpg", "photos/*.png"})
public final class SamplePhotos {

    public static List<Image> getPhotos() {
        if (photos == null) {
            photos = ROBOTS.stream().map(name -> load(getFileName(name, ""))).toList();
        }
        return photos;
    }

    /**
     * The photos of {@link #getPhotos()} at the smaller size that thumbnails, carousels, and pagers need
     */
    public static List<Image> getThumbnails() {
        if (thumbnails == null) {
            thumbnails = ROBOTS.stream().map(name -> load(findSmallCopy(getFileName(name, "")))).toList();
        }
        return thumbnails;
    }

    public static List<String> getCaptions() {
        return ROBOTS;
    }

    /**
     * The square picture of a robot of {@link #getCaptions()} or of an actuator of {@link #ACTUATORS}, at the size of the
     * largest avatar
     */
    public static Image getAvatar(String name) {
        return avatars.computeIfAbsent(name, key -> load(findSmallCopy(ACTUATORS.contains(key)
                ? key.toLowerCase() + ".png"
                : getFileName(key, "-avatar"))));
    }

    // the CAD renders are PNGs with a transparent background, and the photographed robots are JPEGs
    private static String getFileName(String robot, String suffix) {
        return robot.toLowerCase() + suffix + (PHOTOGRAPHED.contains(robot) ? ".jpg" : ".png");
    }

    // the -small copy, which exists if the picture is larger than it gets drawn (assets/README.md)
    private static String findSmallCopy(String file) {
        int dot = file.lastIndexOf('.');
        String small = file.substring(0, dot) + "-small" + file.substring(dot);
        return SamplePhotos.class.getResource("photos/" + small) != null ? small : file;
    }

    /**
     * Loads any picture in the photos directory by file name
     */
    public static Image loadPhoto(String file) {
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
