package us.hebi.mobilefx.sampler.apps.gallery;

import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * A grid of square tiles like in photo apps. It has as many columns as fit with the minimum tile size, but at least
 * three. The tile size is computed during the layout, because a TilePane that is bound to the width of the grid would
 * lag one layout behind.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class SquareGrid extends Pane {

    SquareGrid(Node... tiles) {
        super(tiles);
    }

    int getColumns() {
        return computeColumnCount(getWidth());
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computePrefWidth(double height) {
        return MIN_COLUMNS * (MIN_TILE + GAP) - GAP;
    }

    @Override
    protected double computePrefHeight(double width) {
        double w = width < 0 ? computePrefWidth(-1) : width;
        int columns = computeColumnCount(w);
        int rows = (getChildren().size() + columns - 1) / columns;
        return rows == 0 ? 0 : rows * (computeTileSize(w, columns) + GAP) - GAP;
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected void layoutChildren() {
        int columns = computeColumnCount(getWidth());
        double size = computeTileSize(getWidth(), columns);
        var tiles = getManagedChildren();
        for (int i = 0; i < tiles.size(); i++) {
            tiles.get(i).resizeRelocate((i % columns) * (size + GAP), (i / columns) * (size + GAP), size, size);
        }
    }

    private static int computeColumnCount(double width) {
        return Math.max(MIN_COLUMNS, (int) ((width + GAP) / (MIN_TILE + GAP)));
    }

    private static double computeTileSize(double width, int columns) {
        return Math.floor((width - GAP * (columns - 1)) / columns);
    }

    private static final int MIN_COLUMNS = 3;
    private static final double MIN_TILE = 120;
    private static final double GAP = 2;

}
