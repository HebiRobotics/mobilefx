package us.hebi.mobilefx.sampler.apps.alerts;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplePhotos;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Alerts Inbox pattern: the alerts of a robot fleet under a large title, with a search and the filters All and
 * Unread (alerts.css).
 * <ul>
 * <li>Pulling down adds the next one of two new alerts.
 * <li>The Done action removes an alert, and Undo brings it back.
 * <li>The leading swipe marks an alert as read or unread.
 * <li>A tap marks an alert as read and opens it on a separate page.
 * </ul>
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "alerts.css")
public final class AlertsPage extends Page {

    enum Filter {ALL, UNREAD}

    /**
     * An alert of a robot. The time is a label within the last week, such as "Monday". The detail is the short text in
     * the list, and unread is the initial state.
     */
    record Alert(String robot, String time, String subject, String detail, String text, boolean unread) {
    }

    public AlertsPage() {
        super("Alerts Inbox");
        content.getStylesheets().add(STYLESHEET);
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        getTopAppBar().setSearch(search);
        search.setPromptText("Search alerts");
        search.textProperty().addListener((obs, old, text) -> filter());
        filters.setMaxWidth(Double.MAX_VALUE);
        filters.setSelectedIndex(Filter.ALL.ordinal());
        filters.selectedIndexProperty().addListener((obs, old, index) -> filter());
        VBox.setMargin(filters, new Insets(8, 16, 8, 16));
        for (Alert alert : ALERTS) {
            rows.add(new AlertRow(alert, this::open, this::markAsDone, this::removeIfNoLongerShown));
        }
        filter();
        setContent(new PullToRefresh(Page.createGroupedScrollPane(content), this::refresh));
    }

    SearchBar getSearch() {
        return search;
    }

    SegmentedControl getFilters() {
        return filters;
    }

    /**
     * The visible rows. The list is empty while the empty state shows.
     */
    List<AlertRow> getShown() {
        return group.getRows().stream().map(AlertRow.class::cast).toList();
    }

    EmptyState getEmptyState() {
        return content.getChildren().get(1) instanceof EmptyState empty ? empty : null;
    }

    boolean refresh() {
        if (incoming < INCOMING.size()) {
            rows.addFirst(new AlertRow(INCOMING.get(incoming++), this::open, this::markAsDone, this::removeIfNoLongerShown));
            filter();
        }
        return true;
    }

    private void open(AlertRow row) {
        row.setRead(true);
        filter();
        var alert = row.getAlert();
        var robot = new ListItem(alert.robot(), alert.time());
        robot.setLeading(new Avatar(alert.robot(), SamplePhotos.getAvatar(alert.robot())));
        var subject = TextRole.HEADLINE.createLabel(alert.subject());
        var text = TextRole.BODY.createLabel(alert.text());
        subject.setWrapText(true);
        text.setWrapText(true);
        var details = new VBox(8, subject, text);
        details.setPadding(new Insets(16));
        var page = new Page(alert.robot(), Page.createGroupedScrollPane(new VBox(new ListGroup(null, robot), details)));
        page.setTabBarVisible(false);
        getShell().push(page);
    }

    private void markAsDone(AlertRow row) {
        row.dismiss(() -> {
            int index = rows.indexOf(row);
            rows.remove(index);
            filter();
            new Snackbar("Marked as done").setAction("Undo", () -> row.insert(() -> {
                rows.add(index, row);
                filter();
            })).show(getShell());
        });
    }

    // removes a read row from the Unread filter, with the same animation as Done
    private void removeIfNoLongerShown(AlertRow row) {
        if (!row.matches(Filter.values()[filters.getSelectedIndex()], "")) {
            row.dismiss(this::filter);
        }
    }

    private void filter() {
        var filter = Filter.values()[filters.getSelectedIndex()];
        String query = search.getText() == null ? "" : search.getText().strip().toLowerCase(Locale.ROOT);
        group.getRows().setAll(rows.stream().filter(row -> row.matches(filter, query)).toList());
        Node list = group;
        if (group.getRows().isEmpty()) {
            String none = filter == Filter.UNREAD ? "No unread alerts." : "No alerts.";
            list = !query.isEmpty() ? EmptyState.search(search.getText().strip())
                    : new EmptyState(Icons.CHECK_CIRCLE, "All clear", none);
        }
        content.getChildren().set(1, list);
    }

    private static final List<Alert> ALERTS = List.of(
            new Alert("Tready", "9:41", "Track motor 2 is running hot", "Winding at 91 °C. Output is being reduced.",
                    "The winding of the left track motor reached 91 °C while climbing. Its T-Series actuator reduces "
                            + "its torque until it is below 80 °C again. Let it cool or lower the payload.", true),
            new Alert("Rosie", "8:12", "Firmware update available", "6 modules can update. Takes about 4 minutes.",
                    "Six R-Series actuators of the arm can update to the current firmware. The update takes about 4 "
                            + "minutes, keep the arm powered and resting until it is done.", true),
            new Alert("Daisy", "Yesterday", "Leg 3 knee is not responding", "Offline since 7:55. Check the cable at the hip.",
                    "The knee module of leg 3 has not answered since 7:55 and the leg holds its last position. The other "
                            + "modules of the leg respond, so check the cable at the hip first.", true),
            new Alert("Maggie", "Yesterday", "Log upload finished", "Tank inspection, 38 minutes, 212 MB.",
                    "The log of the tank inspection is uploaded: 38 minutes of feedback from all modules, 212 MB.",
                    false),
            new Alert("Tready", "Monday", "Battery at 20 %", "About 25 minutes of driving left.",
                    "The battery is at 20 %, which leaves about 25 minutes of driving at the current load.", false),
            new Alert("Treadward", "Monday", "Firmware update finished", "All 12 T-Series actuators are up to date.",
                    "The update of all 12 T-Series actuators finished without errors. They restarted and respond again.",
                    true),
            new Alert("Inchworm", "Sunday", "Joint 4 stopped short", "Position error of 6° on the H-Series actuator.",
                    "Joint 4 stopped 6° short of its target and reported a position error. Its H-Series actuator may be "
                            + "at its torque limit, check for an obstacle along the path.", false),
            new Alert("Maggie", "Saturday", "Calibration due", "The gripper was last calibrated 90 days ago.",
                    "The gripper was last calibrated 90 days ago. Calibrate it before the next inspection to keep its "
                            + "grip force accurate.", false));

    private static final List<Alert> INCOMING = List.of(
            new Alert("Rosie", "Now", "Elbow at its torque limit", "The arm stopped while lifting.",
                    "The elbow reached its torque limit while lifting and the arm stopped in place. Lower the payload "
                            + "or move the target closer to the base.", true),
            new Alert("Daisy", "Now", "Leg 3 knee is back online", "All modules respond again.",
                    "The knee module of leg 3 answers again and the leg is ready to walk.", true));

    private static final String STYLESHEET = AlertsPage.class.getResource("alerts.css").toExternalForm();

    private final SearchBar search = new SearchBar();
    private final SegmentedControl filters = new SegmentedControl("All", "Unread");
    private final ListGroup group = new ListGroup();
    private final VBox content = new VBox(filters, group);
    private final List<AlertRow> rows = new ArrayList<>();
    private int incoming;

}
