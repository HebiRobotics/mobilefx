package us.hebi.mobile.ui.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A TitledPane opens and closes on a tap on its title or Space, its height and chevron move to the platform's open
 * or closed state and settle there, jump without motion and do not overshoot under reduced motion, and an Accordion
 * keeps one section open
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class TitledPaneTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void tapOpensAndCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var pane = FxPlatform.runAndWait(() -> new TitledPane("Arm", block(200)));
            pane.setExpanded(false);
            var scene = show(platform, MobileTheme.Animations.FULL, pane);
            var skin = FxPlatform.runAndWait(() -> assertInstanceOf(DisclosureTitledPaneSkin.class, pane.getSkin(), platform.name()));
            double titleHeight = platform == MobileOs.IOS ? 44 : 56;
            double closed = platform == MobileOs.IOS ? 0 : 90;
            double open = platform == MobileOs.IOS ? 90 : 270;
            FxPlatform.runAndWait(() -> {
                assertEquals(titleHeight, pane.getHeight(), platform + " only the title");
                assertEquals(closed, chevron(pane).getRotate(), platform.name());
                assertFalse(pane.lookup(".content").isVisible(), platform + " no content");
            });

            tap(scene, pane.lookup(".title"));
            FxPlatform.runAndWait(() -> {
                assertTrue(pane.isExpanded(), platform.name());
                assertTrue(skin.getExpansion() < 1, platform + " on its way");
            });
            settle(skin, 1);
            FxPlatform.runAndWait(() -> {
                var content = (Region) pane.lookup(".content");
                assertEquals(titleHeight + content.getHeight(), pane.getHeight(), 0.5, platform + " the title and the content");
                assertTrue(content.getHeight() >= 200, platform.name());
                assertTrue(content.isVisible(), platform.name());
                assertEquals(open, chevron(pane).getRotate(), 0.01, platform.name());
            });

            tap(scene, pane.lookup(".title"));
            settle(skin, 0);
            FxPlatform.runAndWait(() -> {
                assertFalse(pane.isExpanded(), platform.name());
                assertEquals(titleHeight, pane.getHeight(), 0.5, platform + " closed again");
                assertEquals(closed, chevron(pane).getRotate(), 0.01, platform.name());

                pane.requestFocus();
                pane.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false));
                assertTrue(pane.isExpanded(), platform + " Space opens it");

                pane.setCollapsible(false);
                assertFalse(pane.lookup(".arrow-button").isVisible(), platform + " no chevron when it cannot close");
            });
            tap(scene, pane.lookup(".title"));
            FxPlatform.runAndWait(() -> assertTrue(pane.isExpanded(), platform + " a tap leaves it open"));
        }
    }

    @Test
    public void jumpsWithoutMotionNoOvershootReduced() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var pane = FxPlatform.runAndWait(() -> new TitledPane("Arm", block(200)));
            pane.setExpanded(false);
            var scene = show(platform, MobileTheme.Animations.OFF, pane);
            var skin = (DisclosureTitledPaneSkin) FxPlatform.runAndWait(pane::getSkin);
            FxPlatform.runAndWait(() -> {
                pane.setExpanded(true);
                assertEquals(1, skin.getExpansion(), platform + " jumps without motion");
                FxPlatform.setAnimations(scene, MobileTheme.Animations.FULL);
                pane.setAnimated(false);
                pane.setExpanded(false);
                assertEquals(0, skin.getExpansion(), platform + " jumps when not animated");
                pane.setAnimated(true);
                FxPlatform.setAnimations(scene, MobileTheme.Animations.REDUCED);
            });
            var highest = new AtomicReference<>(0.0);
            Runnable sample = () -> highest.set(Math.max(highest.get(), skin.getExpansion()));
            FxPlatform.runAndWait(() -> {
                scene.addPostLayoutPulseListener(sample);
                pane.setExpanded(true);
                assertTrue(skin.getExpansion() < 1, platform + " moves under reduced motion");
            });
            settle(skin, 1);
            FxPlatform.runAndWait(() -> scene.removePostLayoutPulseListener(sample));
            assertTrue(highest.get() <= 1, platform + " without an overshoot " + highest.get());
        }
    }

    @Test
    public void accordionKeepsOneOpen() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var panes = FxPlatform.runAndWait(() -> List.of(new TitledPane("One", block(100)), new TitledPane("Two", block(120)),
                    new TitledPane("Three", block(140))));
            var accordion = FxPlatform.runAndWait(() -> new Accordion(panes.toArray(TitledPane[]::new)));
            var scene = show(platform, MobileTheme.Animations.OFF, accordion);
            FxPlatform.runAndWait(() -> {
                assertInstanceOf(DisclosureAccordionSkin.class, accordion.getSkin(), platform.name());
                assertTrue(panes.stream().noneMatch(TitledPane::isExpanded), platform + " all closed");
                assertEquals(sumOfHeights(panes), accordion.getHeight(), 0.5, platform + " as tall as its sections");
            });
            tap(scene, panes.get(0).lookup(".title"));
            FxPlatform.runAndWait(() -> {
                assertSame(panes.get(0), accordion.getExpandedPane(), platform.name());
                assertTrue(panes.get(0).isExpanded(), platform.name());
            });
            tap(scene, panes.get(1).lookup(".title"));
            FxPlatform.runAndWait(() -> {
                assertSame(panes.get(1), accordion.getExpandedPane(), platform.name());
                assertFalse(panes.get(0).isExpanded(), platform + " the other one closes");
                assertTrue(panes.get(1).isExpanded(), platform.name());
                accordion.getScene().getRoot().layout();
                assertEquals(sumOfHeights(panes), accordion.getHeight(), 0.5, platform.name());
                assertEquals(panes.get(0).getHeight(), panes.get(1).getLayoutY(), 0.5, platform + " one under the other");
            });
            tap(scene, panes.get(1).lookup(".title"));
            FxPlatform.runAndWait(() -> {
                assertNull(accordion.getExpandedPane(), platform + " none open");
                accordion.setExpandedPane(panes.get(2));
                assertTrue(panes.get(2).isExpanded(), platform + " by the expanded pane");
                assertFalse(panes.get(1).isExpanded(), platform.name());
            });
        }
    }

    private static Scene show(MobileOs platform, MobileTheme.Animations level, Node node) throws Exception {
        var scene = FxPlatform.showScene(() -> {
            var created = new Scene(new VBox(node), 393, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, 393, 700);
        // after the show, where an installed MobileTheme sets the scene's own
        FxPlatform.runAndWait(() -> FxPlatform.setAnimations(scene, level));
        FxPlatform.waitForEvents();
        return scene;
    }

    private static void settle(DisclosureTitledPaneSkin skin, double target) throws Exception {
        FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> skin.getExpansion() == target));
        FxPlatform.waitForEvents();
    }

    private static Region block(double height) {
        var block = new Region();
        block.setPrefHeight(height);
        return block;
    }

    private static Node chevron(TitledPane pane) {
        return pane.lookup(".arrow-button > .icon");
    }

    private static double sumOfHeights(List<TitledPane> panes) {
        return panes.stream().mapToDouble(Region::getHeight).sum();
    }

    // a finger's tap through the scene, which picks the node under it
    private static void tap(Scene scene, Node node) {
        var at = FxPlatform.runAndWait(() -> {
            var bounds = node.getLayoutBounds();
            return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        });
        FxPlatform.runAndWait(() -> {
            glass(scene, MouseEvent.MOUSE_PRESSED, at);
            glass(scene, MouseEvent.MOUSE_RELEASED, at);
        });
        FxPlatform.waitForEvents();
    }

    private static void glass(Scene scene, EventType<MouseEvent> type, Point2D at) {
        double screenX = scene.getWindow().getX() + scene.getX() + at.getX();
        double screenY = scene.getWindow().getY() + scene.getY() + at.getY();
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), screenX, screenY,
                MouseButton.PRIMARY, 1, false, false, false, false,
                type == MouseEvent.MOUSE_PRESSED, false, false, true, false, false, null));
    }

}
