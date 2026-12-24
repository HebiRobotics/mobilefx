package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * MenuChip as Compose's filter chip with the ArrowDropDown trailing icon that opens a DropdownMenu. On iOS it is
 * UIKit's pop-up capsule button with chevron.up.chevron.down. It is a filter of several values, such as a size above a
 * list. A MenuButton with the style classes "chip" and "menu-chip", whose items open as any MenuButton's do. The app
 * sets the text to the chosen value, as in Compose. Selected (the pseudo-class "selected") while a
 * {@link CheckMenuItem} among its items is selected.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class MenuChip extends MenuButton {

    public MenuChip() {
        getStyleClass().addAll("chip", "menu-chip", TextRole.CHIP.getStyleClass());
        getItems().addListener((ListChangeListener<MenuItem>) change -> {
            while (change.next()) {
                change.getRemoved().forEach(item -> addSelectionListener(item, false));
                change.getAddedSubList().forEach(item -> addSelectionListener(item, true));
            }
            updateSelected();
        });
    }

    public MenuChip(String text, MenuItem... items) {
        this();
        setText(text);
        getItems().addAll(items);
    }

    private void addSelectionListener(MenuItem item, boolean add) {
        if (item instanceof CheckMenuItem check) {
            if (add) {
                check.selectedProperty().addListener(selection);
            } else {
                check.selectedProperty().removeListener(selection);
            }
        }
    }

    private void updateSelected() {
        boolean selected = getItems().stream().anyMatch(item -> item instanceof CheckMenuItem check && check.isSelected());
        pseudoClassStateChanged(SELECTED, selected);
    }

    private final InvalidationListener selection = observable -> updateSelected();
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
