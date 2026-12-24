package us.hebi.mobilefx.sampler;

import javafx.animation.PauseTransition;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Skeleton;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Switch;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createGroupHeader;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createReadingRow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Progress bars and rings, skeletons, and empty states
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ProgressPage {

    static Region create() {
        return createPage(createGroupHeader("Progress"), createProgress(), createGroupHeader("Placeholders"), createPlaceholders());
    }

    // a bar and a ring with a fixed progress, and indeterminate ones that show while the switch is on
    private static Region createProgress() {
        var bar = new ProgressBar(0.4);
        bar.setMaxWidth(Double.MAX_VALUE);
        var indeterminateBar = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        indeterminateBar.setMaxWidth(Double.MAX_VALUE);
        var indeterminateIndicator = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
        var running = createAutoOffSwitch();
        for (Node node : new Node[]{indeterminateBar, indeterminateIndicator}) {
            Nodes.bindShown(node, running.selectedProperty());
        }
        var scanning = ListItem.control("Indeterminate", running);
        return createColumn(
                createSectionTitle("Progress bars", "ProgressBar"), createReadingRow("Determinate", "40 %"), bar, scanning, indeterminateBar,
                createSectionTitle("Progress indicators", "ProgressIndicator"), createFlow(new ProgressIndicator(0.6), indeterminateIndicator));
    }

    // a switch that turns itself off after a few seconds, so the animation does not keep running at rest
    private static Switch createAutoOffSwitch() {
        var toggle = new Switch();
        var off = new PauseTransition(Duration.seconds(5));
        off.setOnFinished(event -> toggle.setSelected(false));
        toggle.selectedProperty().addListener((obs, was, on) -> {
            if (on) {
                off.playFromStart();
            } else {
                off.stop();
            }
        });
        return toggle;
    }

    // rows that load. While the switch is on, placeholders replace the text and the icons.
    private static Region createPlaceholders() {
        var rows = new VBox();
        for (String title : new String[]{"First item", "Second item", "Third item"}) {
            var row = new ListItem(title, "Secondary text");
            row.setLeading(Icons.CHECK.create());
            rows.getChildren().add(row);
        }
        var skeleton = new Skeleton(rows);
        var toggle = createAutoOffSwitch();
        toggle.selectedProperty().bindBidirectional(skeleton.loadingProperty());
        var loading = ListItem.control("Loading", toggle);
        // the search state of UIKit, or the loading state while the switch is on
        var search = EmptyState.search("Query");
        var spinner = EmptyState.loading();
        var state = new StackPane(search);
        var again = createAutoOffSwitch();
        again.selectedProperty().addListener((obs, was, on) -> state.getChildren().setAll(on ? spinner : search));
        var searching = ListItem.control("Searching", again);
        var empty = new EmptyState(Icons.SCHEDULE, "No items yet", "Nothing to show yet.");
        var retry = new Button("Try again");
        retry.getStyleClass().add(Styles.FLAT);
        retry.setOnAction(event -> Sampler.log("sampler: try again"));
        var offline = new EmptyState(Icons.REFRESH, "Offline", "Connection lost.");
        offline.setAction(retry);
        return createColumn(createSectionTitle("Skeletons", "Skeleton"), loading, skeleton, createSectionTitle("Search without results", "EmptyState"), searching, state,
                createSectionTitle("Empty states", "EmptyState"), empty, createSectionTitle("With an action", "EmptyState"), offline);
    }

    private ProgressPage() {
    }

}
