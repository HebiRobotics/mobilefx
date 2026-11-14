package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A tap on a title of the section index and a drag along it pick the section under the finger, with a selection
 * haptic for each new one, and jump the pane to its header, on both platforms
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class SectionIndexTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void tapAndDragPickTheSection() throws Exception {
        var haptics = new ArrayList<MobileTheme.Haptic>();
        MobileTheme.Host.setSystemHaptics(haptics::add);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                haptics.clear();
                var sections = new ArrayList<ListSection>();
                var rows = new VBox();
                for (String letter : List.of("A", "B", "C", "D", "E", "F")) {
                    var header = new ListSection(letter);
                    sections.add(header);
                    rows.getChildren().add(header);
                    for (int i = 0; i < 10; i++) {
                        rows.getChildren().add(new Label(letter + i));
                    }
                }
                var scroll = new ScrollPane(rows);
                var index = new SectionIndex(scroll, sections.toArray(ListSection[]::new));
                var picked = new ArrayList<Integer>();
                index.selectedIndexProperty().addListener((obs, old, value) -> picked.add(value.intValue()));
                var scene = FxTester.showScene(() -> {
                    var created = new Scene(new StackPane(scroll, index), 300, 400);
                    created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    return created;
                }, 300, 400);
                FxTester.waitForEvents();
                assertTrue(index.getWidth() < 40, platform + " a narrow strip, " + index.getWidth() + " px");

                // a tap on D
                var d = center(title(index, 3));
                finger(scene, MouseEvent.MOUSE_PRESSED, d);
                finger(scene, MouseEvent.MOUSE_RELEASED, d);
                FxTester.waitForEvents();
                assertEquals(List.of(3), picked, platform.name());
                assertEquals(List.of(MobileTheme.Haptic.SELECTION), haptics, platform.name());
                assertEquals(sections.get(3).getLayoutY(), Scrolling.getOffset(scroll), 0.5, platform + " D at the top");

                // a drag from A down past C, each new title once
                var a = center(title(index, 0));
                var c = center(title(index, 2));
                finger(scene, MouseEvent.MOUSE_PRESSED, a);
                for (int step = 1; step <= 8; step++) {
                    finger(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(a.getX(), a.getY() + (c.getY() - a.getY()) * step / 8));
                }
                finger(scene, MouseEvent.MOUSE_RELEASED, c);
                FxTester.waitForEvents();
                assertEquals(List.of(3, 0, 1, 2), picked, platform.name());
                assertEquals(4, haptics.size(), platform.name());
                assertEquals(sections.get(2).getLayoutY(), Scrolling.getOffset(scroll), 0.5, platform + " C at the top");

                // below the strip, the last
                finger(scene, MouseEvent.MOUSE_PRESSED, c);
                finger(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(c.getX(), c.getY() + 300));
                finger(scene, MouseEvent.MOUSE_RELEASED, new Point2D(c.getX(), c.getY() + 300));
                assertEquals(5, index.getSelectedIndex(), platform.name());
            }
        } finally {
            MobileTheme.Host.setSystemHaptics(null);
        }
    }

    private static Node title(SectionIndex index, int i) {
        return index.getChildren().get(i);
    }

    // a finger, whose mouse events JavaFX synthesizes from the touch
    private static void finger(Scene scene, EventType<MouseEvent> type, Point2D at) {
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static Point2D center(Node node) {
        var bounds = node.localToScene(node.getBoundsInLocal());
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

}
