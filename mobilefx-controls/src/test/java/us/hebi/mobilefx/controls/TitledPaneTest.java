package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Labeled;
import javafx.scene.control.TitledPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TitledPane: a tap on the title or the Space key opens and closes it, and the height and the chevron animate to the
 * state of the platform. It jumps without motion and does not overshoot with reduced motion. An Accordion keeps one
 * section open.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class TitledPaneTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void tapOpensAndCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var pane = FxTestToolkit.runAndWait(() -> new TitledPane("Arm", block(200)));
            pane.setExpanded(false);
            var scene = show(platform, MobileTheme.Animations.FULL, pane);
            var skin = FxTestToolkit.runAndWait(() -> assertInstanceOf(DisclosureTitledPaneSkin.class, pane.getSkin(), platform.name()));
            double titleHeight = platform.isIos() ? 52 : 56;
            double closed = platform.isIos() ? 0 : 90;
            double open = platform.isIos() ? 90 : 270;
            FxTestToolkit.runAndWait(() -> {
                assertEquals(titleHeight, pane.getHeight(), platform + " only the title");
                assertEquals(closed, chevron(pane).getRotate(), platform.name());
                assertFalse(pane.lookup(".content").isVisible(), platform + " no content");
            });

            tap(scene, pane.lookup(".title"));
            FxTestToolkit.runAndWait(() -> {
                assertTrue(pane.isExpanded(), platform.name());
                assertTrue(skin.getExpansion() < 1, platform + " on its way");
            });
            waitForExpansion(skin, 1);
            FxTestToolkit.runAndWait(() -> {
                var content = (Region) pane.lookup(".content");
                assertEquals(titleHeight + content.getHeight(), pane.getHeight(), 0.5, platform + " the title and the content");
                assertTrue(content.getHeight() >= 200, platform.name());
                assertTrue(content.isVisible(), platform.name());
                assertEquals(open, chevron(pane).getRotate(), 0.01, platform.name());
            });

            tap(scene, pane.lookup(".title"));
            waitForExpansion(skin, 0);
            FxTestToolkit.runAndWait(() -> {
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
            FxTestToolkit.runAndWait(() -> assertTrue(pane.isExpanded(), platform + " a tap leaves it open"));
        }
    }

    @FxTest
    public void jumpsWithoutMotionNoOvershootReduced() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var pane = FxTestToolkit.runAndWait(() -> new TitledPane("Arm", block(200)));
            pane.setExpanded(false);
            var scene = show(platform, MobileTheme.Animations.OFF, pane);
            var skin = (DisclosureTitledPaneSkin) FxTestToolkit.runAndWait(pane::getSkin);
            FxTestToolkit.runAndWait(() -> {
                pane.setExpanded(true);
                assertEquals(1, skin.getExpansion(), platform + " jumps without motion");
                MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
                pane.setAnimated(false);
                pane.setExpanded(false);
                assertEquals(0, skin.getExpansion(), platform + " jumps when not animated");
                pane.setAnimated(true);
                MotionScenes.setAnimations(scene, MobileTheme.Animations.REDUCED);
            });
            var highest = new AtomicReference<>(0.0);
            Runnable sample = () -> highest.set(Math.max(highest.get(), skin.getExpansion()));
            FxTestToolkit.runAndWait(() -> {
                scene.addPostLayoutPulseListener(sample);
                pane.setExpanded(true);
                assertTrue(skin.getExpansion() < 1, platform + " moves under reduced motion");
            });
            waitForExpansion(skin, 1);
            FxTestToolkit.runAndWait(() -> scene.removePostLayoutPulseListener(sample));
            assertTrue(highest.get() <= 1, platform + " without an overshoot " + highest.get());
        }
    }

    @FxTest
    public void accordionKeepsOneOpen() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var panes = FxTestToolkit.runAndWait(() -> List.of(new TitledPane("One", block(100)), new TitledPane("Two", block(120)),
                    new TitledPane("Three", block(140))));
            var accordion = FxTestToolkit.runAndWait(() -> new Accordion(panes.toArray(TitledPane[]::new)));
            var scene = show(platform, MobileTheme.Animations.OFF, accordion);
            FxTestToolkit.runAndWait(() -> {
                assertInstanceOf(DisclosureAccordionSkin.class, accordion.getSkin(), platform.name());
                assertTrue(panes.stream().noneMatch(TitledPane::isExpanded), platform + " all closed");
                assertEquals(sumOfHeights(panes), accordion.getHeight(), 0.5, platform + " as tall as its sections");
            });
            tap(scene, panes.get(0).lookup(".title"));
            FxTestToolkit.runAndWait(() -> {
                assertSame(panes.get(0), accordion.getExpandedPane(), platform.name());
                assertTrue(panes.get(0).isExpanded(), platform.name());
            });
            tap(scene, panes.get(1).lookup(".title"));
            FxTestToolkit.runAndWait(() -> {
                assertSame(panes.get(1), accordion.getExpandedPane(), platform.name());
                assertFalse(panes.get(0).isExpanded(), platform + " the other one closes");
                assertTrue(panes.get(1).isExpanded(), platform.name());
                accordion.getScene().getRoot().layout();
                assertEquals(sumOfHeights(panes), accordion.getHeight(), 0.5, platform.name());
                assertEquals(panes.get(0).getHeight(), panes.get(1).getLayoutY(), 0.5, platform + " one under the other");
            });
            tap(scene, panes.get(1).lookup(".title"));
            FxTestToolkit.runAndWait(() -> {
                assertNull(accordion.getExpandedPane(), platform + " none open");
                accordion.setExpandedPane(panes.get(2));
                assertTrue(panes.get(2).isExpanded(), platform + " by the expanded pane");
                assertFalse(panes.get(1).isExpanded(), platform.name());
            });
        }
    }

    @FxTest
    public void longTitleWraps() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var title = "Section with a longer title";
            var panes = FxTestToolkit.runAndWait(() -> List.of(new TitledPane("Arm", block(100)), new TitledPane(title, block(100))));
            panes.forEach(pane -> {
                pane.setExpanded(false);
                pane.setMaxWidth(160);
            });
            show(platform, MobileTheme.Animations.OFF, new VBox(panes.toArray(Node[]::new)));
            FxTestToolkit.runAndWait(() -> {
                var shortTitle = (Region) panes.get(0).lookup(".title");
                var longTitle = (Region) panes.get(1).lookup(".title");
                assertTrue(longTitle.getHeight() > shortTitle.getHeight(), platform + " grows " + longTitle.getHeight());
                assertEquals(longTitle.getHeight(), panes.get(1).getHeight(), 0.5, platform + " the pane with it");
                var label = (Labeled) panes.get(1).lookup(".title > .text");
                var shown = label.getChildrenUnmodifiable().stream().filter(Text.class::isInstance).map(Text.class::cast).findFirst().orElseThrow();
                assertEquals(title, shown.getText(), platform + " not truncated");
            });
        }
    }

    private static Scene show(MobileOs platform, MobileTheme.Animations level, Node node) throws Exception {
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new VBox(node), 393, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, 393, 700);
        // set after the scene is shown, because an installed MobileTheme sets the level when it shows
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, level));
        FxTestToolkit.waitForEvents();
        return scene;
    }

    private static void waitForExpansion(DisclosureTitledPaneSkin skin, double target) throws Exception {
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> skin.getExpansion() == target));
        FxTestToolkit.waitForEvents();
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

    // a tap of a finger through the scene, which picks the node under it
    private static void tap(Scene scene, Node node) {
        var at = FxTestToolkit.runAndWait(() -> {
            var bounds = node.getLayoutBounds();
            return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        });
        FxTestToolkit.runAndWait(() -> {
            FakeTouch.tap(scene, at.getX(), at.getY());
        });
        FxTestToolkit.waitForEvents();
    }

}
