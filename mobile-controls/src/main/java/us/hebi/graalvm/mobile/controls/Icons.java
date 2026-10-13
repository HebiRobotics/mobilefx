package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;

import java.util.regex.Pattern;

/**
 * Stroked line icons from the concept's renderings, drawn in a 24x24 view box. Size, stroke color, width
 * and caps come from the stylesheet (.icon), so they follow the theme and the pressed state of their parent.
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
     * A node of the stylesheet's size, 24x24 unless a rule says otherwise, with the glyph drawn to that size
     */
    public Node create() {
        var shape = new SVGPath();
        var icon = new Region();
        icon.setShape(shape);
        // A shape the region scales gets an inner stroke, which leaves nothing of an open line (JDK-8088335)
        icon.setScaleShape(false);
        icon.setCenterShape(false);
        icon.widthProperty().addListener(observable -> shape.setContent(scaled(icon.getWidth() / VIEW_BOX)));
        icon.getStyleClass().addAll("icon", "icon-" + name().toLowerCase());
        return icon;
    }

    // The path with its lengths times the factor, an arc's rotation and flags stay as they are
    private String scaled(double factor) {
        var scaled = new StringBuilder();
        var tokens = TOKEN.matcher(path);
        char command = 0;
        int argument = 0;
        while (tokens.find()) {
            String token = tokens.group();
            if (Character.isLetter(token.charAt(0))) {
                command = Character.toLowerCase(token.charAt(0));
                argument = 0;
                scaled.append(token);
                continue;
            }
            boolean length = command != 'a' || argument % 7 < 2 || argument % 7 > 4;
            scaled.append(length ? String.valueOf(Double.parseDouble(token) * factor) : token).append(' ');
            argument++;
        }
        return scaled.toString();
    }

    private static final double VIEW_BOX = 24;
    private static final Pattern TOKEN = Pattern.compile("[a-zA-Z]|-?\\d*\\.?\\d+");

    private final String text;
    private final String path;

}
