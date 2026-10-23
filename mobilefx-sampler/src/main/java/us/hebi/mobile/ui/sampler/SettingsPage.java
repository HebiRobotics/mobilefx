package us.hebi.mobile.ui.sampler;

import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import us.hebi.mobile.ui.controls.BottomSheet;
import us.hebi.mobile.ui.controls.ListGroup;
import us.hebi.mobile.ui.controls.ListItem;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.MobileTheme.AndroidMotion;
import us.hebi.mobile.ui.controls.MobileTheme.Animations;
import us.hebi.mobile.ui.controls.MobileTheme.Appearance;
import us.hebi.mobile.ui.controls.Page;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.controls.Switch;
import us.hebi.mobile.ui.controls.TextRole;
import us.hebi.mobile.ui.controls.TopAppBar;
import us.hebi.mobile.ui.host.MobileFxPlatform;
import us.hebi.mobile.ui.sampler.SamplerPages.SamplerPage;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The sampler's settings as a phone's settings screen: the look and the motion as values that open a sheet of
 * choices, the host's frame counter, and the checks that the tests and the device scripts open
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class SettingsPage extends Page {

    SettingsPage(List<SamplerPage> checks) {
        super("Settings");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var rows = new VBox(
                new ListGroup("Look",
                        choices("Platform", MobileTheme.platformProperty(), MobileTheme::setPlatform, List.of(MobileOs.IOS, MobileOs.ANDROID), "iOS", "Android"),
                        choices("Appearance", MobileTheme.appearanceProperty(), MobileTheme.appearanceProperty()::set,
                                List.of(Appearance.SYSTEM, Appearance.LIGHT, Appearance.DARK), "System", "Light", "Dark"),
                        choices("Accent", MobileTheme.accentProperty(), MobileTheme::setAccent, Arrays.asList(null, FIELD_ORANGE), "Stock", "Field Orange")),
                new ListGroup("Motion",
                        choices("Animations", MobileTheme.animationsProperty(), MobileTheme.animationsProperty()::set, List.of(Animations.SYSTEM,
                                Animations.FULL, Animations.REDUCED, Animations.CROSS_FADE, Animations.OFF), "System", "Full", "Reduced", "Cross-fade", "Off"),
                        choices("Android motion", MobileTheme.androidMotionProperty(), MobileTheme.androidMotionProperty()::set,
                                List.of(AndroidMotion.STANDARD, AndroidMotion.EXPRESSIVE, AndroidMotion.VIEWS), "Standard", "Expressive", "Views")),
                new ListGroup("Debug", frameCounter()),
                new ListGroup("Developer", checks(checks)));
        scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("grouped");
    }

    // The current value at the end, a tap opens a sheet with a check at it, as iOS's settings and Android's preference
    // dialogs pick one of a few. Nothing at the end for a value set elsewhere that has no choice, e.g. another accent
    private static <T> ListItem choices(String title, ObservableValue<T> property, Consumer<T> onChosen, List<T> values, String... texts) {
        var value = new Label();
        value.getStyleClass().add(TextRole.SECONDARY.getStyleClass());
        value.textProperty().bind(Bindings.createStringBinding(() -> {
            int index = values.indexOf(property.getValue());
            return index >= 0 ? texts[index] : "";
        }, property));
        var row = new ListItem();
        row.setTitle(title);
        row.getTrailing().add(value);
        row.setOnAction(event -> {
            var sheet = new BottomSheet(title);
            for (int i = 0; i < values.size(); i++) {
                T choice = values.get(i);
                sheet.choice(texts[i], Objects.equals(choice, property.getValue()), () -> {
                    onChosen.accept(choice);
                    sheet.hide();
                });
            }
            sheet.show(row);
        });
        return row;
    }

    private static ListItem frameCounter() {
        var on = new Switch();
        on.selectedProperty().bindBidirectional(MobileFxPlatform.frameCounterProperty());
        var row = new ListItem(false);
        row.setTitle("Frame counter");
        row.getTrailing().add(on);
        return row;
    }

    // the Checks group in a catalog of its own, pushed on the tab, whose rows push their pages
    private static ListItem checks(List<SamplerPage> pages) {
        var row = new ListItem();
        row.setTitle("Checks");
        row.setAccessory(ListItem.Accessory.DISCLOSURE);
        row.setOnAction(event -> {
            var shell = Shell.of(row);
            var catalog = new Catalog("Checks", pages);
            catalog.setOnOpen(sample -> shell.push(Sampler.detail(sample)));
            shell.push(catalog);
        });
        return row;
    }

    @Override
    public Node getContent() {
        return scroll;
    }

    private final ScrollPane scroll;

    // HEBI's brand colour
    static final Color FIELD_ORANGE = Color.web("#E96E38");

}
