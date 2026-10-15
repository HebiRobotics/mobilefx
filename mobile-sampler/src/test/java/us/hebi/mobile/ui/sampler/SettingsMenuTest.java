package us.hebi.mobile.ui.sampler;

import javafx.application.Application;
import javafx.event.EventType;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.MobileTheme.AndroidMotion;
import us.hebi.mobile.ui.controls.MobileTheme.Animations;
import us.hebi.mobile.ui.controls.MobileTheme.Appearance;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's settings menu in the phone sampler's bar, where it shows in the scene, and in the desktop's:
 * four sections with a check at the current choice, a row sets its property and closes the menu, and the
 * checks follow the properties when it opens again
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public class SettingsMenuTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.androidMotionProperty().set(AndroidMotion.STANDARD);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void choosesAndChecksEachSetting() throws Exception {
        for (MobileOs start : PLATFORMS) {
            MobileOs other = start == MobileOs.IOS ? MobileOs.ANDROID : MobileOs.IOS;
            var button = showInThePhoneSamplersBar(start, Animations.SYSTEM);
            // the system's reduced motion, so a menu is there and gone at once
            FxPlatform.runAndWait(() -> button.getScene().getPreferences().setReducedMotion(true));
            FxPlatform.waitForEvents();
            var root = FxPlatform.runAndWait(() -> MobileRoot.of(button));

            open(button);
            FxPlatform.runAndWait(() -> {
                assertEquals("Settings", button.getAccessibleText());
                assertEquals(List.of("Platform", "Appearance", "Animations", "Android motion"), texts(root, ".menu-item:disabled"), start + " sections");
                assertEquals(3, root.lookupAll(".scene-menu .separator").size(), start + " lines between them");
                assertEquals(List.of("iOS", "Android", "System", "Light", "Dark", "System", "Full", "Reduced", "Cross-fade", "Off",
                        "Standard", "Expressive", "Easing"), texts(root, ".radio-menu-item"), start.name());
                assertEquals(List.of(start == MobileOs.IOS ? "iOS" : "Android", "System", "System", "Standard"), texts(root, ".radio-menu-item:checked"), start.name());
                var card = root.lookup(".scene-menu .context-menu");
                var bounds = root.sceneToLocal(card.localToScene(card.getLayoutBounds()));
                assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= root.getWidth() && bounds.getMinY() >= 0 && bounds.getMaxY() <= root.getHeight(),
                        start + " whole on the phone's screen " + bounds);
                tap(rows(root, ".radio-menu-item").get(other == MobileOs.IOS ? 0 : 1));
                assertEquals(other, MobileTheme.getPlatform(), start + " applied at once");
                assertFalse(button.isShowing(), start + " and the menu closes");
            });
            FxPlatform.waitForEvents();
            assertNull(FxPlatform.runAndWait(() -> root.lookup(".scene-menu")), start + " gone from the root");

            open(button);
            FxPlatform.runAndWait(() -> {
                assertEquals(List.of(other == MobileOs.IOS ? "iOS" : "Android", "System", "System", "Standard"), texts(root, ".radio-menu-item:checked"), start + " in " + other);
                tap(rows(root, ".radio-menu-item").get(4));
                assertEquals(Appearance.DARK, MobileTheme.appearanceProperty().get(), start.name());
                assertFalse(button.isShowing(), start.name());
            });
            open(button);
            FxPlatform.runAndWait(() -> {
                tap(rows(root, ".radio-menu-item").get(9));
                assertEquals(Animations.OFF, MobileTheme.animationsProperty().get(), start.name());
                assertFalse(button.isShowing(), start.name());
            });
            open(button);
            FxPlatform.runAndWait(() -> {
                tap(rows(root, ".radio-menu-item").get(11));
                assertEquals(AndroidMotion.EXPRESSIVE, MobileTheme.androidMotionProperty().get(), start.name());
                assertFalse(button.isShowing(), start.name());
            });
            open(button);
            FxPlatform.runAndWait(() -> {
                assertEquals(List.of(other == MobileOs.IOS ? "iOS" : "Android", "Dark", "Off", "Expressive"), texts(root, ".radio-menu-item:checked"), start + " the checks moved");
                button.hide();
                // from elsewhere, e.g. the smoke hook
                MobileTheme.appearanceProperty().set(Appearance.LIGHT);
                MobileTheme.androidMotionProperty().set(AndroidMotion.STANDARD);
                MobileTheme.setPlatform(start);
            });
            open(button);
            FxPlatform.runAndWait(() -> {
                assertEquals(List.of(start == MobileOs.IOS ? "iOS" : "Android", "Light", "Off", "Standard"), texts(root, ".radio-menu-item:checked"), start + " follows the properties");
                button.hide();
            });
        }
    }

    // The switch restyles the scene while the menu, which opened with its motion, is still on its way out
    @Test
    public void switchesThePlatformWithTheMenuInMotion() throws Exception {
        var errors = new CopyOnWriteArrayList<Throwable>();
        var handler = FxPlatform.runAndWait(() -> Thread.currentThread().getUncaughtExceptionHandler());
        FxPlatform.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> errors.add(error)));
        try {
            for (MobileOs start : PLATFORMS) {
                MobileOs other = start == MobileOs.IOS ? MobileOs.ANDROID : MobileOs.IOS;
                var button = showInThePhoneSamplersBar(start, Animations.FULL);
                var root = FxPlatform.runAndWait(() -> MobileRoot.of(button));
                open(button);
                FxPlatform.runAndWait(() -> tap(rows(root, ".radio-menu-item").get(other == MobileOs.IOS ? 0 : 1)));
                FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> root.lookup(".scene-menu") == null));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertEquals(other, MobileTheme.getPlatform(), start.name());
                    assertFalse(button.isShowing(), start.name());
                    assertEquals(MobileTheme.getStylesheet(other), Application.getUserAgentStylesheet(), start.name());
                });
                open(button);
                FxPlatform.runAndWait(() -> {
                    assertEquals(List.of(other == MobileOs.IOS ? "iOS" : "Android", "System", "Full", "Standard"), texts(root, ".radio-menu-item:checked"), start + " opens again in " + other);
                    button.hide();
                });
            }
        } finally {
            FxPlatform.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler(handler));
        }
        assertEquals(List.of(), errors);
    }

    // The desktop's bar is outside the page's root, so the menu is JavaFX's window, which the switch restyles too
    @Test
    public void desktopBarOpensTheMenuInItsWindow() throws Exception {
        for (MobileOs start : PLATFORMS) {
            MobileOs other = start == MobileOs.IOS ? MobileOs.ANDROID : MobileOs.IOS;
            var stage = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(start);
                MobileTheme.appearanceProperty().set(Appearance.SYSTEM);
                MobileTheme.animationsProperty().set(Animations.SYSTEM);
                var created = new Stage();
                new Sampler().start(created);
                return created;
            });
            try {
                FxPlatform.waitForEvents();
                var button = FxPlatform.runAndWait(() -> (MenuButton) stage.getScene().lookup("#" + SettingsMenu.ID));
                FxPlatform.runAndWait(button::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertNull(MobileRoot.of(button), start + " no root above the bar");
                    var menu = window(button);
                    assertEquals(List.of(start == MobileOs.IOS ? "iOS" : "Android", "System", "System", "Standard"), checked(button), start.name());
                    tap(List.copyOf(menu.getSkin().getNode().lookupAll(".radio-menu-item")).get(other == MobileOs.IOS ? 0 : 1));
                    assertEquals(other, MobileTheme.getPlatform(), start + " applied at once");
                    assertFalse(button.isShowing(), start + " and the menu closes");
                    assertFalse(menu.isShowing(), start + " with its window");
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(button::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertEquals(List.of(other == MobileOs.IOS ? "iOS" : "Android", "System", "System", "Standard"), checked(button), start + " in " + other);
                    tap(List.copyOf(window(button).getSkin().getNode().lookupAll(".radio-menu-item")).get(4));
                    assertEquals(Appearance.DARK, MobileTheme.appearanceProperty().get(), start.name());
                    assertEquals(List.of(other == MobileOs.IOS ? "iOS" : "Android", "Dark", "System", "Standard"), checked(button), start.name());
                    assertFalse(button.isShowing(), start.name());
                });
            } finally {
                FxPlatform.runAndWait(stage::hide);
            }
        }
    }

    // MobileSampler's bar with the page picker and the settings in its root, which is the scene's, at an iPhone's width
    private static MenuButton showInThePhoneSamplersBar(MobileOs platform, Animations animations) throws Exception {
        var button = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            MobileTheme.appearanceProperty().set(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(animations);
            return SettingsMenu.create();
        });
        FxPlatform.showScene(() -> {
            var pages = new ChoiceBox<String>();
            pages.getItems().setAll("Buttons");
            pages.getSelectionModel().select(0);
            var spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            var bar = new HBox(8, pages, spacer, button);
            bar.setAlignment(Pos.CENTER_LEFT);
            bar.setStyle("-fx-padding: 8 12 8 12");
            var frame = new BorderPane();
            frame.setTop(bar);
            return new Scene(new MobileRoot(frame));
        }, 393, 852);
        FxPlatform.waitForEvents();
        return button;
    }

    private static void open(MenuButton button) {
        FxPlatform.runAndWait(button::show);
        FxPlatform.waitForEvents();
    }

    // the stock menu's window over the button
    private static ContextMenu window(MenuButton button) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == button && menu.isShowing()) {
                return menu;
            }
        }
        throw new AssertionError("no menu showing");
    }

    private static List<String> checked(MenuButton button) {
        var texts = new ArrayList<String>();
        for (MenuItem item : button.getItems()) {
            if (item instanceof RadioMenuItem radio && radio.isSelected()) {
                texts.add(radio.getText());
            }
        }
        return texts;
    }

    private static List<Node> rows(MobileRoot root, String selector) {
        return List.copyOf(root.lookupAll(".scene-menu " + selector));
    }

    private static List<String> texts(MobileRoot root, String selector) {
        var texts = new ArrayList<String>();
        for (Node row : rows(root, selector)) {
            texts.add(((Label) row.lookup(".label")).getText());
        }
        return texts;
    }

    private static void tap(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED));
    }

    // synthesized, as JavaFX makes them from touch
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null);
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
