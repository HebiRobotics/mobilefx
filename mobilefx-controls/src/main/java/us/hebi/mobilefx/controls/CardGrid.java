package us.hebi.mobilefx.controls;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;

/**
 * Arranges cards in as many columns as fit (style class "card-grid"). Each column is at least minColumnWidth wide, and
 * maxColumns can limit the number of columns. The cards fill the width of their column, and the tallest card in a row
 * sets the height of the row.
 * <p>
 * With an aspectRatio, all cards have the same height instead. For example, a ratio of 1 and {@link Styles#PHOTOS} show
 * square photos with hairline gaps, like in iOS Photos and Google Photos. The theme sets the default gaps, and hgap and
 * vgap (-fx-hgap, -fx-vgap) change them. A right-to-left grid starts at the right.
 * <p>
 * The grid lays out all cards, including the ones that are not visible, so it is meant for a few dozen cards. A photo
 * library needs a virtualized grid.
 * <p>
 * Similar to LazyVerticalGrid(GridCells.Adaptive) in Compose and to fractional widths in a
 * UICollectionViewCompositionalLayout.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class CardGrid extends Pane {

    public CardGrid() {
        getStyleClass().add("card-grid");
    }

    public CardGrid(Node... cards) {
        this();
        getChildren().addAll(cards);
    }

    /**
     * The minimum width of a column. The default is 160. A grid that is narrower than this has a single column with the
     * width of the grid.
     */
    public final DoubleProperty minColumnWidthProperty() {
        return minColumnWidth;
    }

    public final double getMinColumnWidth() {
        return minColumnWidth.get();
    }

    public final void setMinColumnWidth(double value) {
        minColumnWidth.set(value);
    }

    /**
     * The maximum number of columns. The default is 0, which means as many as fit.
     */
    public final IntegerProperty maxColumnsProperty() {
        return maxColumns;
    }

    public final int getMaxColumns() {
        return maxColumns.get();
    }

    public final void setMaxColumns(int value) {
        maxColumns.set(value);
    }

    /**
     * The width of a card divided by its height. The default is 0, which makes each row as tall as its tallest card.
     */
    public final DoubleProperty aspectRatioProperty() {
        return aspectRatio;
    }

    public final double getAspectRatio() {
        return aspectRatio.get();
    }

    public final void setAspectRatio(double value) {
        aspectRatio.set(value);
    }

    /**
     * The space between the columns
     */
    public final DoubleProperty hgapProperty() {
        return hgap;
    }

    public final double getHgap() {
        return hgap.get();
    }

    public final void setHgap(double value) {
        hgap.set(value);
    }

    /**
     * The space between the rows
     */
    public final DoubleProperty vgapProperty() {
        return vgap;
    }

    public final double getVgap() {
        return vgap.get();
    }

    public final void setVgap(double value) {
        vgap.set(value);
    }

    /**
     * The number of columns that fit into the current width
     */
    public final int getColumns() {
        return computeColumnCount(getWidth());
    }

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computeMinWidth(double height) {
        Insets insets = getInsets();
        return insets.getLeft() + insets.getRight();
    }

    // the width of a single column
    @Override
    protected double computePrefWidth(double height) {
        Insets insets = getInsets();
        return insets.getLeft() + snapSizeX(getMinColumnWidth()) + insets.getRight();
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected double computePrefHeight(double width) {
        double w = width < 0 ? computePrefWidth(-1) : width;
        Insets insets = getInsets();
        int columns = computeColumnCount(w);
        double cellWidth = computeCellWidth(w, columns);
        var cards = getManagedChildren();
        double height = 0;
        for (int row = 0; row * columns < cards.size(); row++) {
            height += (row == 0 ? 0 : snapSpaceY(getVgap())) + computeRowHeight(cards, row * columns, columns, cellWidth);
        }
        return insets.getTop() + height + insets.getBottom();
    }

    @Override
    protected void layoutChildren() {
        Insets insets = getInsets();
        int columns = computeColumnCount(getWidth());
        double cellWidth = computeCellWidth(getWidth(), columns);
        double gap = getHgap();
        var cards = getManagedChildren();
        double y = snapPositionY(insets.getTop());
        for (int row = 0; row * columns < cards.size(); row++) {
            double height = computeRowHeight(cards, row * columns, columns, cellWidth);
            for (int column = 0; column < columns && row * columns + column < cards.size(); column++) {
                double left = insets.getLeft() + column * (cellWidth + gap);
                double x = snapPositionX(left);
                cards.get(row * columns + column).resizeRelocate(x, y, snapPositionX(left + cellWidth) - x, height);
            }
            y += height + snapSpaceY(getVgap());
        }
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    private int computeColumnCount(double width) {
        Insets insets = getInsets();
        double inside = width - insets.getLeft() - insets.getRight();
        double gap = getHgap();
        int fit = Math.max(1, (int) ((inside + gap) / (Math.max(1, getMinColumnWidth()) + gap)));
        return getMaxColumns() > 0 ? Math.min(fit, getMaxColumns()) : fit;
    }

    private double computeCellWidth(double width, int columns) {
        Insets insets = getInsets();
        double inside = width - insets.getLeft() - insets.getRight();
        return Math.max(0, (inside - getHgap() * (columns - 1)) / columns);
    }

    private double computeRowHeight(List<Node> cards, int from, int columns, double cellWidth) {
        if (getAspectRatio() > 0) {
            return snapSizeY(cellWidth / getAspectRatio());
        }
        double height = 0;
        for (int i = from; i < Math.min(from + columns, cards.size()); i++) {
            var card = cards.get(i);
            height = Math.max(height, Math.max(card.minHeight(cellWidth), card.prefHeight(cellWidth)));
        }
        return snapSizeY(height);
    }

    private final DoubleProperty minColumnWidth = new SimpleDoubleProperty(this, "minColumnWidth", 160) {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private final IntegerProperty maxColumns = new SimpleIntegerProperty(this, "maxColumns") {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private final DoubleProperty aspectRatio = new SimpleDoubleProperty(this, "aspectRatio") {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private final StyleableDoubleProperty hgap = new SimpleStyleableDoubleProperty(HGAP, this, "hgap") {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private final StyleableDoubleProperty vgap = new SimpleStyleableDoubleProperty(VGAP, this, "vgap") {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private static final CssMetaData<CardGrid, Number> HGAP = Css.createSize("-fx-hgap", 0.0, grid -> grid.hgap);
    private static final CssMetaData<CardGrid, Number> VGAP = Css.createSize("-fx-vgap", 0.0, grid -> grid.vgap);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            HGAP, VGAP);

}
