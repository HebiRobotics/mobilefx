package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Carousel;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.PageIndicator;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.TextRole;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Carousels in each layout, a pager and page indicators
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class CarouselsPage {

    static Region create() {
        // last, so the carousels above stay where the phone scripts find them
        var paged = carousel(Carousel.Layout.HERO, 200);
        var pager = new Pager(robotPages(200));
        pager.getStylesheets().add(PAGER_PICTURES);
        return column(
                section("Multi-browse", "Carousel"), carousel(Carousel.Layout.MULTI_BROWSE, 160),
                section("Hero", "Carousel"), carousel(Carousel.Layout.HERO, 200),
                section("Uncontained", "Carousel"), carousel(Carousel.Layout.UNCONTAINED, 120),
                section("Hero with page dots", "Carousel · PageIndicator"), paged, new StackPane(new PageIndicator(paged)),
                section("Pager with page dots", "Pager · PageIndicator"), pager, new StackPane(new PageIndicator(pager)));
    }

    private static Carousel carousel(Carousel.Layout layout, double height) {
        var carousel = new Carousel(pictures(height));
        carousel.setLayout(layout);
        return carousel;
    }

    // the robots' CAD renders, each as a carousel item, without the photographs that the tall items would crop
    private static List<Node> pictures(double height) {
        var pictures = new ArrayList<Node>();
        for (int i = 0; i < SamplePhotos.all().size(); i++) {
            if (!SamplePhotos.PHOTOGRAPHED.contains(SamplePhotos.captions().get(i))) {
                pictures.add(picture(i, height));
            }
        }
        return pictures;
    }

    private static Region picture(int index, double height) {
        var picture = new ImageRegion(SamplePhotos.thumbnails().get(index));
        picture.setPrefHeight(height);
        // the CAD renders whole with a margin, the photographs cut to the item
        if (!SamplePhotos.PHOTOGRAPHED.contains(SamplePhotos.captions().get(index))) {
            picture.setContentScale(ImageRegion.ContentScale.FIT);
            picture.setPadding(new Insets(Math.round(height * RENDER_MARGIN)));
        }
        picture.setAccessibleText(SamplePhotos.captions().get(index));
        return picture;
    }

    // a robot's picture with its name and the page's number below
    private static List<Node> robotPages(double height) {
        var pages = new ArrayList<Node>();
        for (int i = 0; i < 6; i++) {
            var picture = picture(i, height);
            picture.getStyleClass().add("robot-picture");
            pages.add(new VBox(4, picture, TextRole.HEADLINE.label(SamplePhotos.captions().get(i)), TextRole.SUBHEADLINE.label("Page " + (i + 1))));
        }
        return pages;
    }

    // of a picture's height around a CAD render that fits inside it
    private static final double RENDER_MARGIN = 0.08;
    // the pager's pictures rounded as the carousel's items, shape's radius-large of each platform
    private static final String PAGER_PICTURES = "data:text/css;base64," + Base64.getEncoder().encodeToString((
            ".root:ios .robot-picture { -fx-background-radius: 18px; }"
                    + " .root:android .robot-picture { -fx-background-radius: 28px; }").getBytes(StandardCharsets.UTF_8));

    private CarouselsPage() {
    }

}
