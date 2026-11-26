package us.hebi.mobilefx.sampler.apps.states;

import javafx.animation.PauseTransition;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.Haptic;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Skeleton;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Tag;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplePhotos;

import java.util.List;

/**
 * The Loading, Error &amp; Offline States pattern: an interactive state switcher ({@link SegmentedControl}) over a
 * fleet status list demonstrating {@link PullToRefresh}, {@link Skeleton} shimmer placeholders, an amber offline
 * banner with cached rows, and {@link EmptyState} error recovery.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
@Reachable(resources = "states.css")
public final class LoadingStatesPage extends Page {

    public enum State {LOADED, LOADING, OFFLINE, ERROR}

    record RobotStatus(String name, String detail, String tagText, Tag.Kind tagKind) {
    }

    public LoadingStatesPage() {
        super("Loading & Offline");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);

        switcher.setMaxWidth(Double.MAX_VALUE);
        switcher.setSelectedIndex(State.LOADED.ordinal());
        switcher.selectedIndexProperty().addListener((obs, old, idx) -> applyState(stateOf(idx.intValue())));
        VBox.setMargin(switcher, new Insets(8, 16, 8, 16));

        // Amber offline status banner with Retry button
        var cloudOff = CLOUD_OFF.create();
        cloudOff.getStyleClass().add("states-offline-icon");
        var bannerText = TextRole.SUBHEADLINE.label("Offline · Waiting for network");
        bannerText.getStyleClass().add("states-offline-text");
        bannerText.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bannerText, Priority.ALWAYS);
        var bannerRetry = new Button("Retry");
        bannerRetry.getStyleClass().addAll(Styles.FLAT, "states-offline-retry");
        bannerRetry.setOnAction(event -> retry());
        offlineBanner.getChildren().addAll(cloudOff, bannerText, bannerRetry);
        offlineBanner.setAlignment(Pos.CENTER_LEFT);
        offlineBanner.getStyleClass().add("states-offline-banner");
        VBox.setMargin(offlineBanner, new Insets(4, 16, 8, 16));

        // Fleet status rows inside Skeleton
        populateFleetRows();
        fleetGroup.setFooter("Synced just now · Pull down to refresh");

        // Error empty state with Retry recovery
        var errorRetry = new Button("Retry");
        errorRetry.getStyleClass().add(Styles.ACCENT);
        errorRetry.setOnAction(event -> retry());
        errorState.setAction(errorRetry);
        VBox.setMargin(errorState, new Insets(24, 16, 24, 16));

        // Footnote hint card
        var hint = TextRole.FOOTNOTE.label("Toggle states above to inspect Skeleton, EmptyState, and offline recovery.");
        hint.getStyleClass().addAll(Styles.TEXT_MUTED, "states-hint-text");
        hint.setWrapText(true);
        hintCard.getChildren().add(hint);
        hintCard.setAlignment(Pos.CENTER);
        hintCard.getStyleClass().add("states-hint");
        VBox.setMargin(hintCard, new Insets(12, 16, 20, 16));

        content.getStylesheets().add(STYLESHEET);
        content.getStyleClass().add("states-page");
        content.getChildren().addAll(switcher, offlineBanner, skeleton, errorState, hintCard);

        applyState(State.LOADED);

        pullToRefresh = new PullToRefresh(Page.groupedScrollPane(content), this::refresh);
        setContent(pullToRefresh);

        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                retryTimer.stop();
            }
        });
    }

    /**
     * Current displayed resilience state
     */
    public State getState() {
        return stateOf(switcher.getSelectedIndex());
    }

    /**
     * Switches the page to the given state
     */
    public void setState(State state) {
        switcher.setSelectedIndex(state.ordinal());
    }

    SegmentedControl getSwitcher() {
        return switcher;
    }

    Skeleton getSkeleton() {
        return skeleton;
    }

    EmptyState getErrorState() {
        return errorState;
    }

    HBox getOfflineBanner() {
        return offlineBanner;
    }

    ListGroup getFleetGroup() {
        return fleetGroup;
    }

    int getRefreshCount() {
        return refreshCount;
    }

    /**
     * Triggers retry recovery: transitions through Loading and back to Loaded
     */
    void retry() {
        MobilePlatform.haptic(Haptic.TAP);
        retryTimer.stop();
        if (MobileTheme.getAnimations() == Animations.OFF) {
            completeRecovery();
            return;
        }
        setState(State.LOADING);
        retryTimer.setOnFinished(event -> completeRecovery());
        retryTimer.playFromStart();
    }

    boolean refresh() {
        refreshCount++;
        fleetGroup.setFooter("Synced · " + refreshCount + (refreshCount == 1 ? " refresh" : " refreshes"));
        if (getState() != State.LOADED) {
            setState(State.LOADED);
        }
        return true;
    }

    private void completeRecovery() {
        refreshCount++;
        fleetGroup.setFooter("Reconnected · Synced just now");
        setState(State.LOADED);
        MobilePlatform.haptic(Haptic.SUCCESS);
        if (getShell() != null) {
            new Snackbar("Fleet status refreshed").show(getShell());
        }
    }

    private void applyState(State state) {
        if (state != State.LOADING) {
            retryTimer.stop();
        }
        boolean showOffline = state == State.OFFLINE;
        boolean showError = state == State.ERROR;
        boolean showList = !showError;

        setShown(offlineBanner, showOffline);
        setShown(skeleton, showList);
        setShown(errorState, showError);

        skeleton.setLoading(state == State.LOADING);
        fleetGroup.pseudoClassStateChanged(CACHED_STATE, showOffline);
        if (showOffline) {
            fleetGroup.setFooter("Showing cached data from 4 min ago");
        } else if (state == State.LOADED && refreshCount == 0) {
            fleetGroup.setFooter("Synced just now · Pull down to refresh");
        }
    }

    private void populateFleetRows() {
        fleetGroup.getRows().clear();
        for (RobotStatus robot : FLEET) {
            var row = new ListItem(robot.name(), robot.detail());
            row.setLeading(new Avatar(robot.name(), SamplePhotos.avatar(robot.name())));
            row.setTrailing(new Tag(robot.tagKind(), robot.tagText()));
            fleetGroup.getRows().add(row);
        }
    }

    private static State stateOf(int index) {
        int clamped = Math.max(0, Math.min(State.values().length - 1, index));
        return State.values()[clamped];
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private static final List<RobotStatus> FLEET = List.of(
            new RobotStatus("Tready", "Bay 2 · 84 % battery · 24.1 V", "Online", Tag.Kind.OK),
            new RobotStatus("Rosie", "Lab A · 6-DoF arm idle", "Idle", Tag.Kind.MUTED),
            new RobotStatus("Daisy", "Test yard · Hexapod walking", "Online", Tag.Kind.OK),
            new RobotStatus("Maggie", "Dock 1 · 92 % charging", "Charging", Tag.Kind.WARNING),
            new RobotStatus("Treadward", "Bay 4 · Firmware 16.4", "Online", Tag.Kind.OK));

    private static final Icon CLOUD_OFF = Icon.ofPath("cloud-off", "Offline",
            "M4 4l16 16M9.5 6.2A6 6 0 0 1 18 11.5h.5a3.5 3.5 0 0 1 1.5 6.6M6.5 18H16M6.5 18a4 4 0 0 1-.8-7.9");
    private static final PseudoClass CACHED_STATE = PseudoClass.getPseudoClass("cached");
    private static final String STYLESHEET = LoadingStatesPage.class.getResource("states.css").toExternalForm();

    private final SegmentedControl switcher = new SegmentedControl("Loaded", "Loading", "Offline", "Error");
    private final HBox offlineBanner = new HBox(10);
    private final ListGroup fleetGroup = new ListGroup("Fleet Status");
    private final Skeleton skeleton = new Skeleton(fleetGroup);
    private final EmptyState errorState = new EmptyState(Icons.ERROR, "Couldn't load fleet status",
            "The server didn't respond. Check your connection and try again.");
    private final HBox hintCard = new HBox();
    private final VBox content = new VBox();
    private final PullToRefresh pullToRefresh;
    private final PauseTransition retryTimer = new PauseTransition(Duration.millis(750));
    private int refreshCount;

}
