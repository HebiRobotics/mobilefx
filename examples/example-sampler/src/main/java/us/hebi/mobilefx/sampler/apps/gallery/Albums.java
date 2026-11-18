package us.hebi.mobilefx.sampler.apps.gallery;

import javafx.scene.image.Image;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.sampler.SamplePhotos;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The Gallery's albums: the sampler's robots, then HEBI's press photos (photos/README.md), each picture with a
 * thumbnail for the grid and its full size loaded the first time the viewer asks for it
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "photos/*.jpg")
final class Albums {

    record Album(String name, List<Photo> photos) {
    }

    static final class Photo {

        Photo(String caption, Image thumbnail, Supplier<Image> loader) {
            this.caption = caption;
            this.thumbnail = thumbnail;
            this.loader = loader;
        }

        String caption() {
            return caption;
        }

        Image thumbnail() {
            return thumbnail;
        }

        Image full() {
            if (full == null) {
                full = loader.get();
            }
            return full;
        }

        private final String caption;
        private final Image thumbnail;
        private final Supplier<Image> loader;
        private Image full;

    }

    static List<Album> all() {
        return ALL;
    }

    static List<Photo> photos() {
        return ALL.stream().flatMap(album -> album.photos().stream()).toList();
    }

    private static Album robots() {
        var photos = new ArrayList<Photo>();
        for (int i = 0; i < SamplePhotos.captions().size(); i++) {
            int index = i;
            photos.add(new Photo(SamplePhotos.captions().get(i), SamplePhotos.thumbnails().get(i), () -> SamplePhotos.all().get(index)));
        }
        return new Album("Robots", photos);
    }

    // file.jpg and file-thumb.jpg, the full size loading in the background
    private static Photo photo(String file, String caption) {
        String path = "photos/" + file;
        return new Photo(caption, new Image(url(path + "-thumb.jpg")), () -> new Image(url(path + ".jpg"), true));
    }

    static String url(String path) {
        return Albums.class.getResource(path).toExternalForm();
    }

    private static final List<Album> ALL = List.of(
            robots(),
            new Album("Field", List.of(
                    photo("allegheny-river", "Arm in the Allegheny River"),
                    photo("tready-and-maggie", "Tready and Maggie"),
                    photo("r8-under-water", "R8 under water"),
                    photo("armadas-inchworm", "Inchworm for NASA ARMADAS"),
                    photo("hexapod-lily", "Hexapod Lily"))),
            new Album("Actuators", List.of(
                    photo("h25", "H25 actuator"),
                    photo("r8-r25", "R8 and R25"),
                    photo("t5-t8-t25", "T5, T8 and T25"),
                    photo("h-inchworm", "H-Series inchworm"))));

}
