package us.hebi.mobilefx.example.hello;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFxLauncher;

/**
 * The smallest MobileFX app. It shows a page with a counter in a shell, and a menu in the app bar resets the counter.
 * The theme matches the phone that the app runs on.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class HelloFx implements MobileApplication {

    // the main class of the native image, which the host launches by name
    public static void main(String[] args) {
        MobileFxLauncher.launch(new HelloFx(), args);
    }

    @Override
    public void start(MobileRoot root) {
        var count = new Label("0");
        var add = new Button("Add one");
        add.setOnAction(event -> count.setText(String.valueOf(Integer.parseInt(count.getText()) + 1)));
        var reset = new MenuItem("Reset");
        reset.setOnAction(event -> count.setText("0"));

        var content = new VBox(16, count, add);
        content.setAlignment(Pos.CENTER);
        var page = new Page("Counter", content);
        page.getTopAppBar().getOverflowItems().add(reset);
        var shell = new Shell();
        shell.addTab("Home", Icons.HOME, page);
        root.setContent(shell);
    }

}
