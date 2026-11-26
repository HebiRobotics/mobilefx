package us.hebi.mobilefx.sampler;

import javafx.scene.Node;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.CardGrid;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.flow;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.reading;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Cards of each kind, titled panes and an accordion
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class CardsPage {

    static Region create() {
        return joined(new ListSection("Cards"), cards(), new ListSection("Sections"), sections());
    }

    private static Region cards() {
        return column(
                section("Filled card", "Card"), card("Filled", "The platform's card surface with the medium radius.", "Action", Card.Kind.FILLED),
                section("Outlined card", "Card"), card("Outlined", "On the page color with a border.", "Action", Card.Kind.OUTLINED),
                section("Elevated card", "Card"), card("Elevated", "Raised from the page by a shadow.", "Action", Card.Kind.ELEVATED),
                section("Card grid", "CardGrid"), cardGrid(),
                section("Photo grid", "CardGrid"), photoGrid());
    }

    private static Region cardGrid() {
        var second = new Label("Columns share the row's width above the minimum column width.");
        second.setWrapText(true);
        var third = new Label("Next row on a phone");
        third.setWrapText(true);
        return new CardGrid(new Card(TextRole.TITLE_3.label("Card 1"), new Label("Short content")),
                new Card(TextRole.TITLE_3.label("Card 2"), second),
                new Card(TextRole.TITLE_3.label("Card 3"), third));
    }

    private static Region photoGrid() {
        var grid = new CardGrid(SamplePhotos.thumbnails().stream().map(ImageRegion::new).toArray(Node[]::new));
        grid.setAspectRatio(1);
        grid.setMinColumnWidth(96);
        grid.getStyleClass().add(Styles.PHOTOS);
        return grid;
    }

    // TitledPane and Accordion as expandable sections
    private static Region sections() {
        var open = new TitledPane("TitledPane, open", new VBox(reading("Its content under the title", "Value"),
                reading("A second row", "Value"), reading("A third row", "Value")));
        open.getStylesheets().add(ROWS_CONTENT);
        var closed = new TitledPane("TitledPane, closed", new Label("Shown after a tap on the title"));
        closed.setExpanded(false);
        var accordion = new Accordion(
                new TitledPane("Section 1", new Label("Content")),
                new TitledPane("Section 2", new Label("Content")),
                new TitledPane("Section 3", new Label("Content")));
        accordion.setExpandedPane(accordion.getPanes().get(0));
        return column(
                section("Titled panes", "TitledPane"), open, closed,
                section("Accordion", "Accordion"), accordion);
    }

    private static Region card(String title, String text, String action, Card.Kind kind) {
        var body = new Label(text);
        body.setWrapText(true);
        return new Card(kind, TextRole.TITLE_3.label(title), body, flow(new Button(action)));
    }

    // a titled pane over list rows, which bring the content's side inset themselves
    private static final String ROWS_CONTENT = "data:text/css;base64," + Base64.getEncoder().encodeToString(
            ".titled-pane > .content { -fx-padding: 0 0 8px 0; }".getBytes(StandardCharsets.UTF_8));

    private CardsPage() {
    }

}
