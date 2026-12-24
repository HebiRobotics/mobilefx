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
 * Filter chip that opens a menu to choose from several values, such as a size above a list. The app sets the text to
 * the chosen value. The chip is selected (pseudo-class "selected") while a {@link CheckMenuItem} in the menu is
 * selected.
 * <p>
 * MenuChip is a MenuButton with the style classes "chip" and "menu-chip", so the items open the same way as for any
 * MenuButton.
 * <p>
 * Similar to a filter chip with the trailing icon ArrowDropDown and a DropdownMenu in Compose. On iOS it looks like the
 * pop-up button in UIKit, a capsule with chevron.up.chevron.down.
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
