package us.hebi.mobilefx.sampler;

import javafx.beans.InvalidationListener;
import javafx.beans.WeakInvalidationListener;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Menus;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Styles;

import java.util.ArrayList;

/**
 * The palette button in the bars of the catalog, the pages and the demos: its menu shows the app in either platform's
 * look, in light, dark or the system's mode and at one of four text sizes of the platform's settings or the system's,
 * the current ones checked, also once Settings changed them
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public final class LookMenu {

    public static MenuButton create() {
        var ios = new RadioMenuItem("iOS", IPHONE.create());
        var android = new RadioMenuItem("Android", BUGDROID.create());
        var light = new RadioMenuItem("Light", SUN.create());
        var dark = new RadioMenuItem("Dark", MOON.create());
        var system = new RadioMenuItem("System", AUTO.create());
        new ToggleGroup().getToggles().addAll(ios, android);
        new ToggleGroup().getToggles().addAll(light, dark, system);
        var sizes = new ArrayList<RadioMenuItem>();
        var sizeGroup = new ToggleGroup();
        for (var size : TextSize.values()) {
            var item = new RadioMenuItem();
            item.setToggleGroup(sizeGroup);
            item.setOnAction(event -> TextSize.selectedProperty().set(size));
            sizes.add(item);
        }
        InvalidationListener shown = obs -> {
            ios.setSelected(MobileTheme.getPlatform() == MobileOs.IOS);
            android.setSelected(MobileTheme.getPlatform() == MobileOs.ANDROID);
            light.setSelected(MobileTheme.getAppearance() == Appearance.LIGHT);
            dark.setSelected(MobileTheme.getAppearance() == Appearance.DARK);
            system.setSelected(MobileTheme.getAppearance() == Appearance.SYSTEM);
            for (var size : TextSize.values()) {
                var item = sizes.get(size.ordinal());
                item.setText(size.label(MobileTheme.getPlatform()));
                item.setSelected(TextSize.selectedProperty().get() == size);
            }
        };
        shown.invalidated(null);
        // the theme keeps no page's menu alive, the menu keeps its listener
        MobileTheme.platformProperty().addListener(new WeakInvalidationListener(shown));
        MobileTheme.appearanceProperty().addListener(new WeakInvalidationListener(shown));
        TextSize.selectedProperty().addListener(new WeakInvalidationListener(shown));
        ios.setOnAction(event -> MobileTheme.setPlatform(MobileOs.IOS));
        android.setOnAction(event -> MobileTheme.setPlatform(MobileOs.ANDROID));
        light.setOnAction(event -> MobileTheme.setAppearance(Appearance.LIGHT));
        dark.setOnAction(event -> MobileTheme.setAppearance(Appearance.DARK));
        system.setOnAction(event -> MobileTheme.setAppearance(Appearance.SYSTEM));
        var menu = new MenuButton(null, Icons.PALETTE.create(), Menus.title("Platform"), ios, android,
                Menus.title("Appearance"), light, dark, system, Menus.title("Text size"));
        menu.getItems().addAll(sizes);
        menu.getStyleClass().addAll(Styles.BUTTON_ICON, STYLE_CLASS);
        menu.setAccessibleText("Platform, appearance and text size");
        menu.getProperties().put(LookMenu.class, shown);
        return menu;
    }

    static final String STYLE_CLASS = "look-menu";

    // an iPhone's silhouette, its island bold enough for 18 px, no home bar
    static final Icon IPHONE = Icon.ofPath("iphone", "iOS",
            "M10 2.5h4a3.5 3.5 0 0 1 3.5 3.5v12a3.5 3.5 0 0 1 -3.5 3.5h-4a3.5 3.5 0 0 1 -3.5 -3.5v-12a3.5 3.5 0 0 1 3.5 -3.5z"
                    + "M10.5 6.25h3a0.5 0.5 0 0 1 0 1h-3a0.5 0.5 0 0 1 0 -1z");
    // the Android robot's head, our own drawing: a half dome, two antennae and two eyes
    private static final Icon BUGDROID = Icon.ofPath("bugdroid", "Android",
            "M2.5 18a9.5 9.5 0 0 1 19 0zM7.25 9.8L5.5 6.5M16.75 9.8L18.5 6.5"
                    + "M7.75 14a0.75 0.75 0 1 0 1.5 0a0.75 0.75 0 1 0 -1.5 0zM14.75 14a0.75 0.75 0 1 0 1.5 0a0.75 0.75 0 1 0 -1.5 0z");
    // Material's light_mode and dark_mode, outlined
    private static final Icon SUN = Icon.ofPath("light_mode", "Light",
            "M12 16a4 4 0 1 1 0-8 4 4 0 0 1 0 8zM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2"
                    + "M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4");
    private static final Icon MOON = Icon.ofPath("dark_mode", "Dark", "M20 14A8.5 8.5 0 1 1 10 4a7.5 7.5 0 0 0 10 10z");
    // a circle half filled by three lines, the system's own mode
    private static final Icon AUTO = Icon.ofPath("system_mode", "System",
            "M12 3.5a8.5 8.5 0 1 1 0 17 8.5 8.5 0 0 1 0-17zM12 3.5v17M9.4 4v16M6.8 5.4v13.2");

    private LookMenu() {
    }

}
