package us.hebi.mobile.ui.controls;

import javafx.application.Application;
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
import us.hebi.mobile.ui.controls.MobileTheme.Animations;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The levels of {@link MobileTheme#animationsProperty()} on the iOS theme as measured on iOS 27: FULL and REDUCED
 * slide a pushed page and a sheet in, CROSS_FADE fades them in place as UIKit under Prefer Cross-Fade Transitions,
 * REDUCED and CROSS_FADE keep the fades but not the knob's stretch or the alert's zoom, OFF shows everything at once
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class MotionLevelsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            MobileTheme.setPlatform(MobileOs.IOS);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @TestFx
    public void pushSlidesFadesOrJumps() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxPlatform.runAndWait(() -> {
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
                        assertNull(first.getParent(), "at once");
                    }
                }
                FxPlatform.finishTransitions();
                assertEquals(0, view.getTranslateX(), level.name());
                assertEquals(1, view.getOpacity(), level.name());
                assertNull(first.getParent(), level.name());

                shell.back();
                var back = view(shell.getCurrentPage());
                if (level == Animations.CROSS_FADE) {
                    assertEquals(0, back.getTranslateX(), "back fades too");
                    assertEquals(0, back.getOpacity(), "back fades too");
                } else if (level != Animations.OFF) {
                    assertTrue(back.getTranslateX() < 0, level + " back slides");
                }
                FxPlatform.finishTransitions();
                assertEquals(1, back.getOpacity(), level.name());
                assertNull(view.getParent(), level.name());
            });
        }
    }

    // UITabBarController swaps the content in one frame at every level
    @TestFx
    public void tabSwitchesAtOnce() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxPlatform.runAndWait(() -> {
                var second = page("Second");
                var secondTab = shell.addTab("Second", Icons.REFRESH, second);
                var first = view(shell.getCurrentPage());
                shell.select(secondTab);
                var view = view(second);
                assertEquals(1, view.getOpacity(), level.name());
                assertEquals(1, view.getScaleX(), level.name());
                assertNull(first.getParent(), level + " at once");
                assertEquals(List.of(view), view.getParent().getChildrenUnmodifiable(), level.name());
            });
        }
    }

    @TestFx
    public void sheetSlidesFadesOrJumps() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxPlatform.runAndWait(() -> {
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
                FxPlatform.finishTransitions();
                assertEquals(0, scroll.getTranslateY(), level.name());
                assertEquals(1, scroll.getOpacity(), level.name());

                shell.closeSheet();
                assertFalse(shell.isSheetShowing(), level.name());
                if (level == Animations.OFF) {
                    assertNull(root.lookup(".sheet-scroll"), "gone at once");
                } else {
                    assertNotNull(root.lookup(".sheet-scroll"), level + " on its way out");
                }
                if (level == Animations.CROSS_FADE) {
                    assertEquals(0, scroll.getTranslateY(), "fades out in place");
                }
                FxPlatform.finishTransitions();
                assertNull(root.lookup(".sheet-scroll"), level.name());
            });
        }
    }

    // UIAlertController comes in from 1.2 times its size, under Reduce Motion it only fades in
    @TestFx
    public void alertZoomsOnlyWithFullMotion() throws Exception {
        for (Animations level : LEVELS) {
            var shell = showShell(level);
            FxPlatform.runAndWait(() -> {
                var dialog = SceneDialog.message("Title", "Message", ButtonType.OK);
                dialog.show(shell, null);
                var pane = MobileRoot.of(shell).lookup(".dialog-pane");
                assertEquals(level == Animations.FULL ? 1.2 : 1, pane.getScaleX(), 1E-9, level.name());
                assertEquals(level == Animations.OFF ? 1 : 0, pane.getOpacity(), 1E-9, level + " fades in");
                dialog.close(ButtonType.OK);
            });
        }
    }

    // UIButton's dim fades back with reduced motion too, the knob neither stretches nor moves its stretch, and without
    // motion nothing fades. JavaFX 27 asks only a simple selector for an @media, so the levels are pseudo-classes of
    // the root.
    @TestFx
    public void stylesheetsKeepTheFadesWithReducedMotion() throws Exception {
        for (Animations level : LEVELS) {
            var button = new Button("button");
            var toggle = new ToggleButton();
            toggle.getStyleClass().add("switch");
            var scene = FxPlatform.showScene(() -> ios(new Scene(new VBox(button, toggle), 393, 600)), 393, 600);
            FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(level));
            FxPlatform.waitForEvents();
            var events = new ArrayList<TransitionEvent>();
            double size = FxPlatform.runAndWait(() -> ((Region) toggle.lookup(".thumb")).getMinWidth());
            FxPlatform.runAndWait(() -> {
                scene.getRoot().addEventHandler(TransitionEvent.ANY, events::add);
                button.arm();
                toggle.arm();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(button::disarm);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var thumb = (Region) toggle.lookup(".thumb");
                boolean reduced = level == Animations.REDUCED || level == Animations.CROSS_FADE;
                assertEquals(level != Animations.OFF, runs(events, button, "-fx-opacity"), level + " the button's fade");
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
        var shell = FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(level);
            var created = new Shell();
            created.addTab("First", Icons.CHECK, page("First"));
            return created;
        });
        FxPlatform.showScene(() -> ios(new Scene(new MobileRoot(shell), 393, 700)), 393, 700);
        FxPlatform.waitForEvents();
        return shell;
    }

    // the theme's own, an earlier test may have taken the application's back
    private static Scene ios(Scene scene) {
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        return scene;
    }

    // the page's view in the shell, its top bar over its content
    private static Node view(Page page) {
        return page.getTopAppBar().getParent();
    }

    private static Page page(String title) {
        var content = new StackPane();
        return new Page(title) {
            @Override
            public Node getContent() {
                return content;
            }
        };
    }

    private static final Animations[] LEVELS = {Animations.FULL, Animations.REDUCED, Animations.CROSS_FADE, Animations.OFF};

}
