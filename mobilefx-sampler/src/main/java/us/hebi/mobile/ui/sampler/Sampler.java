package us.hebi.mobile.ui.sampler;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.ui.controls.MobileFXML;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.Motion;
import us.hebi.mobile.ui.controls.PullToRefresh;
import us.hebi.mobile.ui.controls.SceneMenu;
import us.hebi.mobile.ui.controls.Scrolling;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.host.MobileApplication;
import us.hebi.mobile.ui.host.MobileFxLauncher;
import us.hebi.mobile.ui.host.MobileFxPlatform;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;

/**
 * The sampler: one page at a time below the {@link PagePicker} and the {@link SettingsMenu}, in a phone-sized window on the desktop.
 * On a phone with the system's dark mode, reduced motion and touches from the platform library, which the settings menu adds its
 * frame counter to. At the start it logs the locale and time zone it started with, then every change of the scene's colour scheme
 * and reduced motion. On a phone a stylesheet pushed into the theme directory of its files replaces the theme's ({@link CssReload}).
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Sampler implements MobileApplication {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        MobileFxLauncher.launch(new Sampler(), args);
    }

    @Override
    public void start(MobileRoot root) {
        // MobileFxPlatform and MobilePlatform's natives are a phone's
        boolean phone = MobileOs.current() != MobileOs.DESKTOP;
        if (phone) {
            // replaces the launcher's, logged for the device scripts, which cannot feel it
            MobileTheme.setSystemHaptics(kind -> {
                System.out.println("sampler: haptic " + kind);
                MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name()));
            });
        }
        if (FxmlPage.ON) {
            MobileFXML.enableReflection();
        }

        var page = new StackPane();
        page.setAlignment(Pos.TOP_CENTER);
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        // Picker and settings as an app's own bar in its root: an overlay of the page covers them. The root is the scene's and
        // the frame keeps out of the system's bars, so a scrim dims the whole screen.
        var frame = new BorderPane();
        ObservableValue<Insets> safeArea = phone ? MobileFxPlatform.safeAreaProperty() : new SimpleObjectProperty<>(Insets.EMPTY);
        frame.paddingProperty().bind(safeArea);
        root.setContent(frame);

        var pages = PagePicker.create();
        pages.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            // not a group's title, which the keys can reach
            if (selected instanceof SamplerPages.SamplerPage sample) {
                show(sample.create(), page, scroll, frame, safeArea);
                root.setContent(SamplerPages.screen(frame, sample));
            }
        });
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var settings = SettingsMenu.create();
        if (phone) {
            // the host's, which only a phone has
            var frameCounter = new CheckMenuItem("Frame counter");
            frameCounter.selectedProperty().bindBidirectional(MobileFxPlatform.frameCounterProperty());
            settings.getItems().addAll(new SeparatorMenuItem(), SceneMenu.title("Debug"), frameCounter);
        }
        var bar = new HBox(8, pages, spacer, settings);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setStyle("-fx-padding: 8 12 8 12");
        // the page after the bar, so that one that pans up with the keyboard lies over it as a window's top leaves the screen
        frame.setTop(bar);
        frame.setCenter(scroll);

        var scene = root.getScene();
        if (phone) {
            // a page whose overlays show from the start has a root of its own
            MobileFxPlatform.keyboardProperty().addListener((obs, old, keyboard) -> {
                if (root.lookup(".shell") instanceof Shell shell && MobileRoot.of(shell) != root) {
                    MobileRoot.of(shell).setKeyboard(keyboard.height(), keyboard.duration(), keyboard.curve());
                }
            });
            CssReload.start(MobilePlatform.getSupportDirectory().resolve("theme"));
        } else {
            SamplerFonts.install(scene);
        }
        pages.getSelectionModel().select(PagePicker.page(pages, 0));

        scene.getPreferences().colorSchemeProperty().addListener(obs -> log(scene));
        scene.getPreferences().reducedMotionProperty().addListener(obs -> log(scene));
        log(scene);
        logLocale();
    }

    @Override
    public boolean back(MobileRoot root) {
        return systemBack(root);
    }

    // Android's back on the phone: an open popup closes, then a menu or a dialog in the scene, then the page's shell
    // goes back. The Overlays page's dialogs on roots of their own are samples on the page, not open.
    static boolean systemBack(Parent page) {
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
        return false;
    }

    // A page with a shell fills the area below the bar as an app's would, instead of the
    // phone-sized one in the scrolling page, whose tab bar would end below the screen
    private static void show(Region content, StackPane page, ScrollPane scroll, BorderPane frame, ObservableValue<Insets> safeArea) {
        logMenuItems(content);
        SamplerPages.padPhoneFrame(frame, content, safeArea);
        if (content.lookup(".shell") instanceof Shell shell) {
            shell.setPrefSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
            shell.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
            // no taller than the area also in landscape with more rows than fit, so its root's snackbar stays on the screen
            content.setMinHeight(0);
            page.getChildren().clear();
            frame.setCenter(content);
        } else {
            page.getChildren().setAll(content);
            frame.setCenter(refreshing(content, page, scroll));
        }
    }

    // the scroll, with a pull at its top above it for a page that refreshes
    private static Region refreshing(Region content, StackPane page, ScrollPane scroll) {
        if (!SamplerPages.refreshes(content)) {
            Scrolling.install(scroll).onPullDown(null);
            return scroll;
        }
        return new PullToRefresh(scroll, page, () -> {
            System.out.println("sampler: refreshed");
            return true;
        }).getArea();
    }

    // A row of a MenuButton changes nothing on its page, so the log says that it fired
    private static void logMenuItems(Region content) {
        for (String selector : new String[]{".menu-button", ".split-menu-button"}) {
            for (Node node : content.lookupAll(selector)) {
                if (node instanceof MenuButton menu) {
                    for (MenuItem item : menu.getItems()) {
                        item.addEventHandler(ActionEvent.ACTION, event -> System.out.println("sampler: menu item " + item.getText()));
                    }
                }
            }
        }
    }

    private static void log(Scene scene) {
        System.out.println("sampler: colour scheme " + scene.getPreferences().getColorScheme()
                + ", reduced motion " + scene.getPreferences().isReducedMotion()
                + ", motion on " + Motion.isOn(scene.getRoot()));
    }

    // What the host passed of the phone's settings, and whether the image has the locale's formats
    private static void logLocale() {
        var format = Locale.getDefault(Locale.Category.FORMAT);
        var now = LocalDateTime.now();
        System.out.println("sampler: locale " + Locale.getDefault() + ", format " + format
                + ", zone " + ZoneId.systemDefault() + ", now " + now
                + ", week starts " + WeekFields.of(format).getFirstDayOfWeek()
                + ", short " + DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).format(now)
                + " " + DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(now));
    }

}
