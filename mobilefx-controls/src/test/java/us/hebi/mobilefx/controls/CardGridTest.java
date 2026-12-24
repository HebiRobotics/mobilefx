package us.hebi.mobilefx.controls;

import javafx.geometry.NodeOrientation;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CardGrid computes the columns from the width like GridCells.Adaptive, and each row is as tall as the tallest card in
 * it. This also covers tiles with a fixed aspect ratio, the gaps from the theme, and the order from right to left.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class CardGridTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void columnsFromTheWidth() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var grid = grid(MobileOs.IOS, 6);
            // three columns of 160 need 496 with the two gaps of 8
            assertEquals(3, layout(grid, 496).getColumns());
            assertEquals(2, layout(grid, 495).getColumns());
            assertEquals(1, layout(grid, 100).getColumns(), "one however narrow");

            layout(grid, 358);
            var cards = grid.getChildren();
            assertEquals(175, cards.get(0).getLayoutBounds().getWidth(), "the column's width");
            assertEquals(183, cards.get(1).getLayoutX(), "after the gap");
            assertEquals(0, cards.get(2).getLayoutX(), "the next row");

            grid.setMinColumnWidth(100);
            assertEquals(3, layout(grid, 358).getColumns());

            grid.setMaxColumns(2);
            assertEquals(2, layout(grid, 800).getColumns(), "at most maxColumns");
            assertEquals(1, layout(grid, 100).getColumns(), "fewer where they don't fit");
        });
    }

    @FxTest
    public void oneColumnNarrowerThanTheMinimumInANarrowParent() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var grid = new CardGrid(new Region(), new Region());
            var box = new VBox(grid);
            new Scene(box).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            box.applyCss();
            box.resize(100, 400);
            box.layout();
            assertEquals(100, grid.getWidth(), "the parent's width, not the 160 of a column");
            assertEquals(1, grid.getColumns());
            assertEquals(100, grid.getChildren().get(0).getLayoutBounds().getWidth());
        });
    }

    @FxTest
    public void rowsAsTallAsTheirTallestCard() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var grid = grid(MobileOs.IOS, 3);
            ((Region) grid.getChildren().get(0)).setPrefHeight(50);
            ((Region) grid.getChildren().get(1)).setPrefHeight(80);
            ((Region) grid.getChildren().get(2)).setPrefHeight(30);
            layout(grid, 358);
            for (int i = 0; i < 2; i++) {
                assertEquals(80, grid.getChildren().get(i).getLayoutBounds().getHeight(), "card " + i);
            }
            var last = grid.getChildren().get(2);
            assertEquals(88, last.getLayoutY());
            assertEquals(30, last.getLayoutBounds().getHeight());
            assertEquals(118, grid.prefHeight(358), "the rows and the gap");
        });
    }

    @FxTest
    public void squarePhotos() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var grid = grid(MobileOs.ANDROID, 7);
            grid.setAspectRatio(1);
            grid.setMinColumnWidth(96);
            grid.getStyleClass().add(Styles.PHOTOS);
            layout(grid, 392);
            assertEquals(4, grid.getColumns());
            for (var tile : grid.getChildren()) {
                assertEquals(96.5, tile.getLayoutBounds().getHeight(), 0.5);
                assertEquals(tile.getLayoutBounds().getHeight(), tile.getLayoutBounds().getWidth(), 1);
            }
            var second = grid.getChildren().get(4);
            assertEquals(0, second.getLayoutX());
            assertEquals(grid.getChildren().get(0).getBoundsInParent().getMaxY() + 2, second.getLayoutY(), 0.5);
            assertEquals(second.getBoundsInParent().getMaxY(), grid.prefHeight(392), 0.5);
        });
    }

    @FxTest
    public void gapsFromTheTheme() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var grid = grid(platform, 2);
                grid.applyCss();
                assertEquals(8, grid.getHgap(), platform.name());
                assertEquals(8, grid.getVgap(), platform.name());
                grid.getStyleClass().add(Styles.PHOTOS);
                grid.applyCss();
                assertEquals(2, grid.getHgap(), platform.name());
                assertEquals(2, grid.getVgap(), platform.name());
            }
        });
    }

    @FxTest
    public void rightToLeftStartsAtTheRight() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var grid = grid(MobileOs.IOS, 3);
            grid.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            layout(grid, 358);
            var first = grid.getChildren().get(0).localToScene(grid.getChildren().get(0).getLayoutBounds());
            var second = grid.getChildren().get(1).localToScene(grid.getChildren().get(1).getLayoutBounds());
            assertEquals(358, first.getMaxX(), 0.5, "the first at the right edge");
            assertTrue(second.getMaxX() < first.getMinX(), "the second to its left");
        });
    }

    private static CardGrid grid(MobileOs platform, int cards) {
        var grid = new CardGrid(IntStream.range(0, cards).mapToObj(i -> new Region()).toArray(Region[]::new));
        new Scene(grid).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        return grid;
    }

    private static CardGrid layout(CardGrid grid, double width) {
        grid.applyCss();
        grid.resize(width, grid.prefHeight(width));
        grid.layout();
        return grid;
    }

}
