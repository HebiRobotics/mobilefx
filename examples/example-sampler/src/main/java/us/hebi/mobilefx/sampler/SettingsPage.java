package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.AndroidMotion;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The sampler's settings as a phone's settings screen: the look and the motion as values that open a sheet of
 * choices, the host's frame counter, the test pages that the tests and the device scripts open, and the app's version
 * and what it is, with its attributions
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class SettingsPage extends Page {

    SettingsPage(List<SamplerPage> checks) {
        super("Settings");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var developer = new ListGroup("Developer", frameCounter(), checks(checks));
        Catalog.footer(developer, "Single-behavior pages that the automated tests open. Some look bare on purpose.");
        var rows = new VBox(
                new ListGroup("Appearance",
                        choices("Platform", MobileTheme.platformProperty(), MobileTheme::setPlatform, List.of(MobileOs.IOS, MobileOs.ANDROID), "iOS", "Android"),
                        choices("Light or dark", MobileTheme.appearanceProperty(), MobileTheme.appearanceProperty()::set,
                                List.of(Appearance.SYSTEM, Appearance.LIGHT, Appearance.DARK), "System", "Light", "Dark"),
                        choices("Accent", MobileTheme.accentProperty(), MobileTheme::setAccent, Arrays.asList(null, FIELD_ORANGE), "Default", "Orange")),
                new ListGroup("Motion",
                        choices("Animations", MobileTheme.animationsProperty(), MobileTheme.animationsProperty()::set, List.of(Animations.SYSTEM,
                                Animations.FULL, Animations.REDUCED, Animations.CROSS_FADE, Animations.OFF), "System", "Full", "Reduced", "Cross-fade", "Off"),
                        choices("Android motion", MobileTheme.androidMotionProperty(), MobileTheme.androidMotionProperty()::set,
                                List.of(AndroidMotion.STANDARD, AndroidMotion.EXPRESSIVE, AndroidMotion.VIEWS), "Standard", "Expressive", "Classic (Views)")),
                developer,
                new ListGroup("About", version(), about(), attributions()));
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
        row.setTrailing(value);
        row.setOnAction(event -> {
            var sheet = new BottomSheet(title);
            for (int i = 0; i < values.size(); i++) {
                T choice = values.get(i);
                sheet.choice(texts[i], Objects.equals(choice, property.getValue()), () -> onChosen.accept(choice));
            }
            sheet.show(row);
        });
        return row;
    }

    private static ListItem frameCounter() {
        var on = new Switch();
        on.selectedProperty().bindBidirectional(MobileFx.frameCounterProperty());
        var row = new ListItem(false);
        row.setTitle("Frame counter");
        row.setTrailing(on);
        return row;
    }

    // the test pages in a catalog of their own, pushed on the tab, whose rows push their pages
    private static ListItem checks(List<SamplerPage> pages) {
        var row = new ListItem();
        row.setTitle("Test pages");
        row.setAccessory(ListItem.Accessory.DISCLOSURE);
        row.setOnAction(event -> {
            var shell = Shell.of(row);
            var catalog = new Catalog("Test pages", pages);
            catalog.setOnOpen(sample -> shell.push(Sampler.detail(sample)));
            shell.push(catalog);
        });
        return row;
    }

    // the store build's version and build number, none on the desktop outside a jar
    private static ListItem version() {
        var value = new Label(MobilePlatform.getAppVersion()
                .map(version -> MobilePlatform.getAppBuild().map(build -> version + " (" + build + ")").orElse(version))
                .orElse("Development build"));
        value.getStyleClass().add(TextRole.SECONDARY.getStyleClass());
        var row = new ListItem(false);
        row.setTitle("Version");
        row.setTrailing(value);
        return row;
    }

    private static ListItem about() {
        var row = new ListItem();
        row.setTitle("What this app is");
        row.setAccessory(ListItem.Accessory.DISCLOSURE);
        row.setOnAction(event -> new BottomSheet("What this app is").message(Sampler.ABOUT).show(row));
        return row;
    }

    private static ListItem attributions() {
        var row = new ListItem();
        row.setTitle("Attributions");
        row.setAccessory(ListItem.Accessory.DISCLOSURE);
        row.setOnAction(event -> new BottomSheet("Attributions").message(Sampler.ATTRIBUTIONS).show(row));
        return row;
    }

    @Override
    public Node getContent() {
        return scroll;
    }

    private final ScrollPane scroll;

    // HEBI's brand color
    static final Color FIELD_ORANGE = Color.web("#E96E38");

}
