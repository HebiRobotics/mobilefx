package us.hebi.mobilefx.example.hello;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.MobileFxLauncher;

/**
 * The smallest MobileFX app: a label and a button that counts its taps, in the theme of the phone it runs on.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class HelloFx implements MobileApplication {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        MobileFxLauncher.launch(new HelloFx(), args);
    }

    @Override
    public void start(MobileRoot root) {
        Label label = new Label("Hello from JavaFX on " + System.getProperty("os.name"));
        Button button = new Button("Taps: 0");
        button.setOnAction(event -> button.setText("Taps: " + ++taps));
        VBox content = new VBox(24, label, button);
        content.setAlignment(Pos.CENTER);
        content.paddingProperty().bind(MobileFx.safeAreaProperty());
        root.setContent(content);
    }

    private int taps;

}
