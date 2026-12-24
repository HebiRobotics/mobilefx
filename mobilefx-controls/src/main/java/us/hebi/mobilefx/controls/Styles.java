package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Style classes that apps can add to the controls of both themes. Similar to Styles in AtlantaFX, but some of the names
 * are different, such as {@code destructive}, which comes from the destructive actions in UIKit.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_FIELDS)
public final class Styles {

    /** A button in the accent color */
    public static final String ACCENT = "accent";

    /** A button in the success color */
    public static final String SUCCESS = "success";

    /** A destructive action in the error color: a button, menu item, swipe action, or dialog button */
    public static final String DESTRUCTIVE = "destructive";

    /** A button, toggle, or menu button without a background, in the accent color */
    public static final String FLAT = "flat";

    /** A button or icon button in a container color, such as the tonal buttons in Material 3 */
    public static final String TONAL = "tonal";

    /** A button, card, or chip with a shadow */
    public static final String ELEVATED = "elevated";

    /** An icon button with a filled background, and on Android a filled text field */
    public static final String FILLED = "filled";

    /** A button or menu button with an outline, bordered on iOS, and an icon button or card with an outline */
    public static final String OUTLINED = "outlined";

    /** A floating toolbar in Material 3's vibrant colors, on Android only */
    public static final String VIBRANT = "vibrant";

    /** A button or menu button that shows only its graphic */
    public static final String BUTTON_ICON = "button-icon";

    /** A smaller button, toggle button, or joystick */
    public static final String SMALL = "small";

    /** A larger button, toggle button, or joystick */
    public static final String LARGE = "large";

    /**
     * A joystick in white on top of a camera picture. On a container for the controls of a video, it draws disabled
     * sliders in white on Android.
     */
    public static final String ON_MEDIA = "on-media";

    /** A button or any other region as wide as its parent allows */
    public static final String FILL_WIDTH = "fill-width";

    /** A card grid of photos with hairline gaps, as in iOS Photos and Google Photos */
    public static final String PHOTOS = "photos";

    /** A label in the secondary text color */
    public static final String TEXT_MUTED = "text-muted";

    /** Page content on the grouped background. The top app bar uses the same background. Only iOS draws one. */
    public static final String GROUPED = "grouped";

    /** A container whose content and overlays take the dark scheme */
    public static final String DARK_SCHEME = "dark-scheme";

    /** A container whose content and overlays take the light scheme */
    public static final String LIGHT_SCHEME = "light-scheme";

    /** Adds the style class to the node, or removes it if the node has it */
    public static void toggleStyleClass(Node node, String styleClass) {
        if (!node.getStyleClass().removeAll(styleClass)) {
            node.getStyleClass().add(styleClass);
        }
    }

    private Styles() {
    }

}
