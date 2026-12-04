package us.hebi.mobilefx.controls;

import javafx.scene.control.ListCell;

import java.util.function.BiConsumer;

/**
 * A ListView's cell that shows its item as a {@link ListItem}, with one row per cell that the fill sets up for each
 * item, as JavaFX's TextFieldListCell and the like. An empty cell shows nothing. A row's fixed parts, such as a
 * trailing tag or the accessory, can be set once on {@link #getListItem()}.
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
