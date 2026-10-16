package us.hebi.mobile.ui.controls;

import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.regex.Pattern;

/**
 * Stroked line icons from the concept's renderings, drawn in a 24x24 view box. Size, stroke color, width
 * and caps come from the stylesheet (.icon), so they follow the theme and the pressed state of their parent.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = MemberAccess.ALL_PUBLIC_FIELDS)
public enum Icons implements Icon {

    BACK("back", "M15 5l-7 7 7 7"),
    // Material's arrow_back, the back of the top bar on Android
    ARROW_BACK("back", "M20 12H5M12 5l-7 7 7 7"),
    CHECK("done", "M5 12.5l4.5 4.5L19 7.5"),
    REFRESH("refresh", "M20 12a8 8 0 1 1-2.5-5.8M20 4v4h-4"),
    SEARCH("search", "M10.5 17.5a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM15.5 15.5L20 20"),
    CLOSE("close", "M7 7l10 10M17 7L7 17"),
    ADD("add", "M12 5v14M5 12h14"),
    // opens the navigation drawer
    MENU("menu", "M4 7h16M4 12h16M4 17h16"),
    // the disclosure of a row that opens a page on iOS
    CHEVRON("open", "M9 5l7 7-7 7"),
    INFO("details", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM12 11v6M12 7.5v.5"),
    // a gear of eight teeth around its hub
    SETTINGS("settings", "M10.2 5.4L10.7 3.1 13.3 3.1 13.8 5.4 15.4 6.1 17.4 4.8 19.2 6.6 17.9 8.6 18.6 10.2 20.9 10.7"
            + " 20.9 13.3 18.6 13.8 17.9 15.4 19.2 17.4 17.4 19.2 15.4 17.9 13.8 18.6 13.3 20.9 10.7 20.9 10.2 18.6"
            + " 8.6 17.9 6.6 19.2 4.8 17.4 6.1 15.4 5.4 13.8 3.1 13.3 3.1 10.7 5.4 10.2 6.1 8.6 4.8 6.6 6.6 4.8 8.6 6.1z"
            + "M12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6z"),
    // Material's more_vert, three dots one above the other
    MORE("more", "M12 4a1 1 0 1 1 0 2 1 1 0 0 1 0-2zM12 11a1 1 0 1 1 0 2 1 1 0 0 1 0-2zM12 18a1 1 0 1 1 0 2 1 1 0 0 1 0-2z"),
    // Material's visibility and visibility_off, SF Symbols' eye and eye.slash: the eye that shows a password and the
    // one struck through that hides it again
    VISIBILITY("show-password", "M2.5 12C4.5 8 8 5.5 12 5.5S19.5 8 21.5 12C19.5 16 16 18.5 12 18.5S4.5 16 2.5 12z"
            + "M12 15a3 3 0 1 1 0-6 3 3 0 0 1 0 6z"),
    VISIBILITY_OFF("hide-password", "M2.5 12C4.5 8 8 5.5 12 5.5S19.5 8 21.5 12C19.5 16 16 18.5 12 18.5S4.5 16 2.5 12z"
            + "M12 15a3 3 0 1 1 0-6 3 3 0 0 1 0 6zM4 4l16 16"),
    // Material's edit and calendar_today, the switches of the date picker dialog's display mode
    EDIT("edit", "M4 20h4L18.5 9.5l-4-4L4 16zM12.5 7.5l4 4"),
    CALENDAR("calendar", "M5 6h14v14H5zM5 10h14M9 3.5V7M15 3.5V7"),
    // Material's keyboard and schedule, the switches of the time picker dialog's display mode
    KEYBOARD("keyboard", "M3 6h18v12H3zM6.5 9.5h1M10 9.5h1M13 9.5h1M16.5 9.5h1M6.5 12.5h1M10 12.5h1M13 12.5h1M16.5 12.5h1M8 15.5h8"),
    SCHEDULE("clock", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM12 7v5l3.5 2");

    Icons(String textKey, String path) {
        this.textKey = textKey;
        this.path = path;
    }

    @Override
    public String getText() {
        return Strings.get("icon." + textKey);
    }

    /**
     * A node of the stylesheet's size, 24x24 unless a rule says otherwise, with the glyph drawn to that size
     */
    @Override
    public Node create() {
        var shape = new SVGPath();
        var icon = new Region();
        icon.setShape(shape);
        // A shape the region scales gets an inner stroke, which leaves nothing of an open line (JDK-8088335)
        icon.setScaleShape(false);
        icon.setCenterShape(false);
        // Prism rasterizes a stroked shape again for every frame, 2 to 3 ms an icon on the S20's Mali, a cached one
        // draws a texture
        icon.setCache(true);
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

    private final String textKey;
    private final String path;

}
