package us.hebi.mobile.ui.controls;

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

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A tap on iOS's status bar springs the current page's ScrollPane or ListView back to its top, at once with reduced
 * motion, and leaves a page under a sheet where it is
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class ShellScrollToTopTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void springsThePageToItsTop() {
        var scroll = scrollPane();
        var shell = shell(scroll, false);
        scrollTo(shell, scroll, 600);
        shell.scrollToTop();
        FxPlatform.advance(Duration.millis(100));
        double during = Scrolling.getOffset(scroll);
        assertTrue(during > 0 && during < 600, "on its way at " + during);
        FxPlatform.finishTransitions();
        assertEquals(0, Scrolling.getOffset(scroll), 0.5);
    }

    @TestFx
    public void springsTheListToItsTop() {
        var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList()));
        var shell = shell(list, false);
        list.scrollTo(60);
        shell.layout();
        var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
        double start = flow.getPosition();
        assertTrue(start > 0);
        shell.scrollToTop();
        FxPlatform.advance(Duration.millis(100));
        double during = flow.getPosition();
        assertTrue(during > 0 && during < start, "on its way at " + during);
        FxPlatform.finishTransitions();
        assertEquals(0, flow.getPosition());
    }

    @TestFx
    public void jumpsWithReducedMotion() {
        var scroll = scrollPane();
        var shell = shell(scroll, true);
        scrollTo(shell, scroll, 600);
        shell.scrollToTop();
        assertEquals(0, Scrolling.getOffset(scroll), 0.5);
    }

    @TestFx
    public void notUnderASheet() {
        var scroll = scrollPane();
        var shell = shell(scroll, false);
        scrollTo(shell, scroll, 600);
        shell.showSheet(new StackPane());
        shell.scrollToTop();
        FxPlatform.finishTransitions();
        assertEquals(600, Scrolling.getOffset(scroll), 0.5);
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

    private static Shell shell(Node content, boolean reducedMotion) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, new Page("Rows", content));
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        scene.getPreferences().setReducedMotion(reducedMotion);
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
        assertEquals(pixels, Scrolling.getOffset(scroll), 0.5);
    }

}
