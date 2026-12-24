package us.hebi.mobilefx.sampler.apps.gallery;

import javafx.scene.image.Image;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.sampler.SamplePhotos;
import us.hebi.mobilefx.sampler.apps.video.VideoPage;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The albums of the Gallery: the robots of the sampler, press photos of HEBI (assets/README.md), and the bundled video
 * clip. Each picture has a thumbnail for the grid. The full size loads the first time the viewer asks for it.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "photos/*.jpg")
final class Albums {

    record Album(String name, List<Photo> photos) {
    }

    static final class Photo {

        Photo(String caption, Image thumbnail, Supplier<Image> loader, String video) {
            this.caption = caption;
            this.thumbnail = thumbnail;
            this.loader = loader;
            this.video = video;
        }

        String getCaption() {
            return caption;
        }

        Image getThumbnail() {
            return thumbnail;
        }

        /** The URL of the video, or null for a picture */
        String getVideo() {
            return video;
        }

        Image getFullImage() {
            if (full == null) {
                full = loader.get();
            }
            return full;
        }

        private final String caption;
        private final Image thumbnail;
        private final Supplier<Image> loader;
        private final String video;
        private Image full;

    }

    static List<Album> getAll() {
        return ALL;
    }

    static List<Photo> getPhotos() {
        return ALL.stream().flatMap(album -> album.photos().stream()).toList();
    }

    private static Album createRobotAlbum() {
        var photos = new ArrayList<Photo>();
        for (int i = 0; i < SamplePhotos.getCaptions().size(); i++) {
            int index = i;
            photos.add(new Photo(SamplePhotos.getCaptions().get(i), SamplePhotos.getThumbnails().get(i), () -> SamplePhotos.getPhotos().get(index), null));
        }
        return new Album("Robots", photos);
    }

    // file-thumb.jpg is the thumbnail, and file.jpg is the full size, which loads in the background
    private static Photo createPhoto(String file, String caption) {
        String path = "photos/" + file;
        return new Photo(caption, new Image(getUrl(path + "-thumb.jpg")), () -> new Image(getUrl(path + ".jpg"), true), null);
    }

    // the clip that VideoPage plays, with the poster as the thumbnail
    private static Photo createVideo(String file, String caption) {
        var thumbnail = new Image(VideoPage.class.getResource(file + "-thumb.jpg").toExternalForm());
        return new Photo(caption, thumbnail, () -> thumbnail, VideoPage.class.getResource(file + ".mp4").toExternalForm());
    }

    static String getUrl(String path) {
        return Albums.class.getResource(path).toExternalForm();
    }

    private static final List<Album> ALL = List.of(
            createRobotAlbum(),
            new Album("Field", List.of(
                    createPhoto("allegheny-river", "Arm in the Allegheny River"),
                    createPhoto("tready-and-maggie", "Tready and Maggie"),
                    createPhoto("r8-under-water", "R8 under water"),
                    createPhoto("armadas-inchworm", "Inchworm for NASA ARMADAS"),
                    createPhoto("hexapod-lily", "Hexapod Lily"))),
            new Album("Actuators", List.of(
                    createPhoto("h25", "H25 actuator"),
                    createPhoto("r8-r25", "R8 and R25"),
                    createPhoto("t5-t8-t25", "T5, T8, and T25"))),
            new Album("Videos", List.of(
                    createVideo("clip", "From actuator to robot"))));

}
