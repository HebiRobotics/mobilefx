package us.hebi.mobile.ui.sampler;

import javafx.beans.value.ObservableValue;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.paint.Color;
import us.hebi.mobile.ui.controls.Icons;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.MobileTheme.AndroidMotion;
import us.hebi.mobile.ui.controls.MobileTheme.Animations;
import us.hebi.mobile.ui.controls.MobileTheme.Appearance;
import us.hebi.mobile.ui.controls.SceneMenu;

import java.util.function.Consumer;

/**
 * The sampler's settings, the same on the desktop and on a phone: a button for its bar whose menu has the
 * platform, which swaps the stylesheet, the appearance, which sets the scene's colour scheme, the
 * animations, Android's motion scheme and the accent, each with a check at the current choice
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
final class SettingsMenu {

    static MenuButton create() {
        var button = new MenuButton(null, Icons.SETTINGS.create());
        button.getStyleClass().add("button-icon");
        button.setId(ID);
        button.setAccessibleText("Settings");
        var platform = new ToggleGroup();
        var appearance = new ToggleGroup();
        var animations = new ToggleGroup();
        var androidMotion = new ToggleGroup();
        var accent = new ToggleGroup();
        Consumer<MobileOs> setPlatform = value -> {
            // closed first, the switch restyles the scene with the open menu in it
            button.hide();
            MobileTheme.setPlatform(value);
        };
        button.getItems().addAll(
                SceneMenu.title("Platform"),
                choice(button, "iOS", platform, MobileTheme.platformProperty(), MobileOs.IOS, setPlatform),
                choice(button, "Android", platform, MobileTheme.platformProperty(), MobileOs.ANDROID, setPlatform),
                new SeparatorMenuItem(),
                SceneMenu.title("Appearance"),
                choice(button, "System", appearance, MobileTheme.appearanceProperty(), Appearance.SYSTEM, MobileTheme.appearanceProperty()::set),
                choice(button, "Light", appearance, MobileTheme.appearanceProperty(), Appearance.LIGHT, MobileTheme.appearanceProperty()::set),
                choice(button, "Dark", appearance, MobileTheme.appearanceProperty(), Appearance.DARK, MobileTheme.appearanceProperty()::set),
                new SeparatorMenuItem(),
                SceneMenu.title("Animations"),
                choice(button, "System", animations, MobileTheme.animationsProperty(), Animations.SYSTEM, MobileTheme.animationsProperty()::set),
                choice(button, "Full", animations, MobileTheme.animationsProperty(), Animations.FULL, MobileTheme.animationsProperty()::set),
                choice(button, "Reduced", animations, MobileTheme.animationsProperty(), Animations.REDUCED, MobileTheme.animationsProperty()::set),
                choice(button, "Cross-fade", animations, MobileTheme.animationsProperty(), Animations.CROSS_FADE, MobileTheme.animationsProperty()::set),
                choice(button, "Off", animations, MobileTheme.animationsProperty(), Animations.OFF, MobileTheme.animationsProperty()::set),
                new SeparatorMenuItem(),
                SceneMenu.title("Android motion"),
                choice(button, "Standard", androidMotion, MobileTheme.androidMotionProperty(), AndroidMotion.STANDARD, MobileTheme.androidMotionProperty()::set),
                choice(button, "Expressive", androidMotion, MobileTheme.androidMotionProperty(), AndroidMotion.EXPRESSIVE, MobileTheme.androidMotionProperty()::set),
                choice(button, "Views", androidMotion, MobileTheme.androidMotionProperty(), AndroidMotion.VIEWS, MobileTheme.androidMotionProperty()::set),
                new SeparatorMenuItem(),
                SceneMenu.title("Accent"),
                choice(button, "Stock", accent, MobileTheme.accentProperty(), null, MobileTheme::setAccent),
                choice(button, "Field Orange", accent, MobileTheme.accentProperty(), FIELD_ORANGE, MobileTheme::setAccent));
        return button;
    }

    private static <T> RadioMenuItem choice(MenuButton button, String text, ToggleGroup group, ObservableValue<T> property,
                                            T value, Consumer<T> onChosen) {
        var item = new RadioMenuItem(text);
        item.setToggleGroup(group);
        item.setSelected(property.getValue() == value);
        // a change from elsewhere, e.g. the smoke hook's, shows when the menu opens
        button.showingProperty().addListener(observable -> {
            if (button.isShowing()) {
                item.setSelected(property.getValue() == value);
            }
        });
        item.setOnAction(event -> onChosen.accept(value));
        return item;
    }

    static final String ID = "settings";
    // HEBI's brand colour
    static final Color FIELD_ORANGE = Color.web("#E96E38");

}
