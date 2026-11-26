package us.hebi.mobilefx.sampler.apps.services;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.browser.MobileBrowser;
import us.hebi.mobile.files.MobileFiles;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.Haptic;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Tag;
import us.hebi.mobilefx.controls.TopAppBar;

import java.io.IOException;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;

/**
 * The Platform Services pattern: a grouped settings-style screen showcasing native file and photo picking
 * ({@link MobileFiles}), native share sheets, the in-app browser ({@link MobileBrowser}), live local network status,
 * and an interactive {@link MobilePlatform#haptic(Haptic)} pad with graceful fallbacks on desktop.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
@Reachable(resources = "services.css")
public final class ServicesPage extends Page {

    public ServicesPage() {
        super("Platform Services");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);

        // Section 1: Files & Media
        pickPhotosRow = actionRow("Pick Photos", null, "None", tile(Icons.IMAGE, "pink"), this::pickPhotos);
        openDocumentRow = actionRow("Open Document", null, "None", tile(Icons.FOLDER, "blue"), this::openDocument);
        shareFileRow = actionRow("Share File", null, "Native sheet", tile(Icons.SHARE, "teal"), this::shareSampleFile);
        var filesGroup = new ListGroup("Files & Media", pickPhotosRow, openDocumentRow, shareFileRow);

        // Section 2: Browser & Network
        browserRow = actionRow("In-App Browser", "Safari View Controller / Custom Tabs", null, tile(GLOBE, "indigo"),
                this::openInAppBrowser);
        networkRow = new ListItem("Network");
        networkRow.setLeading(tile(Icons.WIFI, "green"));
        networkRow.setTrailing(networkTag);
        networkRow.setOnAction(event -> refreshNetwork(true));
        var browserGroup = new ListGroup("Browser & Network", browserRow, networkRow);

        // Section 3: Haptics 2x2 pad
        var pad = buildHapticPad();
        var hapticsGroup = new ListGroup("Haptics", pad);
        hapticsGroup.setFooter("Triggers native UIFeedbackGenerator on iOS and HapticFeedbackConstants on Android.");

        var content = new VBox(filesGroup, browserGroup, hapticsGroup);
        content.getStylesheets().add(STYLESHEET);
        content.getStyleClass().add("services-page");
        setContent(Page.groupedScrollPane(content));

        refreshNetwork(false);
    }

    ListItem getPickPhotosRow() {
        return pickPhotosRow;
    }

    ListItem getOpenDocumentRow() {
        return openDocumentRow;
    }

    ListItem getShareFileRow() {
        return shareFileRow;
    }

    ListItem getBrowserRow() {
        return browserRow;
    }

    ListItem getNetworkRow() {
        return networkRow;
    }

    Tag getNetworkTag() {
        return networkTag;
    }

    List<Button> getHapticButtons() {
        return hapticButtons;
    }

    Haptic getLastHaptic() {
        return lastHaptic;
    }

    private void pickPhotos() {
        if (!MobileFiles.isAvailable()) {
            notifyUser("Photo picker runs on iOS and Android");
            return;
        }
        Path dir = ensureCacheDir("picked-photos");
        if (dir == null) {
            return;
        }
        MobileFiles.pickFiles(dir, List.of("jpg", "jpeg", "png", "heic")).thenAccept(files -> Platform.runLater(() -> {
            if (files.isEmpty()) {
                notifyUser("No photos selected");
            } else {
                pickPhotosRow.setValue(files.size() + " selected");
                notifyUser("Selected " + files.size() + (files.size() == 1 ? " photo" : " photos"));
            }
        }));
    }

    private void openDocument() {
        if (!MobileFiles.isAvailable()) {
            notifyUser("Document picker runs on iOS and Android");
            return;
        }
        Path dir = ensureCacheDir("picked-docs");
        if (dir == null) {
            return;
        }
        MobileFiles.pickFiles(dir, List.of()).thenAccept(files -> Platform.runLater(() -> {
            if (files.isEmpty()) {
                notifyUser("No document opened");
            } else {
                String name = files.getFirst().getFileName().toString();
                openDocumentRow.setValue(name);
                notifyUser("Opened " + name);
            }
        }));
    }

    private void shareSampleFile() {
        if (!MobileFiles.isAvailable()) {
            notifyUser("Native share sheet runs on iOS and Android");
            return;
        }
        Path dir = ensureCacheDir("shared");
        if (dir == null) {
            return;
        }
        try {
            Path sample = Files.writeString(dir.resolve("tready-telemetry.csv"),
                    "time_s,linear_mps,angular_radps,battery_v\n0.0,0.68,-0.42,24.1\n");
            MobileFiles.shareFiles(List.of(sample), "Tready telemetry log");
            shareFileRow.setValue("Shared");
        } catch (IOException e) {
            notifyUser("Could not prepare share file");
        }
    }

    private void openInAppBrowser() {
        if (MobileBrowser.isAvailable()) {
            MobileBrowser.open(HEBI_URI);
            return;
        }
        if (getShell() != null) {
            new Snackbar("In-app browser runs on iOS and Android")
                    .action("Open URL", () -> MobilePlatform.openUrl(HEBI_URI.toString()))
                    .show(getShell());
        }
    }

    void refreshNetwork(boolean announce) {
        boolean online = probeNetworkOnline();
        networkTag.setKind(online ? Tag.Kind.OK : Tag.Kind.WARNING);
        networkTag.setText(online ? "Online" : "Offline");
        if (announce) {
            notifyUser(online ? "Network interface active" : "No active network interface");
        }
    }

    private GridPane buildHapticPad() {
        var grid = new GridPane();
        grid.getStyleClass().add("services-haptic-grid");
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(12, 14, 12, 14));
        for (int i = 0; i < 2; i++) {
            var col = new ColumnConstraints();
            col.setPercentWidth(50);
            grid.getColumnConstraints().add(col);
        }

        Button light = hapticButton("Light", Haptic.TAP);
        Button medium = hapticButton("Medium", Haptic.THRESHOLD);
        Button success = hapticButton("Success", Haptic.SUCCESS);
        Button error = hapticButton("Error", Haptic.ERROR);
        hapticButtons = List.of(light, medium, success, error);

        grid.add(light, 0, 0);
        grid.add(medium, 1, 0);
        grid.add(success, 0, 1);
        grid.add(error, 1, 1);
        return grid;
    }

    private Button hapticButton(String label, Haptic kind) {
        var button = new Button(label);
        button.setMaxWidth(Double.MAX_VALUE);
        button.getStyleClass().addAll(Styles.TONAL, "services-haptic-btn");
        button.setOnAction(event -> triggerHaptic(button, label, kind));
        return button;
    }

    private void triggerHaptic(Button active, String label, Haptic kind) {
        lastHaptic = kind;
        MobilePlatform.haptic(kind);
        for (Button button : hapticButtons) {
            button.getStyleClass().remove(Styles.ACCENT);
            if (!button.getStyleClass().contains(Styles.TONAL)) {
                button.getStyleClass().add(Styles.TONAL);
            }
        }
        active.getStyleClass().remove(Styles.TONAL);
        active.getStyleClass().add(Styles.ACCENT);
        notifyUser(MobilePlatform.isMobile() ? "Played " + label + " haptic" : label + " haptic (silent on desktop)");
    }

    private static ListItem actionRow(String title, String subtitle, String value, Node leading, Runnable action) {
        var row = subtitle != null ? new ListItem(title, subtitle) : new ListItem(title);
        row.setLeading(leading);
        if (value != null) {
            row.setValue(value);
        }
        row.setAccessory(ListItem.Accessory.DISCLOSURE);
        row.setOnAction(event -> action.run());
        return row;
    }

    private static Node tile(Icon icon, String tint) {
        var box = new StackPane(icon.create());
        box.getStyleClass().addAll("services-tile", "services-tile-" + tint);
        return box;
    }

    private Path ensureCacheDir(String name) {
        try {
            return Files.createDirectories(MobilePlatform.getCacheDirectory().resolve(name));
        } catch (IOException e) {
            notifyUser("Could not access app cache directory");
            return null;
        }
    }

    private void notifyUser(String message) {
        if (getShell() != null) {
            new Snackbar(message).show(getShell());
        }
    }

    private static boolean probeNetworkOnline() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isUp() && !ni.isLoopback() && !ni.isVirtual()) {
                    return true;
                }
            }
        } catch (SocketException ignored) {
            // Treat unreadable interfaces as offline
        }
        return false;
    }

    private static final URI HEBI_URI = URI.create("https://www.hebirobotics.com");
    private static final Icon GLOBE = Icon.ofPath("globe", "Browser",
            "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM3.5 12h17M12 3a13 13 0 0 1 0 18M12 3a13 13 0 0 0 0 18");
    private static final String STYLESHEET = ServicesPage.class.getResource("services.css").toExternalForm();

    private final ListItem pickPhotosRow;
    private final ListItem openDocumentRow;
    private final ListItem shareFileRow;
    private final ListItem browserRow;
    private final ListItem networkRow;
    private final Tag networkTag = new Tag(Tag.Kind.OK, "Online");
    private List<Button> hapticButtons = List.of();
    private Haptic lastHaptic;

}
