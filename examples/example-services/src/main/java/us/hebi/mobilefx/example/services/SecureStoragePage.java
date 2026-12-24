package us.hebi.mobilefx.example.services;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.securestorage.MobileSecureStorage;

import java.util.Arrays;

/**
 * Shows the calls of {@code MobileSecureStorage}. It stores a token, bytes, and an empty value, reads them back, lists
 * the keys, and removes or clears the values. To check that the values persist, press Put, kill the app, and press Get.
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
class SecureStoragePage extends VBox {

    SecureStoragePage() {
        super(24);
        Button put = new Button("Put");
        put.setOnAction(event -> {
            MobileSecureStorage.putString("token", "secret-123");
            MobileSecureStorage.putBytes("blob", new byte[]{1, 2, 3});
            MobileSecureStorage.putBytes("empty", new byte[0]);
            showResult("put token, blob, empty");
        });
        Button get = new Button("Get");
        get.setOnAction(event -> showResult("token " + MobileSecureStorage.getString("token")
                + ", blob " + Arrays.toString(MobileSecureStorage.getBytes("blob"))
                + ", empty " + Arrays.toString(MobileSecureStorage.getBytes("empty"))
                + ", gone " + MobileSecureStorage.getString("gone")));
        Button keys = new Button("Keys");
        keys.setOnAction(event -> showResult("keys " + MobileSecureStorage.getKeys()));
        Button remove = new Button("Remove token");
        remove.setOnAction(event -> {
            MobileSecureStorage.remove("token");
            showResult("removed token, now " + MobileSecureStorage.getString("token"));
        });
        Button clear = new Button("Clear");
        clear.setOnAction(event -> {
            MobileSecureStorage.clear();
            showResult("cleared, keys " + MobileSecureStorage.getKeys());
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
