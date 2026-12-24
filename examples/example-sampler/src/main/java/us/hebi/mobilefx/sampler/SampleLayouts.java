package us.hebi.mobilefx.sampler;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.FilterChip;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.Objects;

/**
 * The headers, columns, rows, and small controls that the pages of the sampler share (sampler-pages.css)
 *
 * @author Florian Enner
 * @since 24 Dec 2026
 */
@Reachable(resources = "sampler-pages.css")
final class SampleLayouts {

    // Combines sections and the headers between them into a single page
    static Region createPage(Node... sections) {
        var page = new VBox(sections);
        return page;
    }

    // a header of a joined page that stays at the top of the scroll pane until the next one pushes it up
    static ListSection createStickyHeader(String text) {
        var header = new ListSection(text);
        header.setSticky(true);
        return header;
    }

    static ListSection createStickyHeader(String text, String api) {
        var header = createGroupHeader(text, api);
        header.setSticky(true);
        return header;
    }

    /**
     * The header of a group of sections on a joined page. On Android it uses Title 2, like on the Showcase, while the
     * titles of the sections use Title Small.
     */
    static ListSection createGroupHeader(String text) {
        var header = new ListSection(text);
        header.getStyleClass().add("page-group");
        header.getStylesheets().add(STYLESHEET);
        return header;
    }

    /** The header of a group on a joined page, with the names of the shown classes in a monospace tag at the end */
    static ListSection createGroupHeader(String text, String api) {
        var header = new ListSection(text);
        header.setTrailing(createApiTag(api));
        return header;
    }

    /**
     * Adds the safe area as padding, so the frame stays between the system bars. Only used by the tests.
     */
    static void padPhoneFrame(BorderPane frame, ObservableValue<Insets> safeArea) {
        frame.paddingProperty().bind(Bindings.createObjectBinding(
                () -> Objects.requireNonNullElse(safeArea.getValue(), Insets.EMPTY), safeArea));
    }

    static Button createDisabledButton(String style, String text) {
        var button = new Button(text);
        if (style != null) {
            button.getStyleClass().add(style);
        }
        button.setDisable(true);
        return button;
    }

    // Closes the dialog together with the page that opened it. The dialog is shown on the root of the sampler, so it
    // would otherwise stay above the next page. The listeners are removed once the page or the dialog is gone.
    static void closeWithPage(Node onPage, SceneDialog dialog) {
        var watch = new InvalidationListener() {
            @Override
            public void invalidated(Observable observable) {
                boolean pageGone = onPage.getScene() == null;
                if (pageGone || dialog.getParent() == null) {
                    onPage.sceneProperty().removeListener(this);
                    dialog.parentProperty().removeListener(this);
                }
                if (pageGone) {
                    dialog.hide();
                }
            }
        };
        onPage.sceneProperty().addListener(watch);
        dialog.parentProperty().addListener(watch);
    }

    static Snackbar createUndoSnackbar(String message) {
        return new Snackbar(message).setAction("Undo", () -> {
        });
    }

    static TextField createNameField() {
        var name = new TextField();
        name.setPromptText("Name");
        return name;
    }

    // a row with the name of a reading and the value at the end
    static ListItem createReadingRow(String name, String value) {
        var row = new ListItem();
        row.setTitle(name);
        row.setValue(value);
        return row;
    }

    static Avatar createAvatar(String name) {
        return new Avatar(name, SamplePhotos.getAvatar(name));
    }

    static Shell createShell(Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        shell.addTab("Second", Icons.REFRESH, new RowsPage("Second"));
        return shell;
    }

    // the recordings of the robots, newest first
    static Page createLogsPage() {
        var page = new RowsPage("Logs", 0);
        for (String[] log : RECORDINGS) {
            var row = new ListItem(log[0], log[1]);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            page.content.getChildren().add(row);
        }
        return page;
    }

    static class RowsPage extends Page {

        RowsPage(String title) {
            this(title, 4);
        }

        RowsPage(String title, int count) {
            super(title);
            var rows = new VBox();
            for (int i = 1; i <= count; i++) {
                var row = new ListItem();
                String name = MODULES[(i - 1) % MODULES.length];
                row.setTitle(i > MODULES.length ? name + " " + ((i - 1) / MODULES.length + 1) : name);
                row.setSubtitle(i % 3 == 0 ? "Offline" : "Connected");
                rows.getChildren().add(row);
            }
            content = rows;
            setContent(Page.createScrollPane(rows));
        }

