package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.util.StringConverter;

/**
 * The widest of a ComboBox's or ChoiceBox's items, for a box as wide as that ({@link BoxWidth#WIDEST}). It is
 * measured by a text of its own, so that the box keeps showing the selected item. It is measured again after the
 * items, the converter, or the font changed.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class WidestItem<T> {

    /**
     * @param onChange after the items changed, such as to measure the box again
     */
    WidestItem(Runnable onChange) {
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
     * @param converter gives each item's text, null for its toString
     * @return [px] of the widest item's text in the font, without the items that are nodes or separators
     */
    double textWidth(Font font, StringConverter<T> converter) {
        if (width < 0 || !font.equals(this.font) || converter != this.converter) {
            this.font = font;
            this.converter = converter;
            width = 0;
            if (items != null) {
                var text = new Text();
                text.setFont(font);
                for (T item : items) {
                    if (item instanceof Node || item instanceof SeparatorMenuItem) {
                        continue;
                    }
                    text.setText(converter != null ? converter.toString(item) : item == null ? "" : item.toString());
                    width = Math.max(width, text.getLayoutBounds().getWidth());
                }
            }
        }
        return width;
    }

    private void forget() {
        width = -1;
        onChange.run();
    }

    private final Runnable onChange;
    private final InvalidationListener onItems = observable -> forget();
    private ObservableList<T> items;
    private Font font;
    private StringConverter<T> converter;
    // negative until measured
    private double width = -1;

}
