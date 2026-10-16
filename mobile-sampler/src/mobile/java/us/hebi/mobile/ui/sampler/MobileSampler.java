package us.hebi.mobile.ui.sampler;

import javafx.application.Application;
import javafx.css.CssMetaData;
import javafx.css.CssParser;
import javafx.css.Styleable;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Control;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.ui.controls.KeyboardLift;
import us.hebi.mobile.ui.controls.MobileFXML;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.MobileTheme.Keys;
import us.hebi.mobile.ui.controls.Motion;
import us.hebi.mobile.ui.controls.PullToRefresh;
import us.hebi.mobile.ui.controls.SceneMenu;
import us.hebi.mobile.ui.controls.Scrolling;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.controls.TouchSamples;
import us.hebi.mobile.ui.host.KeyboardType;
import us.hebi.mobile.ui.host.MobileFxPlatform;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * The sampler on a phone: one page at a time below the {@link PagePicker} and the {@link SettingsMenu}, the system's dark mode, reduced
 * motion and touches from the platform library, which the settings menu adds its frame counter to. At the start it logs the skin and
 * the -mobile-motion of every control of every page in both themes, the theme's CSS errors and the locale and time zone it started with,
 * then every change of the scene's colour scheme and reduced motion. A stylesheet pushed into the theme
 * directory of its files replaces the theme's ({@link CssReload}).
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MobileSampler extends Application {

    @Override
    public void start(Stage stage) {
        MobileTheme.setSystemDark(MobileFxPlatform.darkProperty());
        MobileTheme.setSystemAppDark(MobileFxPlatform::setAppDark);
        MobileTheme.setSystemReducedMotion(MobileFxPlatform.reducedMotionProperty());
        MobileTheme.setSystemCrossFade(MobileFxPlatform.crossFadeProperty());
        MobileTheme.setSystemSafeArea(MobileFxPlatform.safeAreaProperty());
        MobileTheme.setSystemTouch(() -> {
            var touch = MobileFxPlatform.getTouch();
            return new TouchSamples(touch.liftNanos(), touch.nanos(), touch.x(), touch.y());
        });
        MobileTheme.setSystemKeyboard((node, keys) -> MobileFxPlatform.setKeyboardType(node, keyboardType(keys)));
        MobileTheme.setSystemFocusWithoutKeyboard(MobileFxPlatform::focusWithoutKeyboard);
        MobileTheme.setSystemDateTimePatterns(MobilePlatform::getDateTimePattern);
        // logged for the device scripts, which cannot feel it
        MobileTheme.setSystemHaptics(kind -> {
            System.out.println("sampler: haptic " + kind);
            MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name()));
        });
        MobileTheme.install();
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
        frame.paddingProperty().bind(MobileFxPlatform.safeAreaProperty());
        var area = new MobileRoot(frame);

        var pages = PagePicker.create();
        pages.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            // not a group's title, which the keys can reach
            if (selected instanceof SamplerPages.SamplerPage sample) {
                show(sample.create(), page, scroll, frame);
                area.setContent(SamplerPages.screen(frame, sample));
            }
        });
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var settings = SettingsMenu.create();
        // the host's, which only a phone has
        var frameCounter = new CheckMenuItem("Frame counter");
        frameCounter.selectedProperty().bindBidirectional(MobileFxPlatform.frameCounterProperty());
        settings.getItems().addAll(new SeparatorMenuItem(), SceneMenu.title("Debug"), frameCounter);
        var bar = new HBox(8, pages, spacer, settings);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setStyle("-fx-padding: 8 12 8 12");
        // the page after the bar, so that one that pans up with the keyboard lies over it as a window's top leaves the screen
        frame.setTop(bar);
        frame.setCenter(scroll);

        var scene = new Scene(area);
        stage.setScene(scene);
        stage.show();
        MobileFxPlatform.setBackHandler(() -> Sampler.back(area));
        var lift = new KeyboardLift(scroll);
        MobileFxPlatform.keyboardProperty().addListener((obs, old, keyboard) -> {
            lift.setKeyboard(keyboard.height(), keyboard.duration(), keyboard.curve());
            area.setKeyboard(keyboard.height(), keyboard.duration(), keyboard.curve());
            // a page whose overlays show from the start has a root of its own
            if (area.lookup(".shell") instanceof Shell shell && MobileRoot.of(shell) != area) {
                MobileRoot.of(shell).setKeyboard(keyboard.height(), keyboard.duration(), keyboard.curve());
            }
        });

        check(page);
        // after the check, which switches the platform for every page
        CssReload.start(MobilePlatform.getFilesDirectory().resolve("theme"));
        pages.getSelectionModel().select(PagePicker.page(pages, 0));

        scene.getPreferences().colorSchemeProperty().addListener(obs -> log(scene));
        scene.getPreferences().reducedMotionProperty().addListener(obs -> log(scene));
        log(scene);
        logLocale();

        StallWatchdog.start();
        Smoke.start(MobilePlatform.getFilesDirectory().resolve("smoke"), pages, page);
        StartPage.select(MobilePlatform.getFilesDirectory().resolve("page"), pages);
        var probe = PopupProbe.kinds(MobilePlatform.getFilesDirectory().resolve("popup"));
        if (probe != null && !probe.isBlank()) {
            PopupProbe.start(probe, pages, bar, area);
        }
    }

    // The platform library's keyboard for what a control takes, null for its default. A date keeps the text
    // keyboard on Android: Samsung's date keypad has digits only, without the separator of the date (S20)
    private static KeyboardType keyboardType(Keys keys) {
        if (keys == null) {
            return null;
        }
        return switch (keys) {
            case NUMBER -> KeyboardType.NUMBER;
            case DECIMAL -> KeyboardType.DECIMAL;
            case SIGNED_DECIMAL -> KeyboardType.SIGNED_DECIMAL;
            case DATE -> MobileOs.family() == MobileOs.IOS ? KeyboardType.DATE : null;
            case ONE_TIME_CODE -> KeyboardType.ONE_TIME_CODE;
            case PHONE -> KeyboardType.PHONE;
            case CHARACTERS -> KeyboardType.CHARACTERS;
        };
    }

    // A page with a shell fills the area below the bar as an app's would, instead of the desktop's
    // phone-sized one in the scrolling page, whose tab bar would end below the screen
    private static void show(Region content, StackPane page, ScrollPane scroll, BorderPane frame) {
        logMenuItems(content);
        SamplerPages.padPhoneFrame(frame, content, MobileFxPlatform.safeAreaProperty());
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

    // Every page in both themes, in the scene so that CSS creates the skins
    private static void check(StackPane page) {
        var initial = MobileTheme.getPlatform();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            MobileTheme.setPlatform(platform);
            Set<String> controls = new TreeSet<>();
            for (SamplerPages.SamplerPage sample : SamplerPages.all()) {
                page.getChildren().setAll(sample.create());
                // the second pass styles the properties of the skins the first one created
                page.applyCss();
                page.applyCss();
                collect(page, controls);
            }
            controls.forEach(control -> System.out.println("sampler " + platform + ": " + control));
        }
        CssParser.errorsProperty().forEach(error -> System.out.println("sampler css: " + error));
        page.getChildren().clear();
        MobileTheme.setPlatform(initial);
    }

    @SuppressWarnings("unchecked")
    private static void collect(Parent parent, Set<String> controls) {
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Control control) {
                var line = control.getClass().getSimpleName() + control.getStyleClass() + " "
                        + (control.getSkin() == null ? "NO SKIN" : control.getSkin().getClass().getSimpleName());
                for (CssMetaData<? extends Styleable, ?> metaData : control.getCssMetaData()) {
                    if (metaData.getProperty().equals("-mobile-motion")) {
                        line += " -mobile-motion " + ((CssMetaData<Control, ?>) metaData).getStyleableProperty(control).getValue();
                    }
                }
                controls.add(line);
            }
            if (child instanceof Parent nested) {
                collect(nested, controls);
            }
        }
    }

}
