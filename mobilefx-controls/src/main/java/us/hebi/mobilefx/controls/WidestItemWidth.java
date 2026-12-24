package us.hebi.mobilefx.controls;

import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.text.Font;
import javafx.util.StringConverter;

import java.util.List;

/**
 * The widest item of a ComboBox or ChoiceBox, for a box as wide as that ({@link SizingStrategy#WIDEST}). The items are
 * measured outside the box, so the box keeps showing the selected item. When the items change, only the added ones are
 * measured. All of them are measured again after the widest one is removed or an item is updated, and when the converter
 * or the font changes.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class WidestItemWidth<T> {

    /**
     * @param onChange called after the width may have changed, for example to measure the box again
     */
    WidestItemWidth(Runnable onChange) {
        this.onChange = onChange;
    }

    void setItems(ObservableList<T> items) {
        dispose();
        this.items = items;
        if (items != null) {
            items.addListener(onItems);
        }
        forget();
    }

    void dispose() {
        if (items != null) {
            items.removeListener(onItems);
        }
    }

    /**
     * @param converter converts an item to text, null for toString
     * @return [px] the width of the widest item text in the font, without the items that are nodes or separators
     */
    double getWidestTextWidth(Font font, StringConverter<T> converter) {
        if (width < 0 || !font.equals(this.font) || converter != this.converter) {
            this.font = font;
            this.converter = converter;
            width = items != null ? computeWidestTextWidth(items) : 0;
        }
        return width;
    }

    private void onItemsChanged(ListChangeListener.Change<? extends T> change) {
        if (width < 0) {
            onChange.run();
            return;
        }
        double was = width;
        boolean all = false;
        while (!all && change.next()) {
            if (change.wasUpdated()) {
                all = true;
            } else if (!change.wasPermutated()) {
                all = computeWidestTextWidth(change.getRemoved()) >= width;
                width = Math.max(width, computeWidestTextWidth(change.getAddedSubList()));
            }
        }
        if (all) {
            width = computeWidestTextWidth(items);
        }
        if (width != was) {
            onChange.run();
        }
    }

    private double computeWidestTextWidth(List<? extends T> items) {
        double widest = 0;
        if (!items.isEmpty()) {
            for (T item : items) {
                if (item instanceof Node || item instanceof SeparatorMenuItem) {
                    continue;
                }
                String text = converter != null ? converter.toString(item) : item == null ? "" : item.toString();
                widest = Math.max(widest, TextUtils.getWidth(font, text));
            }
        }
        return widest;
    }

    private void forget() {
        width = -1;
        onChange.run();
    }

    private final Runnable onChange;
    private final ListChangeListener<T> onItems = this::onItemsChanged;
    private ObservableList<T> items;
    private Font font;
    private StringConverter<T> converter;
    // negative until measured
    private double width = -1;

}
