package us.hebi.mobilefx.controls;

import javafx.scene.control.ListCell;

import java.util.function.BiConsumer;

/**
 * A cell of a ListView that shows its item as a {@link ListItem}. Each cell creates one row and calls the fill function
 * to set it up for each item. An empty cell shows nothing.
 * <p>
 * Parts that are the same for every item, such as a trailing tag or the accessory, can be set once on
 * {@link #getListItem()}. Similar to TextFieldListCell in JavaFX.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ListItemCell<T> extends ListCell<T> {

    public ListItemCell(BiConsumer<ListItem, T> fill) {
        this.fill = fill;
    }

    public final ListItem getListItem() {
        return row;
    }

    @Override
    protected void updateItem(T item, boolean empty) {
        super.updateItem(item, empty);
        setText(null);
        if (empty || item == null) {
            setGraphic(null);
            return;
        }
        fill.accept(row, item);
        setGraphic(row);
    }

    private final BiConsumer<ListItem, T> fill;
    private final ListItem row = new ListItem();

}
