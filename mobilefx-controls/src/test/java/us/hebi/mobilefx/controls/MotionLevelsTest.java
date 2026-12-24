package us.hebi.mobilefx.controls;

import javafx.css.TransitionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The levels of {@link MobileTheme#animationsProperty()} on the iOS theme, as measured on iOS 27. FULL and REDUCED
 * slide in a pushed page and a sheet. CROSS_FADE fades them in place, like UIKit under Prefer Cross-Fade Transitions.
 * REDUCED and CROSS_FADE keep the fades, but not the stretch of the knob or the zoom of the alert. OFF shows everything
 * at once.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
@Tag("theme-install")
public class MotionLevelsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.install();
            MobileTheme.setPlatform(MobileOs.IOS);
        });
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void pushSlidesFadesOrJumps() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxTestToolkit.runAndWait(() -> {
                var first = view(shell.getCurrentPage());
                var detail = page("Detail");
                shell.push(detail);
                var view = view(detail);
                switch (level) {
                    case FULL, REDUCED -> {
                        assertTrue(view.getTranslateX() > 0, level + " slides in from the right");
                        assertEquals(1, view.getOpacity(), level.name());
                    }
                    case CROSS_FADE -> {
                        assertEquals(0, view.getTranslateX(), "in place");
                        assertEquals(0, view.getOpacity(), "fades in");
                        assertEquals(1, first.getOpacity(), "over the old page, which fades out");
                        assertNotNull(first.getParent());
                    }
                    default -> {
                        assertEquals(0, view.getTranslateX());
                        assertEquals(1, view.getOpacity());
                        assertFalse(first.isVisible(), "at once");
                    }
                }
                FxTestToolkit.waitForIdle();
                assertEquals(0, view.getTranslateX(), level.name());
                assertEquals(1, view.getOpacity(), level.name());
                assertFalse(first.isVisible(), level + " hidden under it");

                shell.back();
                var back = view(shell.getCurrentPage());
                if (level == Animations.CROSS_FADE) {
                    assertEquals(0, back.getTranslateX(), "back fades too");
                    assertEquals(0, back.getOpacity(), "back fades too");
                } else if (level != Animations.OFF) {
                    assertTrue(back.getTranslateX() < 0, level + " back slides");
                }
                FxTestToolkit.waitForIdle();
                assertEquals(1, back.getOpacity(), level.name());
                assertNull(view.getParent(), level.name());
            });
        }
    }

    // UITabBarController swaps the content in one frame at every level
    @FxTest
    public void tabSwitchesAtOnce() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxTestToolkit.runAndWait(() -> {
                var second = page("Second");
                var secondTab = shell.addTab("Second", Icons.REFRESH, second);
                var first = view(shell.getCurrentPage());
                shell.select(secondTab);
                var view = view(second);
                assertEquals(1, view.getOpacity(), level.name());
                assertEquals(1, view.getScaleX(), level.name());
                assertFalse(first.isVisible(), level + " at once");
                assertEquals(List.of(view), view.getParent().getChildrenUnmodifiable().stream().filter(Node::isVisible).toList(), level.name());
            });
        }
    }

    @FxTest
    public void sheetSlidesFadesOrJumps() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxTestToolkit.runAndWait(() -> {
                shell.showSheet(new StackPane(new Label("Sheet")));
                var root = MobileRoot.of(shell);
                root.layout();
                var scroll = root.lookup(".sheet-scroll");
                switch (level) {
                    case FULL, REDUCED -> {
                        assertTrue(scroll.getTranslateY() > 0, level + " slides up");
                        assertEquals(1, scroll.getOpacity(), level.name());
                    }
                    case CROSS_FADE -> {
                        assertEquals(0, scroll.getTranslateY(), "in place");
                        assertEquals(0, scroll.getOpacity(), "fades in");
                    }
                    default -> {
                        assertEquals(0, scroll.getTranslateY());
                        assertEquals(1, scroll.getOpacity());
                    }
                }
                FxTestToolkit.waitForIdle();
                assertEquals(0, scroll.getTranslateY(), level.name());
                assertEquals(1, scroll.getOpacity(), level.name());

                shell.hideSheets();
                assertFalse(shell.isSheetShowing(), level.name());
                if (level == Animations.OFF) {
                    assertNull(root.lookup(".sheet-scroll"), "gone at once");
                } else {
                    assertNotNull(root.lookup(".sheet-scroll"), level + " on its way out");
                }
                if (level == Animations.CROSS_FADE) {
                    assertEquals(0, scroll.getTranslateY(), "fades out in place");
                }
                FxTestToolkit.waitForIdle();
                assertNull(root.lookup(".sheet-scroll"), level.name());
            });
        }
    }

    // UIAlertController comes in from 1.2 times its size, under Reduce Motion it only fades in
    @FxTest
    public void alertZoomsOnlyWithFullMotion() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxTestToolkit.runAndWait(() -> {
                var dialog = new SceneDialog("Title", "Message", ButtonType.OK);
                dialog.show(shell, null);
                var pane = MobileRoot.of(shell).lookup(".dialog-pane");
                assertEquals(level == Animations.FULL ? 1.2 : 1, pane.getScaleX(), 1E-9, level.name());
                assertEquals(level == Animations.OFF ? 1 : 0, pane.getOpacity(), 1E-9, level + " fades in");
                dialog.close(ButtonType.OK);
            });
        }
    }

    // The dim of a UIButton also fades back with reduced motion, but the knob does not stretch. Without motion nothing
    // fades. JavaFX 27 only checks an @media for a simple selector, so the levels are pseudo-classes of the root.
    @FxTest
    public void stylesheetsKeepTheFadesWithReducedMotion() throws Exception {
        for (Animations level : LEVELS) {
            var button = new Button("button");
            var toggle = new ToggleButton();
            toggle.getStyleClass().add("switch");
            var scene = FxTestToolkit.showScene(() -> useIosTheme(new Scene(new VBox(button, toggle), 393, 600)), 393, 600);
            FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(level));
            FxTestToolkit.waitForEvents();
            var events = new ArrayList<TransitionEvent>();
            double size = FxTestToolkit.runAndWait(() -> ((Region) toggle.lookup(".thumb")).getMinWidth());
            FxTestToolkit.runAndWait(() -> {
                scene.getRoot().addEventHandler(TransitionEvent.ANY, events::add);
                button.arm();
                toggle.arm();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                // as ButtonTouch at a lift
                button.pseudoClassStateChanged(ButtonTouch.RELEASED, true);
                button.disarm();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var thumb = (Region) toggle.lookup(".thumb");
                boolean reduced = level == Animations.REDUCED || level == Animations.CROSS_FADE;
                assertEquals(level != Animations.OFF, runs(events, button, "-fx-text-fill"), level + " the button's fade");
                assertEquals(level == Animations.FULL, runs(events, thumb, "-fx-min-width"), level + " the knob's stretch");
                if (reduced) {
                    assertEquals(size, thumb.getMinWidth(), level + " the knob keeps its size");
                }
                toggle.disarm();
            });
        }
    }

    private static boolean runs(List<TransitionEvent> events, Node node, String property) {
        return events.stream().anyMatch(event -> event.getEventType() == TransitionEvent.RUN && event.getTarget() == node
                && event.getPropertyName().equals(property));
    }

    private static Shell showShell(Animations level) throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> {
            MobileTheme.animationsProperty().set(level);
            var created = new Shell();
            created.addTab("First", Icons.CHECK, page("First"));
            return created;
        });
        FxTestToolkit.showScene(() -> useIosTheme(new Scene(new MobileRoot(shell), 393, 700)), 393, 700);
        FxTestToolkit.waitForEvents();
        return shell;
    }

    // sets the theme on the scene, because an earlier test may have removed the stylesheet of the application
    private static Scene useIosTheme(Scene scene) {
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        return scene;
    }

    // the view of the page in the shell, with the top bar over the content
    private static Node view(Page page) {
        return page.getTopAppBar().getParent();
    }

    private static Page page(String title) {
        var content = new StackPane();
        return new Page(title, content);
    }

    private static final Animations[] LEVELS = {Animations.FULL, Animations.REDUCED, Animations.CROSS_FADE, Animations.OFF};

}
