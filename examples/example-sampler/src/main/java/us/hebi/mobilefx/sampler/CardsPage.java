package us.hebi.mobilefx.sampler;

import javafx.scene.Node;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.CardGrid;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createGroupHeader;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createReadingRow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Cards of each kind, titled panes, and an accordion
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
@Reachable(resources = "cards.css")
final class CardsPage {

    static Region create() {
        return createPage(createGroupHeader("Cards"), createCards(), createGroupHeader("Sections"), createSections());
    }

    private static Region createCards() {
        return createColumn(
                createSectionTitle("Filled card", "Card"), createCard("Filled", "The platform's card surface with the medium radius.", "Action", Card.Kind.FILLED),
                createSectionTitle("Outlined card", "Card"), createCard("Outlined", "On the page color with a border.", "Action", Card.Kind.OUTLINED),
                createSectionTitle("Elevated card", "Card"), createCard("Elevated", "Raised from the page by a shadow.", "Action", Card.Kind.ELEVATED),
                createSectionTitle("Card grid", "CardGrid"), createCardGrid(),
                createSectionTitle("Photo grid", "CardGrid"), createPhotoGrid());
    }

    private static Region createCardGrid() {
        var second = new Label("The columns share the width of the row and are never narrower than the minimum.");
        second.setWrapText(true);
        var third = new Label("Next row on a phone");
        third.setWrapText(true);
        return new CardGrid(new Card(TextRole.TITLE_3.createLabel("Card 1"), new Label("Short content")),
                new Card(TextRole.TITLE_3.createLabel("Card 2"), second),
                new Card(TextRole.TITLE_3.createLabel("Card 3"), third));
    }

    private static Region createPhotoGrid() {
        var grid = new CardGrid(SamplePhotos.getThumbnails().stream().map(ImageRegion::new).toArray(Node[]::new));
        grid.setAspectRatio(1);
        grid.setMinColumnWidth(96);
        grid.getStyleClass().add(Styles.PHOTOS);
        return grid;
    }

    // TitledPane and Accordion as expandable sections
    private static Region createSections() {
        var open = new TitledPane("TitledPane, open", new VBox(createReadingRow("Its content under the title", "Value"),
                createReadingRow("A second row", "Value"), createReadingRow("A third row", "Value")));
        open.getStylesheets().add(ROWS_CONTENT);
        var closed = new TitledPane("TitledPane, closed", new Label("Shown after a tap on the title"));
        closed.setExpanded(false);
        var accordion = new Accordion(
                new TitledPane("Section 1", new Label("Content")),
                new TitledPane("Section 2", new Label("Content")),
                new TitledPane("Section 3", new Label("Content")));
        accordion.setExpandedPane(accordion.getPanes().get(0));
        return createColumn(
                createSectionTitle("Titled panes", "TitledPane"), open, closed,
                createSectionTitle("Accordion", "Accordion"), accordion);
    }

    private static Region createCard(String title, String text, String action, Card.Kind kind) {
        var body = new Label(text);
        body.setWrapText(true);
        return new Card(kind, TextRole.TITLE_3.createLabel(title), body, createFlow(new Button(action)));
    }

    // for a titled pane with list rows, which already have the side inset of the content
    private static final String ROWS_CONTENT = CardsPage.class.getResource("cards.css").toExternalForm();

    private CardsPage() {
    }

}
