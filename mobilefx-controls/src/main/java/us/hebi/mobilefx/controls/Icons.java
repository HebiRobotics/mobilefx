package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The built-in line icons, drawn in a 24x24 view box. The stylesheet (.icon) sets the size, the stroke color, the
 * stroke width, and the caps, so the icons follow the theme and the pressed state of the parent.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_FIELDS)
public enum Icons implements Icon {

    BACK("back", "M15 5l-7 7 7 7"),
    // Material's arrow_back, the back button of the top bar on Android
    ARROW_BACK("back", "M20 12H5M12 5l-7 7 7 7"),
    CHECK("done", "M5 12.5l4.5 4.5L19 7.5"),
    REFRESH("refresh", "M20 12a8 8 0 1 1-2.5-5.8M20 4v4h-4"),
    SEARCH("search", "M10.5 17.5a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM15.5 15.5L20 20"),
    CLOSE("close", "M7 7l10 10M17 7L7 17"),
    ADD("add", "M12 5v14M5 12h14"),
    // opens the navigation drawer
    MENU("menu", "M4 7h16M4 12h16M4 17h16"),
    // the button of UISplitViewController that shows the sidebar: SF Symbols' sidebar.left
    SHOW_SIDEBAR("show-sidebar", "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM9.5 5v14M5.5 8.5h1.5"
            + "M5.5 11h1.5M5.5 13.5h1.5"),
    // the button of UITabBarController that replaces the sidebar with the tab bar on an iPad: a frame with a bar at its
    // top
    HIDE_SIDEBAR("hide-sidebar", "M4.5 4.5h15a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2zM9 7.5h6"),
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
    // SF Symbols' ellipsis, three dots side by side, the overflow of iOS
    MORE_HORIZ("more", "M5 11a1 1 0 1 1 0 2 1 1 0 0 1 0-2zM12 11a1 1 0 1 1 0 2 1 1 0 0 1 0-2zM19 11a1 1 0 1 1 0 2 1 1 0 0 1 0-2z"),
    // Material's visibility and visibility_off, SF Symbols' eye and eye.slash: the eye that shows a password, and the
    // struck-through one that hides it again
    VISIBILITY("show-password", "M2.5 12C4.5 8 8 5.5 12 5.5S19.5 8 21.5 12C19.5 16 16 18.5 12 18.5S4.5 16 2.5 12z"
            + "M12 15a3 3 0 1 1 0-6 3 3 0 0 1 0 6z"),
    VISIBILITY_OFF("hide-password", "M2.5 12C4.5 8 8 5.5 12 5.5S19.5 8 21.5 12C19.5 16 16 18.5 12 18.5S4.5 16 2.5 12z"
            + "M12 15a3 3 0 1 1 0-6 3 3 0 0 1 0 6zM4 4l16 16"),
    // Material's edit and calendar_today, which switch the display mode of the date picker dialog
    EDIT("edit", "M4 20h4L18.5 9.5l-4-4L4 16zM12.5 7.5l4 4"),
    CALENDAR("calendar", "M5 6h14v14H5zM5 10h14M9 3.5V7M15 3.5V7"),
    // Material's keyboard and schedule, which switch the display mode of the time picker dialog
    KEYBOARD("keyboard", "M3 6h18v12H3zM6.5 9.5h1M10 9.5h1M13 9.5h1M16.5 9.5h1M6.5 12.5h1M10 12.5h1M13 12.5h1M16.5 12.5h1M8 15.5h8"),
    SCHEDULE("clock", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM12 7v5l3.5 2"),
    // Material's share, three connected dots, and ios_share, SF Symbols' square.and.arrow.up
    SHARE("share", "M18 7.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5zM6 14.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z"
            + "M18 21.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5zM8.2 10.7l7.6-4.4M8.2 13.3l7.6 4.4"),
    IOS_SHARE("share", "M12 15V3M8 7l4-4 4 4M8 10H5v11h14V10h-3"),
    // a bin with its lid and handle
    DELETE("delete", "M4 7h16M10 7V4h4v3M6.5 7l1 13h9l1-13M10 11v5M14 11v5"),
    FILTER("filter", "M4 7h16M7 12h10M10 17h4"),
    // Material's sort, lines from long to short, and swap_vert, SF Symbols' arrow.up.arrow.down
    SORT("sort", "M4 7h16M4 12h11M4 17h6"),
    SWAP_VERT("sort", "M8 20V4M4 8l4-4 4 4M16 4v16M12 16l4 4 4-4"),
    HOME("home", "M4 10.5L12 4l8 6.5M6 9v11h12V9M10 20v-6h4v6"),
    PERSON("profile", "M12 11.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7zM5 20a7 7 0 0 1 14 0z"),
    // Material's shopping_bag, SF Symbols' bag: a bag that narrows to its bottom and its handle
    BAG("shopping-bag", "M5 8h14l-1 12.5H6zM9 8V6.5a3 3 0 0 1 6 0V8"),
    WARNING("warning", "M12 4l9 15.5H3zM12 10v4M12 16.5v.5"),
    // Material's notifications and notifications_off, SF Symbols' bell and bell.slash, struck through like
    // VISIBILITY_OFF
    BELL("notifications", "M12 3v1.5M18 15.5v-5a6 6 0 0 0-12 0v5L4.5 17h15zM10 19a2 2 0 0 0 4 0"),
    BELL_OFF("notifications-off", "M12 3v1.5M18 15.5v-5a6 6 0 0 0-12 0v5L4.5 17h15zM10 19a2 2 0 0 0 4 0M4 4l16 16"),
    // INFO turned upside down
    ERROR("error", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM12 7v6M12 16v.5"),
    CHECK_CIRCLE("completed", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM8 12.5l2.8 2.8 5.2-5.6"),
    FOLDER("folder", "M3 6.5A1.5 1.5 0 0 1 4.5 5H9l2 2.5h8.5A1.5 1.5 0 0 1 21 9v9.5a1.5 1.5 0 0 1-1.5 1.5h-15"
            + "A1.5 1.5 0 0 1 3 18.5z"),
    // a page with its corner folded
    FILE("file", "M6 3h8l4 4v14H6zM14 3v4h4"),
    // a frame with mountains and the sun
    IMAGE("image", "M4.5 4h15A1.5 1.5 0 0 1 21 5.5v13a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18.5v-13A1.5 1.5 0 0 1 4.5 4z"
            + "M3 16l5-5 4 4 3-3 6 6M15.5 10a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3z"),
    // CHEVRON turned down, a section that expands
    CHEVRON_DOWN("expand", "M5 9l7 7 7-7"),
    DOWNLOAD("download", "M12 4v11M7 10l5 5 5-5M5 20h14"),
    FLAG("flag", "M6 21V4M6 4h12l-2.5 4.5L18 13H6"),
    // Material's bookmark_border, SF Symbols' bookmark: a ribbon with a notch at its end
    BOOKMARK("bookmark", "M6.5 3.5h11v17L12 16.5l-5.5 4z"),
    // SEARCH with a plus in its lens
    ZOOM("zoom-in", "M10.5 17.5a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM15.5 15.5L20 20M10.5 7.5v6M7.5 10.5h6"),
    // a Wi-Fi fan and the Bluetooth rune
    WIFI("wifi", "M2.5 9a14 14 0 0 1 19 0M5.5 12.5a9.5 9.5 0 0 1 13 0M8.5 16a5 5 0 0 1 7 0M12 20.5a1 1 0 1 1 0-2 1 1 0 0 1 0 2z"),
    BLUETOOTH("bluetooth", "M7 7.5l10 9-5 4.5v-18l5 4.5-10 9"),
    // The outline of a battery with a tip, because a stroke can't fill it. It follows Material's battery_full turned on
    // its side and SF Symbols' battery.100.
    BATTERY("battery", "M4 7h13.5A1.5 1.5 0 0 1 19 8.5v7a1.5 1.5 0 0 1-1.5 1.5H4a1.5 1.5 0 0 1-1.5-1.5v-7A1.5 1.5 0 0 1 4 7z"
            + "M20.5 10.5v3"),
    // the buttons of a call that turn the camera and the microphone on and off, struck through like VISIBILITY_OFF when
    // off
    CAMERA("camera", "M4.5 7h3L9 5h6l1.5 2h3A1.5 1.5 0 0 1 21 8.5v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5v-9"
            + "A1.5 1.5 0 0 1 4.5 7zM12 16.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7z"),
    CAMERA_OFF("camera-off", "M4.5 7h3L9 5h6l1.5 2h3A1.5 1.5 0 0 1 21 8.5v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5v-9"
            + "A1.5 1.5 0 0 1 4.5 7zM12 16.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7zM4 4l16 16"),
    MIC("microphone", "M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0zM5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M9 21h6"),
    MIC_OFF("microphone-off", "M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0zM5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M9 21h6M4 4l16 16"),
    // the media buttons are only outlines, because a stroke does not fill them
    PLAY("play", "M7.5 4.5v15l12-7.5z"),
    PAUSE("pause", "M7 5h3v14H7zM14 5h3v14h-3z"),
    STOP("stop", "M7.5 6h9A1.5 1.5 0 0 1 18 7.5v9a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 6 16.5v-9A1.5 1.5 0 0 1 7.5 6z"),
    // Material's radio_button_checked, SF Symbols' record.circle: a circle inside a circle
    RECORD("record", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM12 16a4 4 0 1 1 0-8 4 4 0 0 1 0 8z"),
    // Material's send, a paper plane, and arrow_circle_up, the send button of iOS Messages
    SEND("send", "M3.5 4L21 12 3.5 20l3-8zM6.5 12h6"),
    ARROW_CIRCLE_UP("send", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM12 16.5v-9M8 11.5l4-4 4 4"),
    // a paper clip
    ATTACH("attach", "M16.5 7v9a4.5 4.5 0 0 1-9 0V6a3 3 0 0 1 6 0v9.5a1.5 1.5 0 0 1-3 0V7"),
    EMOJI("emoji", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM9 9.5v1M15 9.5v1M8 14a4.5 4.5 0 0 0 8 0"),
    // Material's done_all, two checks that mark a message as read. SF Symbols has no such icon.
    DONE_ALL("read", "M2 12.5l4.5 4.5L16 7.5M11.3 15.8l1.2 1.2L22 7.5"),
    REPLY("reply", "M10 5l-6 6 6 6M4 11h9a7 7 0 0 1 7 7v1"),
    // the palette of an artist for the look of an app, with a notch for the thumb and four dots of paint
    PALETTE("palette", "M12 3a9 9 0 0 0 0 18c1.1 0 1.8-.8 1.8-1.8 0-.5-.2-.9-.5-1.2-.3-.3-.5-.7-.5-1.2 0-1 .8-1.8 1.8-1.8h1.9"
            + "a4.5 4.5 0 0 0 4.5-4.5C21 6.6 17 3 12 3z"
            + "M6.75 12a.75.75 0 1 0 1.5 0a.75.75 0 1 0 -1.5 0zM8.25 8a.75.75 0 1 0 1.5 0a.75.75 0 1 0 -1.5 0z"
            + "M12.25 6.75a.75.75 0 1 0 1.5 0a.75.75 0 1 0 -1.5 0zM15.75 9.5a.75.75 0 1 0 1.5 0a.75.75 0 1 0 -1.5 0z");

    Icons(String textKey, String path) {
        this.textKey = textKey;
        this.path = path;
    }

    @Override
    public String getText() {
        return Messages.get("icon." + textKey);
    }

    /**
     * Creates a node with the icon drawn at the size set by the stylesheet. The default size is 24x24.
     */
    @Override
    public Node create() {
        return PathIcon.create(name().toLowerCase(), path);
    }

    /**
     * Gives the button the icon and the accessible text of the overflow menu of the platform. The icon is the ellipsis
     * on iOS and more_vert on Android.
     */
    public static void bindOverflowButton(Labeled button) {
        button.graphicProperty().bind(Bindings.createObjectBinding(
                () -> (MobileTheme.getPlatform().isIos() ? MORE_HORIZ : MORE).create(),
                MobileTheme.platformProperty()));
        button.accessibleTextProperty().bind(Bindings.createStringBinding(
                () -> Messages.get("overflow", MobileTheme.getPlatform().isIos()),
                MobileTheme.platformProperty()));
    }

    /**
     * Creates the arrow of a back button. The theme shows the chevron of UIKit or the arrow of Material.
     */
    public static Node createBackArrow() {
        var arrow = new StackPane(BACK.create(), ARROW_BACK.create());
        arrow.getStyleClass().add("back-arrow");
        return arrow;
    }

    private final String textKey;
    private final String path;

}
