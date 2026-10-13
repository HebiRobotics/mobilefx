package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileRoot;
import us.hebi.graalvm.mobile.controls.MobileTheme;
import us.hebi.graalvm.mobile.controls.MobileTheme.Appearance;
import us.hebi.graalvm.mobile.controls.SceneDialog;
import us.hebi.graalvm.mobile.controls.Shell;

import java.util.function.Consumer;

/**
 * The controls on a phone-wide column, with the pages on the left and a switch for the platform,
 * which swaps the stylesheet, and the appearance, which sets the scene's colour scheme
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Sampler extends Application {

    @Override
    public void start(Stage stage) {
        MobileTheme.install();

        var pages = new ListView<SamplerPages.SamplerPage>();
        pages.getItems().setAll(SamplerPages.all());
        pages.setPrefWidth(180);
        // the page's root as an app's, whose overlays stay inside the phone
        var frame = new MobileRoot();
        var page = new StackPane(frame);
        page.setAlignment(Pos.TOP_CENTER);
        var phone = new ScrollPane(page);
        phone.setFitToWidth(true);
        // a short page's root as tall as the window, like a phone's, so its menus have their room
        phone.setFitToHeight(true);
        phone.setMaxWidth(SamplerPages.PHONE_WIDTH + 16);
        pages.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            phone.setMaxWidth(selected.getWidth() + 16);
            frame.setContent(selected.create());
        });
        pages.getSelectionModel().select(0);

        var platform = choice(new String[]{"iOS", "Android"}, MobileTheme.getPlatform() == MobileOs.IOS ? 0 : 1,
                index -> MobileTheme.setPlatform(index == 0 ? MobileOs.IOS : MobileOs.ANDROID));
        var appearance = choice(new String[]{"System", "Light", "Dark"}, MobileTheme.appearanceProperty().get().ordinal(),
                index -> MobileTheme.appearanceProperty().set(Appearance.values()[index]));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bar = new HBox(8, new Label("mobile-controls"), spacer, platform, appearance);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));

        var root = new BorderPane(phone, bar, null, null, pages);
        BorderPane.setAlignment(phone, Pos.TOP_CENTER);
        stage.setTitle("mobile-controls sampler");
        // room for the wide shell beside the list
        var scene = new Scene(root, 1100, 900);
        SamplerFonts.install(scene);
        stage.setScene(scene);
        stage.show();
    }

    static HBox choice(String[] names, int selected, Consumer<Integer> onSelect) {
        var group = new ToggleGroup();
        var box = new HBox();
        for (int i = 0; i < names.length; i++) {
            int index = i;
            var button = new ToggleButton(names[i]);
            button.setToggleGroup(group);
            button.setSelected(i == selected);
            button.setOnAction(event -> {
                // a group of radio buttons, a second click keeps the selection
                button.setSelected(true);
                onSelect.accept(index);
            });
            box.getChildren().add(button);
        }
        return box;
    }

    // Android's back on the phone: the page's shell goes back, otherwise an open popup closes, then a SceneDialog
    static boolean back(Parent page) {
        if (page.lookup(".shell") instanceof Shell shell) {
            return shell.back();
        }
        if (page.getScene() != null && MobileTheme.hidePopup(page.getScene().getWindow())) {
            return true;
        }
        // a menu in the scene, on the root of a page without a shell
        if (MobileRoot.of(page) instanceof MobileRoot root && root.back()) {
            return true;
        }
        if (page.lookup(".scene-dialog") instanceof SceneDialog dialog) {
            dialog.cancel();
            return true;
        }
        return false;
    }

}
