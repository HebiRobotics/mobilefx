package us.hebi.graalvm.mobile.controls;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.shape.SVGPath;

/**
 * Stroked 24x24 line icons from the concept's renderings. Stroke color, width and caps come from
 * the stylesheet (.icon), so they follow the theme and the pressed state of their parent.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public enum Icons {

    BACK("Back", "M15 5l-7 7 7 7"),
    // Material's arrow_back, the back of the top bar on Android
    ARROW_BACK("Back", "M20 12H5M12 5l-7 7 7 7"),
    CHECK("Done", "M5 12.5l4.5 4.5L19 7.5"),
    REFRESH("Refresh", "M20 12a8 8 0 1 1-2.5-5.8M20 4v4h-4"),
    SEARCH("Search", "M10.5 17.5a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM15.5 15.5L20 20"),
    CLOSE("Close", "M7 7l10 10M17 7L7 17"),
    ADD("Add", "M12 5v14M5 12h14"),
    // opens the navigation drawer
    MENU("Menu", "M4 7h16M4 12h16M4 17h16"),
    // the disclosure of a row that opens a page on iOS
    CHEVRON("Open", "M9 5l7 7-7 7"),
    INFO("Details", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM12 11v6M12 7.5v.5");

    Icons(String text, String path) {
        this.text = text;
        this.path = path;
    }

    /**
     * What a screen reader says for a button that shows only this icon, e.g. "Back"
     */
    public String getText() {
        return text;
    }

    /**
     * A 24x24 node, the group keeps the empty margin of the view box in the layout bounds
     */
    public Node create() {
        var shape = new SVGPath();
        shape.setContent(path);
        shape.getStyleClass().add("icon-shape");
        var box = new SVGPath();
        box.setContent("M0 0h24v24H0z");
        box.getStyleClass().add("icon-box");
        var icon = new Group(box, shape);
        icon.getStyleClass().addAll("icon", "icon-" + name().toLowerCase());
        return icon;
    }

    private final String text;
    private final String path;

}
