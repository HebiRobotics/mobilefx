package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFxLauncher;
import us.hebi.mobilefx.host.MobileFx;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Shows a list of pages, with one page for mobilefx-host and one for each service module. Each page has buttons for the
 * calls of the module, and a label that shows the result. The back action on Android and the back button on the page
 * return to the list.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class ServicesApp implements MobileApplication {

    // the main class of the native image, which the host launches by name
    public static void main(String[] args) {
        MobileFxLauncher.launch(new ServicesApp(), args);
    }

    @Override
    public void start(MobileRoot root) {
        list = new VBox(12, new Label("Services"));
        page = new VBox();
        back = new Button("Back");
        pages.put("Host", HostPage::new);
        pages.put("Platform", PlatformPage::new);
        pages.put("Network", NetworkPage::new);
        pages.put("Bluetooth", BluetoothPage::new);
        pages.put("Sensors", SensorsPage::new);
        pages.put("Location", LocationPage::new);
        pages.put("Audio", AudioPage::new);
        pages.put("Files", FilesPage::new);
        pages.put("Camera", CameraPage::new);
        pages.put("Pictures", PicturesPage::new);
        pages.put("Settings", SettingsPage::new);
        pages.put("Secure storage", SecureStoragePage::new);
        pages.put("Browser", BrowserPage::new);
        pages.put("Store", StorePage::new);
        pages.put("Notifications", NotificationsPage::new);
        pages.put("Push", PushPage::new);

        pages.forEach((name, create) -> {
            Button open = new Button(name);
            open.setOnAction(event -> show(new VBox(24, new Label(name), create.get(), back)));
            list.getChildren().add(open);
        });
        back.setOnAction(event -> show(list));
        // Prints URLs with the hebiservices: scheme, including the one that started the app. The scheme is declared in
        // the Android manifest and in the Partial-Info.plist.
        MobilePlatform.addUrlOpenListener(url -> System.out.println("services: url " + url), Runnable::run);
        HostPage.addListeners();
        NotificationsPage.addListeners();
        PushPage.addListeners();
        show(list);

        page.paddingProperty().bind(Bindings.createObjectBinding(() -> {
            Insets safeArea = MobileFx.safeAreaProperty().get();
            return new Insets(safeArea.getTop() + 24, safeArea.getRight() + 24, safeArea.getBottom() + 24, safeArea.getLeft() + 24);
        }, MobileFx.safeAreaProperty()));
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        root.setContent(scroll);

        // For tests that can't tap. SERVICES_PRESS=Power,Vibrate in the environment opens the Host page and presses
        // these buttons once.
        String press = System.getenv("SERVICES_PRESS");
        if (press != null) {
            HostPage host = new HostPage();
            show(new VBox(24, new Label("Host"), host, back));
            Platform.runLater(() -> host.press(List.of(press.split(","))));
        }
    }

    @Override
    public boolean back(MobileRoot root) {
        if (page.getChildren().contains(list)) {
            return false;
        }
        show(list);
        return true;
    }

    private void show(Node content) {
        page.getChildren().setAll(content);
    }

    private final Map<String, Supplier<Node>> pages = new LinkedHashMap<>();
    // created in start, because main creates the app before JavaFX runs
    private VBox list;
    private VBox page;
    private Button back;

}
