package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Carousel;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.PageIndicator;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.TextRole;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Carousels in each layout, a pager, and page indicators. Each one starts at a different robot.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
@Reachable(resources = "carousels.css")
final class CarouselsPage {

    static Region create() {
        // last, so the carousels above stay where the phone scripts find them
        var paged = createCarousel(Carousel.Layout.HERO, getRobotsFrom("Inchworm"), 200);
        var pager = new Pager(createRobotPages(getRobotsFrom("Daisy"), 200));
        pager.getStylesheets().add(PAGER_PICTURES);
        return createColumn(
                createSectionTitle("Multi-browse", "Carousel"), createCarousel(Carousel.Layout.MULTI_BROWSE, getRendersFrom("Tready"), 160),
                createSectionTitle("Hero", "Carousel"), createCarousel(Carousel.Layout.HERO, getRobotsFrom("Treadward"), 200),
                createSectionTitle("Uncontained", "Carousel"), createCarousel(Carousel.Layout.UNCONTAINED, getRendersFrom("Rosie"), 120),
                createSectionTitle("Hero with page dots", "Carousel · PageIndicator"), paged, new StackPane(new PageIndicator(paged)),
                createSectionTitle("Pager with page dots", "Pager · PageIndicator"), pager, new StackPane(new PageIndicator(pager)));
    }

    private static Carousel createCarousel(Carousel.Layout layout, List<String> robots, double height) {
        var carousel = new Carousel(robots.stream().map(robot -> (Node) createPicture(robot, height)).toList());
        carousel.setLayout(layout);
        return carousel;
    }

    // all robots in order, starting with the given one
    private static List<String> getRobotsFrom(String first) {
        var robots = new ArrayList<>(SamplePhotos.getCaptions());
        Collections.rotate(robots, -robots.indexOf(first));
        return robots;
    }

    // without the photographs, because the narrow items would crop them
    private static List<String> getRendersFrom(String first) {
        var robots = getRobotsFrom(first);
        robots.removeAll(SamplePhotos.PHOTOGRAPHED);
        return robots;
    }

    private static Region createPicture(String robot, double height) {
        var picture = new ImageRegion(SamplePhotos.getThumbnails().get(SamplePhotos.getCaptions().indexOf(robot)));
        picture.setPrefHeight(height);
        // CAD renders are shown completely with a margin, photographs are cropped to the item
        if (!SamplePhotos.PHOTOGRAPHED.contains(robot)) {
            picture.setContentMode(ImageRegion.ContentMode.FIT);
            picture.setPadding(new Insets(Math.round(height * RENDER_MARGIN)));
        }
        picture.setAccessibleText(robot);
        return picture;
    }

    // the picture of a robot with the name and the page number below
    private static List<Node> createRobotPages(List<String> robots, double height) {
        var pages = new ArrayList<Node>();
        for (String robot : robots) {
            var picture = createPicture(robot, height);
            picture.getStyleClass().add("robot-picture");
            pages.add(new VBox(4, picture, TextRole.HEADLINE.createLabel(robot), TextRole.SUBHEADLINE.createLabel("Page " + (pages.size() + 1))));
        }
        return pages;
    }

    // the margin around a CAD render, relative to the height of the picture
    private static final double RENDER_MARGIN = 0.08;
    // rounds the pictures of the pager like the items of a carousel, with shape.$radius-large of each platform
    private static final String PAGER_PICTURES = CarouselsPage.class.getResource("carousels.css").toExternalForm();

    private CarouselsPage() {
    }

}
