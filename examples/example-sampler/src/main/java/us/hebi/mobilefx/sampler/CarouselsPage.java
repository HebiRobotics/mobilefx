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

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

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
        var paged = carousel(Carousel.Layout.HERO, robotsFrom("Inchworm"), 200);
        var pager = new Pager(robotPages(robotsFrom("Daisy"), 200));
        pager.getStylesheets().add(PAGER_PICTURES);
        return column(
                section("Multi-browse", "Carousel"), carousel(Carousel.Layout.MULTI_BROWSE, rendersFrom("Tready"), 160),
                section("Hero", "Carousel"), carousel(Carousel.Layout.HERO, robotsFrom("Treadward"), 200),
                section("Uncontained", "Carousel"), carousel(Carousel.Layout.UNCONTAINED, rendersFrom("Rosie"), 120),
                section("Hero with page dots", "Carousel · PageIndicator"), paged, new StackPane(new PageIndicator(paged)),
                section("Pager with page dots", "Pager · PageIndicator"), pager, new StackPane(new PageIndicator(pager)));
    }

    private static Carousel carousel(Carousel.Layout layout, List<String> robots, double height) {
        var carousel = new Carousel(robots.stream().map(robot -> (Node) picture(robot, height)).toList());
        carousel.setLayout(layout);
        return carousel;
    }

    // all robots in order, starting with the given one
    private static List<String> robotsFrom(String first) {
        var robots = new ArrayList<>(SamplePhotos.captions());
        Collections.rotate(robots, -robots.indexOf(first));
        return robots;
    }

    // without the photographs, because the narrow items would crop them
    private static List<String> rendersFrom(String first) {
        var robots = robotsFrom(first);
        robots.removeAll(SamplePhotos.PHOTOGRAPHED);
        return robots;
    }

    private static Region picture(String robot, double height) {
        var picture = new ImageRegion(SamplePhotos.thumbnails().get(SamplePhotos.captions().indexOf(robot)));
        picture.setPrefHeight(height);
        // the CAD renders whole with a margin, the photographs cut to the item
        if (!SamplePhotos.PHOTOGRAPHED.contains(robot)) {
            picture.setContentScale(ImageRegion.ContentScale.FIT);
            picture.setPadding(new Insets(Math.round(height * RENDER_MARGIN)));
        }
        picture.setAccessibleText(robot);
        return picture;
    }

    // a robot's picture with its name and the page's number below
    private static List<Node> robotPages(List<String> robots, double height) {
        var pages = new ArrayList<Node>();
        for (String robot : robots) {
            var picture = picture(robot, height);
            picture.getStyleClass().add("robot-picture");
            pages.add(new VBox(4, picture, TextRole.HEADLINE.label(robot), TextRole.SUBHEADLINE.label("Page " + (pages.size() + 1))));
        }
        return pages;
    }

    // of a picture's height around a CAD render that fits inside it
    private static final double RENDER_MARGIN = 0.08;
    // the pager's pictures rounded as the carousel's items, shape's radius-large of each platform
    private static final String PAGER_PICTURES = CarouselsPage.class.getResource("carousels.css").toExternalForm();

    private CarouselsPage() {
    }

}
