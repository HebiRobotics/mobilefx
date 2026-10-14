package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import us.hebi.graalvm.mobile.controls.MobileRoot;
import us.hebi.graalvm.mobile.controls.MobileTheme;
import us.hebi.graalvm.mobile.controls.SceneDialog;
import us.hebi.graalvm.mobile.controls.SearchField;
import us.hebi.graalvm.mobile.controls.Shell;
import us.hebi.graalvm.mobile.controls.sampler.SamplerPages.SamplerPage;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The controls on a phone-wide column, with the pages in their groups on the left below a search for their
 * names, and the settings ({@link SettingsMenu}) in the bar
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Sampler extends Application {

    @Override
    public void start(Stage stage) {
        MobileTheme.install();

        // the pages below their groups' names, which are rows that take no press
        var pages = new ListView<Object>();
        pages.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Object item, boolean empty) {
                super.updateItem(item, empty);
                boolean group = item instanceof String;
                title.setText(group ? item.toString() : null);
                setGraphic(group ? title : null);
                setText(empty || group ? null : item.toString());
                setDisable(group);
            }

            private final Label title = new Label();

            {
                title.getStyleClass().addAll("text-caption", "text-muted");
            }
        });
        var search = new SearchField();
        search.textProperty().addListener((obs, old, text) -> filter(pages, text));
        filter(pages, "");
        VBox.setMargin(search, new Insets(0, 8, 8, 8));
        var side = new VBox(search, pages);
        VBox.setVgrow(pages, Priority.ALWAYS);
        side.setPrefWidth(200);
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
            // the page that shows stays as it is while the search takes it from the list and brings it back
            if (selected instanceof SamplerPage sample && sample != shown) {
                shown = sample;
                phone.setMaxWidth(sample.getWidth() + 16);
                frame.setContent(sample.create());
            }
        });
        pages.getSelectionModel().select(all.getFirst());

        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bar = new HBox(8, new Label("mobile-controls"), spacer, SettingsMenu.create());
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));

        var root = new BorderPane(phone, bar, null, null, side);
        BorderPane.setAlignment(phone, Pos.TOP_CENTER);
        stage.setTitle("mobile-controls sampler");
        // room for the wide shell beside the list
        var scene = new Scene(root, 1100, 900);
        SamplerFonts.install(scene);
        stage.setScene(scene);
        stage.show();
    }

    // The pages whose name has the text, each group's below its name, and the page that shows selected while it is listed
    private void filter(ListView<Object> pages, String text) {
        var items = new ArrayList<>();
        String group = null;
        for (SamplerPage page : all) {
            if (!page.getName().toLowerCase(Locale.ROOT).contains(text.strip().toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (!page.getGroup().equals(group)) {
                group = page.getGroup();
                items.add(group);
            }
            items.add(page);
        }
        pages.getItems().setAll(items);
        pages.getSelectionModel().select(shown);
    }

    // Android's back on the phone: an open popup closes, then a menu in the scene, then the page's shell goes back,
    // otherwise a SceneDialog closes
    static boolean back(Parent page) {
        if (page.getScene() != null && MobileTheme.hidePopup(page.getScene().getWindow())) {
            return true;
        }
        // on the root that also holds the bar's menus over a page with a shell of its own
        if (MobileRoot.of(page) instanceof MobileRoot root && root.back()) {
            return true;
        }
        if (page.lookup(".shell") instanceof Shell shell) {
            return shell.back();
        }
        if (page.lookup(".scene-dialog") instanceof SceneDialog dialog) {
            dialog.cancel();
            return true;
        }
        return false;
    }

    private final List<SamplerPage> all = SamplerPages.all();
    private SamplerPage shown;

}
