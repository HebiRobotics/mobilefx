package us.hebi.mobilefx.controls;

import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A tap on the status bar on iOS scrolls the ScrollPane or ListView of the current page back to its top, on the
 * exponential curve of UIScrollView. This is the same with Reduce Motion, and with the animations off the page jumps. A
 * page under a sheet stays where it is.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class ShellScrollToTopTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void scrollsThePageToItsTop() {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.FULL, MobileTheme.Animations.REDUCED}) {
            var scroll = scrollPane();
            var shell = shell(scroll, level);
            scrollTo(shell, scroll, 600);
            shell.scrollToTop();
            // a frame at a time: the way left falls as exp(-t / 104 ms), from full speed and without an overshoot
            for (int frame = 1; frame <= 30; frame++) {
                FxTestToolkit.advance(Duration.millis(16));
                double ms = frame * 1000 / 60.0;
                assertEquals(600 * Math.exp(-ms / 104.0), Scrolling.getVerticalOffset(scroll), 12, level + " at " + ms + " ms");
            }
            FxTestToolkit.advance(Duration.millis(300));
            assertEquals(0, Scrolling.getVerticalOffset(scroll), 0.5, level + " at rest");
        }
    }

    @FxTest
    public void scrollsTheListToItsTop() {
        var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList()));
        var shell = shell(list, MobileTheme.Animations.FULL);
        list.scrollTo(60);
        shell.layout();
        var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
        double start = flow.getPosition();
        assertTrue(start > 0);
        shell.scrollToTop();
        FxTestToolkit.advance(Duration.millis(100));
        double during = flow.getPosition();
        assertTrue(during > 0 && during < start, "on its way at " + during);
        FxTestToolkit.waitForIdle();
        assertEquals(0, flow.getPosition());
    }

    @FxTest
    public void jumpsWithTheAnimationsOff() {
        var scroll = scrollPane();
        var shell = shell(scroll, MobileTheme.Animations.OFF);
        scrollTo(shell, scroll, 600);
        shell.scrollToTop();
        assertEquals(0, Scrolling.getVerticalOffset(scroll), 0.5);
    }

    @FxTest
    public void notUnderASheet() {
        var scroll = scrollPane();
        var shell = shell(scroll, MobileTheme.Animations.FULL);
        scrollTo(shell, scroll, 600);
        shell.showSheet(new StackPane());
        shell.scrollToTop();
        FxTestToolkit.waitForIdle();
        assertEquals(600, Scrolling.getVerticalOffset(scroll), 0.5);
    }

    private static ScrollPane scrollPane() {
        var rows = new VBox();
        for (int i = 0; i < 30; i++) {
            var row = new Region();
            row.setPrefHeight(60);
            rows.getChildren().add(row);
        }
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private static Shell shell(Node content, MobileTheme.Animations level) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, new Page("Rows", content));
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        MotionScenes.setAnimations(scene, level);
        root.applyCss();
        root.layout();
        // the skin made in the first pass gets its -mobile-motion in the second
        root.applyCss();
        root.layout();
        return shell;
    }

    private static void scrollTo(Shell shell, ScrollPane scroll, double pixels) {
        double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        scroll.setVvalue(pixels / range);
        shell.layout();
        assertEquals(pixels, Scrolling.getVerticalOffset(scroll), 0.5);
    }

}
