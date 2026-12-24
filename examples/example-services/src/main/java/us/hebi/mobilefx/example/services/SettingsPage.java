package us.hebi.mobilefx.example.services;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.settings.MobileSettings;

/**
 * Shows the calls of {@code MobileSettings}. It stores one value of each type, reads them back, and also reads some of
 * them with the wrong type. It also lists the keys, and removes or clears the values. To check that the values persist,
 * press Put, kill the app, and press Get.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
class SettingsPage extends VBox {

    SettingsPage() {
        super(24);
        Button put = new Button("Put");
        put.setOnAction(event -> {
            MobileSettings.putString("name", "services");
            MobileSettings.putBoolean("dark", true);
            MobileSettings.putInt("count", 42);
            MobileSettings.putLong("big", 5_000_000_000L);
            MobileSettings.putDouble("scale", 1.5);
            showResult("put name, dark, count, big, scale");
        });
        Button get = new Button("Get");
        get.setOnAction(event -> showResult("name " + MobileSettings.getString("name", "<none>")
                + ", dark " + MobileSettings.getBoolean("dark", false)
                + ", count " + MobileSettings.getInt("count", -1)
                + ", big " + MobileSettings.getLong("big", -1)
                + ", scale " + MobileSettings.getDouble("scale", -1)
                + ", big as int " + MobileSettings.getInt("big", -1)
                + ", name as long " + MobileSettings.getLong("name", -1)));
        Button keys = new Button("Keys");
        keys.setOnAction(event -> showResult("keys " + MobileSettings.getKeys()
                + ", contains name " + MobileSettings.contains("name")
                + ", contains gone " + MobileSettings.contains("gone")));
        Button remove = new Button("Remove name");
        remove.setOnAction(event -> {
            MobileSettings.remove("name");
            showResult("removed name, contains name " + MobileSettings.contains("name"));
        });
        Button clear = new Button("Clear");
        clear.setOnAction(event -> {
            MobileSettings.clear();
            showResult("cleared, keys " + MobileSettings.getKeys());
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, put, get, keys, remove, clear), said);
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();

}