        final VBox content;

    }

    // list rows span the whole width of the page, because they already have a side inset
    static Region createColumn(Node... nodes) {
        var column = new VBox(8, nodes);
        column.setPadding(new Insets(16));
        for (Node node : nodes) {
            if (node instanceof ListItem) {
                VBox.setMargin(node, new Insets(0, -16, 0, -16));
            }
        }
        return column;
    }

    static Node createFlow(Node... nodes) {
        return new FlowPane(8, 8, nodes);
    }

    static Label createSectionTitle(String text) {
        var label = TextRole.TITLE_SMALL.createLabel(text);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        label.setPadding(new Insets(8, 0, 0, 0));
        return label;
    }

    /**
     * The plain title of a section, with the names of the shown classes (separated by " · ") in a muted monospace tag
     * on the right
     */
    static Node createSectionTitle(String title, String api) {
        var label = createSectionTitle(title);
        label.setMaxWidth(Double.MAX_VALUE);
        var tag = createApiTag(api);
        tag.setMinWidth(Region.USE_PREF_SIZE);
        var header = new HBox(8, label, tag);
        header.setAlignment(Pos.BASELINE_LEFT);
        HBox.setHgrow(label, Priority.ALWAYS);
        return header;
    }

    // uses Menlo on Apple systems, because the monospace font of JavaFX is the thin Courier there
    private static Label createApiTag(String api) {
        var tag = TextRole.FOOTNOTE.createLabel(api);
        tag.getStyleClass().addAll(Styles.TEXT_MUTED, "api-tag");
        if (Font.font("Menlo").getFamily().equals("Menlo")) {
            tag.getStyleClass().add("menlo");
        }
        tag.getStylesheets().add(STYLESHEET);
        return tag;
    }

    static FilterChip createFilterChip(String text, boolean selected) {
        var chip = new FilterChip(text);
        chip.setSelected(selected);
        return chip;
    }

    static final String STYLESHEET = SampleLayouts.class.getResource("sampler-pages.css").toExternalForm();

    // the logs: the robot and the task, when, and how long
    static final String[][] RECORDINGS = {{"Arm, pick and place", "Today 14:02, 3 min"}, {"Mobile base, hallway", "Today 11:40, 12 min"},
            {"Arm, calibration", "Yesterday 16:15, 1 min"}, {"Gripper, grip force", "Yesterday 09:30, 5 min"},
            {"Arm, pick and place", "Tuesday 15:20, 4 min"}, {"Mobile base, docking", "Tuesday 10:05, 2 min"},
            {"Arm, step response", "Monday 17:45, 1 min"}, {"Gripper, slip test", "Monday 13:10, 6 min"},
            {"Mobile base, hallway", "Monday 09:00, 15 min"}, {"Arm, calibration", "Nov 6, 1 min"},
            {"Arm, pick and place", "Nov 5, 8 min"}, {"Gripper, grip force", "Nov 5, 4 min"},
            {"Mobile base, docking", "Nov 4, 3 min"}, {"Arm, trajectory", "Nov 3, 2 min"},
            {"Mobile base, hallway", "Nov 3, 11 min"}, {"Gripper, slip test", "Oct 31, 5 min"},
            {"Arm, calibration", "Oct 30, 1 min"}, {"Arm, step response", "Oct 29, 1 min"}};

    // the housing of a module with the output, and a log with lines of text, in the 24x24 box and stroke of the
    // built-in icons
    static final Icon MODULE = Icon.ofPath("module", "Modules",
            "M5.5 7h13a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M9 7V4h6v3M12 15a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    static final Icon LOGS = Icon.ofPath("logs", "Logs",
            "M5.5 3h8l5 5v13h-13zM13.5 3v5h5M9 11.5h6M9 15h6M9 18.5h3");

    // the rows on the pages of the shells
    private static final String[] MODULES = {"Arm", "Gripper", "Mobile base", "Camera", "Shoulder", "Elbow", "Wrist", "I/O board"};

    private SampleLayouts() {
    }

}
