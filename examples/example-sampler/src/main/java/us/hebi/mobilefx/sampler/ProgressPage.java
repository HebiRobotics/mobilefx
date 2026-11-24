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
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Skeleton;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Switch;

import static us.hebi.mobilefx.sampler.SamplerPages.ROSTER;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.flow;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.reading;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Progress bars and rings, skeletons and empty states
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ProgressPage {

    static Region create() {
        return joined(new ListSection("Progress"), progress(), new ListSection("Placeholders"), placeholders());
    }

    // progress as far as it got, and a bar and ring that show while the switch is on
    private static Region progress() {
        var bar = new ProgressBar(0.4);
        bar.setMaxWidth(Double.MAX_VALUE);
        var indeterminateBar = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        indeterminateBar.setMaxWidth(Double.MAX_VALUE);
        var indeterminateIndicator = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
        var running = briefly();
        for (Node node : new Node[]{indeterminateBar, indeterminateIndicator}) {
            Nodes.bindShown(node, running.selectedProperty());
        }
        var scanning = ListItem.control("Indeterminate", running);
        return column(
                section("Progress bars", "ProgressBar"), reading("Determinate", "40 %"), bar, scanning, indeterminateBar,
                section("Progress indicators", "ProgressIndicator"), flow(new ProgressIndicator(0.6), indeterminateIndicator));
    }

    // a switch that turns itself off after a few seconds, for an animation that must not run at rest
    private static Switch briefly() {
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

    // rows that load: the placeholders stand in for their text and icons while the switch is on
    private static Region placeholders() {
        var rows = new VBox();
        for (int i = 0; i < 3; i++) {
            var row = new ListItem();
            row.setTitle(ROSTER[i][0]);
            row.setSubtitle(ROSTER[i][1]);
            row.setLeading(Icons.CHECK.create());
            rows.getChildren().add(row);
        }
        var skeleton = new Skeleton(rows);
        var toggle = briefly();
        toggle.selectedProperty().bindBidirectional(skeleton.loadingProperty());
        var loading = ListItem.control("Loading", toggle);
        // UIKit's search state, and its loading state while the switch is on
        var search = EmptyState.search("Gripper");
        var spinner = EmptyState.loading();
        var state = new StackPane(search);
        var again = briefly();
        again.selectedProperty().addListener((obs, was, on) -> state.getChildren().setAll(on ? spinner : search));
        var searching = ListItem.control("Searching", again);
        var empty = new EmptyState(Icons.SCHEDULE, "No logs yet", "Nothing to show yet.");
        var retry = new Button("Try again");
        retry.getStyleClass().add(Styles.FLAT);
        retry.setOnAction(event -> Sampler.log("sampler: try again"));
        var offline = new EmptyState(Icons.REFRESH, "Can't reach the robot", "Nothing to show yet.");
        offline.setAction(retry);
        return column(section("Skeletons", "Skeleton"), loading, skeleton, section("Search without results", "EmptyState"), searching, state,
                section("Empty states", "EmptyState"), empty, section("With an action", "EmptyState"), offline);
    }

    private ProgressPage() {
    }

}
