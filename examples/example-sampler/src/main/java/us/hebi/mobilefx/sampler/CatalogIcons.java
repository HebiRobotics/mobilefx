package us.hebi.mobilefx.sampler;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;
import us.hebi.mobilefx.sampler.apps.maps.MapsPage;
import us.hebi.mobilefx.sampler.apps.web.HybridPage;

import java.util.Locale;

/**
 * The leading tile in the row of a page in the catalog. The glyph has the same stroke as the {@link Icons}. It is on a
 * colored rounded square like in iOS Settings, or on a secondaryContainer circle like in the list items of Material
 * (catalog.css).
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
@Reachable(resources = "catalog.css")
final class CatalogIcons {

    enum Tint {
        BLUE, GREEN, ORANGE, RED, PURPLE, PINK, TEAL, INDIGO, CYAN, GRAY
    }

    /**
     * Creates a new tile for the row of the page. Pages without a specific glyph get the glyph of the group.
     */
    static Node createTile(SamplerPage page) {
        return switch (page.getName()) {
            case "Buttons" -> createTile(BUTTONS, Tint.BLUE);
            case "Text fields" -> createTile(TEXT_INPUT, Tint.GRAY);
            case "Selection" -> createTile(SELECTION, Tint.GREEN);
            case "Pickers" -> createTile(PICKERS, Tint.TEAL);
            case "Date and time" -> createTile(Icons.SCHEDULE, Tint.ORANGE);
            case "Sliders and joysticks" -> createTile(VALUES, Tint.ORANGE);
            case "On-screen keyboard" -> createTile(Icons.KEYBOARD, Tint.GRAY);
            case "Lists" -> createTile(LISTS, Tint.INDIGO);
            case "Avatars and tags" -> createTile(PERSON, Tint.TEAL);
            case "Cards and sections" -> createTile(CARDS, Tint.PURPLE);
            case "Carousels" -> createTile(CAROUSEL, Tint.PINK);
            case "Progress and empty states" -> createTile(Icons.REFRESH, Tint.TEAL);
            case "Top app bars" -> createTile(BARS, Tint.INDIGO);
            case "Adaptive Navigation" -> createTile(DRAWER, Tint.GREEN);
            case "Dialogs and snackbars" -> createTile(DIALOG, Tint.RED);
            case "Color" -> createTile(PALETTE, Tint.PINK);
            case "Typography" -> createTile(TEXT, Tint.INDIGO);
            case "Icons" -> createTile(SHAPES, Tint.ORANGE);
            case "Sign-in Flow" -> createTile(PERSON, Tint.BLUE);
            case "Alerts Inbox" -> createTile(Icons.BELL, Tint.ORANGE);
            case "Photos & Video" -> createTile(PHOTO, Tint.PINK);
            case "Product Catalog" -> createTile(Icons.BAG, Tint.TEAL);
            case "Chat" -> createTile(CHAT, Tint.GREEN);
            case "Robot Teleop" -> createTile(JOYSTICK, Tint.CYAN);
            case "Onboarding" -> createTile(COMPASS, Tint.PURPLE);
            case "Loading & Offline" -> createTile(Icons.REFRESH, Tint.ORANGE);
            case "Lottie Animations" -> createTile(Icons.PLAY, Tint.GREEN);
            case "Platform Services" -> createTile(Icons.SHARE, Tint.INDIGO);
            case "Native Camera" -> createTile(Icons.CAMERA, Tint.GRAY);
            case "Native Maps" -> createTile(MapsPage.PLACE, Tint.GREEN);
            case "Hybrid Web View" -> createTile(HybridPage.GLOBE, Tint.BLUE);
            case "Live Charts" -> createTile(CHART, Tint.BLUE);
            case "3D Viewer" -> createTile(CUBE, Tint.PURPLE);
            case "Stacked overlays" -> createTile(LAYERS, Tint.PURPLE);
            case "Dialog layouts" -> createTile(DIALOG, Tint.GRAY);
            case "Open choice box" -> createTile(MENUS, Tint.BLUE);
            case "Open menu button" -> createTile(MENUS, Tint.INDIGO);
            case "Open combo box" -> createTile(PICKERS, Tint.TEAL);
            case "Date and time pickers" -> createTile(Icons.SCHEDULE, Tint.GRAY);
            case "Menus at the bottom" -> createTile(MENUS_UP, Tint.GREEN);
            case "Long menus" -> createTile(LONG_LIST, Tint.ORANGE);
            case "List variants" -> createTile(LISTS, Tint.GRAY);
            case "Long list" -> createTile(LONG_LIST, Tint.BLUE);
            case "Keyboard pan" -> createTile(Icons.KEYBOARD, Tint.GRAY);
            case "Popover compact" -> createTile(POPOVER, Tint.ORANGE);
            case "Medium title scrolled" -> createTile(BARS, Tint.INDIGO);
            case "Tab bar list" -> createTile(SHELL, Tint.BLUE);
            case "Shell navigation" -> createTile(SHELL, Tint.GRAY);
            case "Text rendering" -> createTile(TEXT, Tint.GRAY);
            case "Input masks" -> createTile(TEXT_INPUT, Tint.GRAY);
            case "Edit menu" -> createTile(Icons.EDIT, Tint.ORANGE);
            case "Screen reader" -> createTile(SCREEN_READER, Tint.BLUE);
            case "Open search view" -> createTile(Icons.SEARCH, Tint.GRAY);
            case "Scroll panes" -> createTile(LONG_LIST, Tint.TEAL);
            case "Focus and keyboard" -> createTile(Icons.KEYBOARD, Tint.ORANGE);
            case "Keyboard layouts" -> createTile(Icons.KEYBOARD, Tint.GRAY);
            case "Keyboard looks" -> createTile(Icons.KEYBOARD, Tint.INDIGO);
            case "Bars, rows, and fields" -> createTile(LISTS, Tint.GRAY);
            case "FXML" -> createTile(FXML, Tint.PURPLE);
            default -> switch (page.getGroup()) {
                case Samples.CONTROLS -> createTile(BUTTONS, Tint.BLUE);
                case Samples.CONTENT -> createTile(LISTS, Tint.INDIGO);
                case Samples.NAVIGATION -> createTile(SHELL, Tint.BLUE);
                case Samples.DEMOS -> createTile(CHAT, Tint.GREEN);
                default -> createTile(Icons.CHECK, Tint.GRAY);
            };
        };
    }

    private static Node createTile(Icon icon, Tint tint) {
        var tile = new StackPane(icon.create());
        tile.getStyleClass().addAll("catalog-icon", tint.name().toLowerCase(Locale.ROOT));
        tile.getStylesheets().add(STYLESHEET);
        return tile;
    }

    private static final String STYLESHEET = CatalogIcons.class.getResource("catalog.css").toExternalForm();

    // Material's palette, a dab of paint with three dots of color
    private static final Icon PALETTE = Icon.ofPath("palette", "Color",
            "M12 21a9 9 0 1 1 9-9c0 2-1.5 3.5-3.5 3.5h-2a1.75 1.75 0 0 0 -1.3 2.9c.3 .4 .5 .8 .5 1.2 0 .8-.7 1.4-2.7 1.4z"
                    + "M7.5 12.5a1 1 0 1 1 0-2 1 1 0 0 1 0 2zM10 8.5a1 1 0 1 1 0-2 1 1 0 0 1 0 2zM14.5 8.5a1 1 0 1 1 0-2 1 1 0 0 1 0 2z");
    // a circle, a square, a triangle, and a plus, as the glyphs of a set
    private static final Icon SHAPES = Icon.ofPath("shapes", "Icons",
            "M7 10.5a3 3 0 1 1 0-6 3 3 0 0 1 0 6zM14 4.5h6v6h-6zM7 13.5l3.5 6h-7zM17 13.5v6M14 16.5h6");
    // a step response over its axes
    private static final Icon CHART = Icon.ofPath("chart", "Live Charts", "M4 4v16h16M6 16h3l2-9 2 4h6");
    // an isometric cube
    private static final Icon CUBE = Icon.ofPath("cube", "3D Viewer", "M12 3l8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9");
    private static final Icon BUTTONS = Icon.ofPath("buttons", "Buttons", "M8 7h8a5 5 0 0 1 0 10h-8a5 5 0 0 1 0-10zM9 12h6");
    // a field with its caret
    private static final Icon TEXT_INPUT = Icon.ofPath("text_input", "Text fields",
            "M5.5 6.5h13a2.5 2.5 0 0 1 2.5 2.5v6a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-6a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M7.5 9.5v5");
    private static final Icon SELECTION = Icon.ofPath("selection", "Selection",
            "M7.5 4h9a3.5 3.5 0 0 1 3.5 3.5v9a3.5 3.5 0 0 1 -3.5 3.5h-9a3.5 3.5 0 0 1 -3.5 -3.5v-9a3.5 3.5 0 0 1 3.5 -3.5z"
                    + "M8 12.5l2.75 2.75L16 9.5");
    // two sliders
    private static final Icon VALUES = Icon.ofPath("values", "Values",
            "M4 8h6M14 8h6M12 10a2 2 0 1 1 0-4 2 2 0 0 1 0 4zM4 16h1.5M9.5 16H20M7.5 18a2 2 0 1 1 0-4 2 2 0 0 1 0 4z");
    // the selection band of a wheel between the rows above and below it
    private static final Icon PICKERS = Icon.ofPath("pickers", "Pickers",
            "M5 9h14a2 2 0 0 1 2 2v2a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-2a2 2 0 0 1 2 -2zM7 5h10M7 19h10");
    // Material's arrow_drop_down_circle, and the one that opens upward
    private static final Icon MENUS = Icon.ofPath("menus", "Menus",
            "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM8.5 10.5l3.5 3.5 3.5-3.5");
    private static final Icon MENUS_UP = Icon.ofPath("menus_up", "Menus at the bottom",
            "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM8.5 13.5l3.5-3.5 3.5 3.5");
    private static final Icon LISTS = Icon.ofPath("lists", "Lists",
            "M5 8a1 1 0 1 1 0-2 1 1 0 0 1 0 2zM5 13a1 1 0 1 1 0-2 1 1 0 0 1 0 2zM5 18a1 1 0 1 1 0-2 1 1 0 0 1 0 2z"
                    + "M9 7h11M9 12h11M9 17h11");
    // rows that go on below
    private static final Icon LONG_LIST = Icon.ofPath("long_list", "Long list",
            "M4 5h16M4 9h16M4 13h9M17 12v7M14.5 16.5l2.5 2.5 2.5-2.5");
    // Material's person, a head over shoulders
    private static final Icon PERSON = Icon.ofPath("person", "Avatars",
            "M12 12a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7zM5 20a7 5.5 0 0 1 14 0");
    private static final Icon CARDS = Icon.ofPath("cards", "Cards",
            "M5.5 7h9a2.5 2.5 0 0 1 2.5 2.5v8a2.5 2.5 0 0 1 -2.5 2.5h-9a2.5 2.5 0 0 1 -2.5 -2.5v-8a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M7 4h11a3 3 0 0 1 3 3v9");
    // Material's view_carousel
    private static final Icon CAROUSEL = Icon.ofPath("carousel", "Carousel",
            "M9 5h6a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2zM3 7v10M21 7v10");
    // a window over its tab bar of three items, and a sheet below its full detent
    private static final Icon SHELL = Icon.ofPath("shell", "Shell",
            "M5.5 4h13a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M3 14h18M7.5 17.5a.5 .5 0 1 1 0-1 .5 .5 0 0 1 0 1zM12 17.5a.5 .5 0 1 1 0-1 .5 .5 0 0 1 0 1z"
                    + "M16.5 17.5a.5 .5 0 1 1 0-1 .5 .5 0 0 1 0 1z");
    // a top bar with its title over lines of content
    private static final Icon BARS = Icon.ofPath("bars", "Top app bars",
            "M6 4h12a3 3 0 0 1 3 3v3h-18v-3a3 3 0 0 1 3 -3zM7 7h6M3 14.5h18M3 19h12");
    private static final Icon DRAWER = Icon.ofPath("drawer", "Navigation drawer",
            "M5.5 4h13a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M9 4v16");
    // a narrow alert with the message over two buttons
    private static final Icon DIALOG = Icon.ofPath("dialog", "Dialogs",
            "M7.5 5h9a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-9a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M8.5 9h7M5 14h14M12 14v5");
    private static final Icon LAYERS = Icon.ofPath("layers", "Stacked overlays",
            "M12 4l8 4-8 4-8-4zM4 12l8 4 8-4M4 16l8 4 8-4");
    // a bubble that points up at its button
    private static final Icon POPOVER = Icon.ofPath("popover", "Popover",
            "M14.5 2.5h4a1.5 1.5 0 0 1 1.5 1.5v1a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-1a1.5 1.5 0 0 1 1.5 -1.5z"
                    + "M5.5 11.5h9l2-2.5 2 2.5a2.5 2.5 0 0 1 2.5 2.5v4a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-4"
                    + "a2.5 2.5 0 0 1 2.5 -2.5z");
    private static final Icon PHOTO = Icon.ofPath("photo", "Photos & Video",
            "M5.5 5h13a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 1 2.5 -2.5z"
                    + "M3.5 17l5-5 7 7M16 11a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z");
    // a speech bubble with its tail at the bottom left
    private static final Icon CHAT = Icon.ofPath("chat", "Chat",
            "M7 4h10a3 3 0 0 1 3 3v7a3 3 0 0 1 -3 3h-7l-4 3.5v-3.6a3 3 0 0 1 -2 -2.9v-7a3 3 0 0 1 3 -3z");
    private static final Icon TEXT = Icon.ofPath("text", "Text", "M6 7V5h12v2M12 5v14M9.5 19h5");
    // accessibility of SF Symbols, a figure with the arms stretched out
    private static final Icon SCREEN_READER = Icon.ofPath("screen_reader", "Screen reader",
            "M12 6a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zM5 8.5l7 1.5 7-1.5M12 10v4.5M12 14.5l-3 6M12 14.5l3 6");
    private static final Icon FXML = Icon.ofPath("fxml", "FXML", "M8 7l-5 5 5 5M16 7l5 5-5 5M14 5l-4 14");
    // a joystick handle on its base
    private static final Icon JOYSTICK = Icon.ofPath("joystick", "Robot Teleop",
            "M12 9a3 3 0 1 1 0-6 3 3 0 0 1 0 6zM12 9v6M6 19a6 4 0 0 1 12 0zM4 19h16");
    // a compass dial for the Onboarding page
    private static final Icon COMPASS = Icon.ofPath("compass", "Onboarding",
            "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM15.5 8.5l-2 5-5 2 2-5z");

    private CatalogIcons() {
    }

}
